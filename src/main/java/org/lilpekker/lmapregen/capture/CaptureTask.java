package org.lilpekker.lmapregen.capture;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.lilpekker.lmapregen.blockentity.BlockEntityCodec;
import org.lilpekker.lmapregen.chunk.ChunkPreloader;
import org.lilpekker.lmapregen.chunk.ChunkTicketManager;
import org.lilpekker.lmapregen.config.PluginSettings;
import org.lilpekker.lmapregen.debug.DebugLogger;
import org.lilpekker.lmapregen.operation.OperationGuard;
import org.lilpekker.lmapregen.progress.ProgressNotifier;
import org.lilpekker.lmapregen.schematic.BlockEntityRecord;
import org.lilpekker.lmapregen.schematic.SchematicData;
import org.lilpekker.lmapregen.schematic.SchematicMetadata;
import org.lilpekker.lmapregen.schematic.SchematicRepository;
import org.lilpekker.lmapregen.util.FormatUtil;
import org.lilpekker.lmapregen.util.Messages;
import org.lilpekker.lmapregen.util.SchedulerUtil;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;


final class CaptureTask implements Runnable {

    private static final int MAX_WORLD_COORDINATE = 30_000_000;
    private static final int TIME_CHECK_INTERVAL = 16;
    private static final Set<Material> TILE_ENTITY_CANDIDATES = buildTileEntityCandidates();

    private final Plugin plugin;
    private final OperationGuard guard;
    private final SchematicRepository repository;
    private final Supplier<PluginSettings> settingsSupplier;
    private final DebugLogger debug;
    private final CaptureService service;
    private final UUID playerId;
    private final String playerName;
    private final String name;
    private final World world;
    private final CaptureService.Region region;
    private final ChunkTicketManager.TicketBatch tickets;
    private final int volume;

    private ChunkPreloader preloader;
    private BukkitTask task;
    private Map<String, Integer> paletteIds;
    private List<String> palette;
    private int[] blockIndices;
    private List<BlockEntityRecord> blockEntities = new ArrayList<>();
    private int cursor;
    private int cursorX;
    private int cursorY;
    private int cursorZ;
    private int tickCounter;
    private int lastNotifyTick;
    private long maxTickMillis;
    private int overBudgetTicks;
    private boolean capturing;
    private boolean finished;
    private boolean cancelled;

    CaptureTask(Plugin plugin, OperationGuard guard, SchematicRepository repository,
                ChunkTicketManager ticketManager, Supplier<PluginSettings> settingsSupplier, DebugLogger debug,
                CaptureService service, UUID playerId, String playerName, String name, World world,
                CaptureService.Region region) {
        this.plugin = plugin;
        this.guard = guard;
        this.repository = repository;
        this.settingsSupplier = settingsSupplier;
        this.debug = debug;
        this.service = service;
        this.playerId = playerId;
        this.playerName = playerName;
        this.name = name;
        this.world = world;
        this.region = region;
        this.volume = region.volume();
        this.blockIndices = new int[volume];
        this.tickets = ticketManager.newBatch();
        int initialPaletteSize = Math.min(4096, Math.max(64, volume / 16));
        this.paletteIds = new HashMap<>(initialPaletteSize);
        this.palette = new ArrayList<>(initialPaletteSize);
    }

    void start() {
        preloader = new ChunkPreloader(plugin, tickets, world,
                region.minChunkX(), region.maxChunkX(), region.minChunkZ(), region.maxChunkZ());
        task = Bukkit.getScheduler().runTaskTimer(plugin, this, 1L, 1L);
        sendPlayer(Messages.info("capture.starting",
                "name", name,
                "dimensions", FormatUtil.dimensions(region.width(), region.height(), region.length()),
                "volume", FormatUtil.number(volume)));
        debug.usage("Schematic toplama başladı: " + name + ", oyuncu=" + playerName + ", dünya=" + world.getName()
                + ", hacim=" + volume);
    }

    @Override
    public void run() {
        if (finished || cancelled) {
            return;
        }
        tickCounter++;
        PluginSettings settings = settingsSupplier.get();
        try {
            if (!capturing) {
                Throwable preloadFailure = preloader.failure();
                if (preloadFailure != null) {
                    fail(Messages.raw("capture.reason.chunks", "error", messageOf(preloadFailure)));
                    return;
                }
                preloader.tick(settings);
                if (preloader.isReady()) {
                    capturing = true;
                    lastNotifyTick = tickCounter - settings.progressUpdateIntervalTicks();
                    notifyProgress(settings);
                } else {
                    notifyPreloading(settings);
                }
                return;
            }

            long tickStart = System.nanoTime();
            long deadline = tickStart + settings.captureTargetTickTimeMillis() * 1_000_000L;
            int budget = settings.captureBlocksPerTick();
            int processed = 0;
            int index = cursor;
            int x = cursorX;
            int y = cursorY;
            int z = cursorZ;
            while (processed < budget && index < volume) {
                captureBlock(index, x, y, z);
                processed++;
                if (++x >= region.width()) {
                    x = 0;
                    if (++z >= region.length()) {
                        z = 0;
                        y++;
                    }
                }
                index++;
                if ((processed & (TIME_CHECK_INTERVAL - 1)) == 0 && System.nanoTime() >= deadline) {
                    break;
                }
            }
            cursor = index;
            cursorX = x;
            cursorY = y;
            cursorZ = z;
            recordTickCost(System.nanoTime() - tickStart, settings);
            if (cursor >= volume) {
                finish();
            } else {
                notifyProgress(settings);
            }
        } catch (RuntimeException exception) {
            debug.logException("Schematic toplanirken beklenmeyen hata: " + name, exception);
            fail(Messages.raw("capture.reason.unexpected"));
        }
    }

    private void recordTickCost(long tickNanos, PluginSettings settings) {
        long tickMillis = tickNanos / 1_000_000L;
        if (tickMillis > maxTickMillis) {
            maxTickMillis = tickMillis;
        }
        if (tickNanos > settings.captureTargetTickTimeMillis() * 1_000_000L) {
            overBudgetTicks++;
        }
    }

    private void captureBlock(int index, int x, int y, int z) {
        int worldX = region.minX() + x;
        int worldY = region.minY() + y;
        int worldZ = region.minZ() + z;

        BlockData blockData = world.getBlockData(worldX, worldY, worldZ);
        String stateString = blockData.getAsString();
        Integer paletteId = paletteIds.get(stateString);
        if (paletteId == null) {
            paletteId = palette.size();
            paletteIds.put(stateString, paletteId);
            palette.add(stateString);
        }
        blockIndices[index] = paletteId;

        Material type = blockData.getMaterial();
        if (TILE_ENTITY_CANDIDATES.contains(type)) {
            BlockState blockState = world.getBlockState(worldX, worldY, worldZ);
            if (blockState instanceof TileState) {
                try {
                    BlockEntityCodec.Captured captured = BlockEntityCodec.capture(blockState);
                    if (captured != null) {
                        blockEntities.add(new BlockEntityRecord(captured.id(), x, y, z, captured.data()));
                    }
                } catch (IOException | RuntimeException exception) {
                    debug.error("Block entity verisi alinamadi: " + name + " @ " + worldX + "," + worldY + "," + worldZ
                            + " (" + exception.getMessage() + ")", exception);
                }
            }
        }
    }

    private void finish() {
        if (finished) {
            return;
        }
        finished = true;
        cancelTaskOnly();
        if (preloader != null) {
            preloader.cancel();
            preloader = null;
        }
        tickets.releaseAll();
        service.detach(playerId, this);

        boolean overwrote = repository.exists(name);
        long now = System.currentTimeMillis();
        SchematicData data = new SchematicData(
                Bukkit.getUnsafe().getDataVersion(), name, playerName, now,
                region.width(), region.height(), region.length(),
                palette.toArray(new String[0]), blockIndices, List.copyOf(blockEntities));
        SchematicMetadata baseMetadata = new SchematicMetadata(
                name, world.getName(), region.minX(), region.minY(), region.minZ(),
                region.maxX(), region.maxY(), region.maxZ(), region.width(), region.height(), region.length(),
                0L, now, playerName);
        clearTemporaryData();

        if (!guard.handoffCaptureToMutation(name)) {
            debug.error("Schematic kaydi icin islem kilidi devralinamadi: " + name);
            return;
        }

        final UUID targetPlayer = playerId;
        final String schematicName = name;
        final String dimensions = FormatUtil.dimensions(region.width(), region.height(), region.length());
        final int totalBlocks = volume;
        final int blockEntityCount = data.blockEntities().size();
        final boolean wasOverwrite = overwrote;
        final DebugLogger debugLogger = debug;
        final Plugin pluginRef = plugin;
        final OperationGuard guardRef = guard;
        final long peakTickMillis = maxTickMillis;
        final int budgetOverruns = overBudgetTicks;

        repository.createAsync(data, baseMetadata).whenComplete((saved, error) ->
                SchedulerUtil.runSync(pluginRef, () -> {
                    guardRef.finishMutation(schematicName);
                    Player player = Bukkit.getPlayer(targetPlayer);
                    if (error != null) {
                        Throwable cause = unwrap(error);
                        debugLogger.error("Schematic kaydedilemedi: " + schematicName + " (" + messageOf(cause) + ")", cause);
                        if (player != null) {
                            player.sendMessage(Messages.error("capture.save-failed", "error", messageOf(cause)));
                        }
                        return;
                    }
                    if (player != null) {
                        Component savedMessage = Messages.success("capture.saved",
                                "name", schematicName,
                                "dimensions", dimensions,
                                "blocks", FormatUtil.number(totalBlocks),
                                "blockEntities", FormatUtil.number(blockEntityCount),
                                "size", FormatUtil.bytes(saved.fileSize()),
                                "peakTick", peakTickMillis);
                        if (budgetOverruns > 0) {
                            savedMessage = savedMessage.append(Component.newline())
                                    .append(Messages.text("capture.budget-overrun",
                                            "ticks", FormatUtil.number(budgetOverruns)));
                        }
                        if (wasOverwrite) {
                            savedMessage = savedMessage.append(Component.newline())
                                    .append(Messages.text("capture.overwritten"));
                        }
                        player.sendMessage(savedMessage);
                    }
                    debugLogger.usage("Schematic kaydedildi: " + schematicName + ", oyuncu=" + playerName
                            + ", boyut=" + dimensions + ", blok=" + totalBlocks + ", block-entity=" + blockEntityCount
                            + ", dosya=" + saved.fileSize() + " bayt, en-yogun-tick-ms=" + peakTickMillis
                            + ", butce-asimi=" + budgetOverruns);
                }));
    }

    private void fail(String reason) {
        if (finished) {
            return;
        }
        finished = true;
        cancelTaskOnly();
        if (preloader != null) {
            preloader.cancel();
        }
        tickets.releaseAll();
        service.detach(playerId, this);
        guard.finishCapture(name);
        clearTemporaryData();
        debug.error("Schematic olusturma basarisiz: " + name + " - " + reason);
        sendPlayer(Messages.error("capture.failed", "reason", reason));
    }

    void cancel() {
        if (finished) {
            return;
        }
        finished = true;
        cancelled = true;
        cancelTaskOnly();
        if (preloader != null) {
            preloader.cancel();
        }
        tickets.releaseAll();
        service.detach(playerId, this);
        guard.finishCapture(name);
        clearTemporaryData();
        debug.usage("Schematic toplama iptal edildi (plugin kapaniyor): " + name);
    }

    private void cancelTaskOnly() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void clearTemporaryData() {
        if (preloader != null) {
            preloader.cancel();
            preloader = null;
        }
        paletteIds = null;
        palette = null;
        blockIndices = null;
        blockEntities = null;
    }

    private void notifyPreloading(PluginSettings settings) {
        if (!settings.progressActionBar()
                || tickCounter - lastNotifyTick < settings.progressUpdateIntervalTicks()) {
            return;
        }
        lastNotifyTick = tickCounter;
        int remaining = preloader.pendingChunks();
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) {
            ProgressNotifier.sendActionBar(player, ProgressNotifier.preparing(name, remaining));
        }
    }

    private void notifyProgress(PluginSettings settings) {
        if (!settings.progressActionBar()
                || (cursor < volume && tickCounter - lastNotifyTick < settings.progressUpdateIntervalTicks())) {
            return;
        }
        lastNotifyTick = tickCounter;
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) {
            ProgressNotifier.sendActionBar(player, ProgressNotifier.working(name, "progress.stage.capture", cursor, volume));
        }
    }

    private void sendPlayer(Component component) {
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) {
            player.sendMessage(component);
        }
    }

    private static Throwable unwrap(Throwable throwable) {
        Throwable current = throwable;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private static String messageOf(Throwable throwable) {
        if (throwable == null) {
            return "bilinmeyen hata";
        }
        String message = throwable.getMessage();
        return message == null || message.isBlank() ? throwable.getClass().getSimpleName() : message;
    }


    private static Set<Material> buildTileEntityCandidates() {
        EnumSet<Material> result = EnumSet.noneOf(Material.class);
        Set<String> blockNames = new HashSet<>();
        for (Material material : Material.values()) {
            if (material.isBlock()) {
                blockNames.add(material.name());
            }
        }
        List<String> known = List.of(
                "CHEST", "TRAPPED_CHEST", "BARREL", "HOPPER", "DISPENSER", "DROPPER",
                "FURNACE", "BLAST_FURNACE", "SMOKER", "BREWING_STAND", "CRAFTER", "LECTERN",
                "CHISELED_BOOKSHELF", "DECORATED_POT", "JUKEBOX", "SPAWNER", "SHULKER_BOX");
        for (String name : known) {
            if (blockNames.contains(name)) {
                result.add(Material.valueOf(name));
            }
        }
        for (Material material : Material.values()) {
            if (!material.isBlock()) {
                continue;
            }
            String materialName = material.name();
            if (materialName.endsWith("_SIGN") || materialName.endsWith("_WALL_SIGN")
                    || materialName.endsWith("_BANNER") || materialName.endsWith("_WALL_BANNER")
                    || materialName.endsWith("_SHULKER_BOX")
                    || (materialName.endsWith("_HEAD") && !materialName.equals("PISTON_HEAD"))
                    || materialName.endsWith("_SKULL")) {
                result.add(material);
            }
        }
        return Collections.unmodifiableSet(result);
    }
}
