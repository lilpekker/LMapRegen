package org.lilpekker.lmapregen.regen;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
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
import org.lilpekker.lmapregen.util.FormatUtil;
import org.lilpekker.lmapregen.util.Messages;
import org.lilpekker.lmapregen.util.Send;

import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

final class RegenerationJob implements Runnable {

    private static final int TIME_CHECK_INTERVAL = 16;

    private final Plugin plugin;
    private final OperationGuard guard;
    private final ChunkTicketManager.TicketBatch tickets;
    private final Supplier<PluginSettings> settingsSupplier;
    private final DebugLogger debug;
    private final RegenerationService service;
    private final CommandSender sender;
    private final SchematicMetadata metadata;
    private final World world;
    private final int width;
    private final int height;
    private final int length;
    private final int volume;
    private final BlockData[] palette;
    private final int[] blockIndices;
    private final int[] blockEntityIndices;
    private final BlockEntityRecord[] blockEntityRecords;
    private final long startedNanos = System.nanoTime();

    private ChunkPreloader preloader;
    private BukkitTask task;
    private boolean ready;
    private boolean finished;
    private boolean cancelled;
    private boolean cleanedUp;
    private int cursor;
    private int cursorX;
    private int cursorY;
    private int cursorZ;
    private int blockEntityPointer;
    private int tickCounter;
    private int lastNotifyTick;
    private int changedBlocks;
    private int skippedBlocks;
    private int restoredBlockEntities;
    private int failedBlockEntities;
    private long maxTickMillis;
    private int overBudgetTicks;

    RegenerationJob(Plugin plugin, OperationGuard guard, ChunkTicketManager.TicketBatch tickets,
                    Supplier<PluginSettings> settingsSupplier, DebugLogger debug, RegenerationService service,
                    CommandSender sender, SchematicMetadata metadata, SchematicData data, BlockData[] palette,
                    World world) {
        this.plugin = plugin;
        this.guard = guard;
        this.tickets = tickets;
        this.settingsSupplier = settingsSupplier;
        this.debug = debug;
        this.service = service;
        this.sender = sender;
        this.metadata = metadata;
        this.world = world;
        this.width = metadata.width();
        this.height = metadata.height();
        this.length = metadata.length();
        this.volume = data.totalBlocks();
        this.palette = palette;
        this.blockIndices = data.blockIndices();
        List<BlockEntityRecord> records = data.blockEntities();
        if (records.isEmpty()) {
            this.blockEntityIndices = new int[0];
            this.blockEntityRecords = new BlockEntityRecord[0];
        } else {
            BlockEntityRecord[] sorted = records.toArray(new BlockEntityRecord[0]);
            Arrays.sort(sorted, Comparator.comparingInt(record ->
                    (record.y() * length + record.z()) * width + record.x()));
            int[] indices = new int[sorted.length];
            for (int i = 0; i < sorted.length; i++) {
                BlockEntityRecord record = sorted[i];
                indices[i] = (record.y() * length + record.z()) * width + record.x();
            }
            this.blockEntityIndices = indices;
            this.blockEntityRecords = sorted;
        }
    }

    void start() {
        preloader = new ChunkPreloader(plugin, tickets, world,
                metadata.minChunkX(), metadata.maxChunkX(), metadata.minChunkZ(), metadata.maxChunkZ());
        task = Bukkit.getScheduler().runTaskTimer(plugin, this, 1L, 1L);
        debug.usage("Yenileme başladı: " + metadata.name() + ", dünya=" + world.getName()
                + ", boyut=" + width + "x" + height + "x" + length + ", blok=" + volume
                + ", block-entity=" + blockEntityIndices.length);
    }

    void abortWithoutStart() {
        if (finished) {
            return;
        }
        finished = true;
        cleanup();
    }

    @Override
    public void run() {
        if (finished || cancelled) {
            return;
        }
        tickCounter++;
        PluginSettings settings = settingsSupplier.get();
        try {
            if (!ready) {
                Throwable preloadFailure = preloader.failure();
                if (preloadFailure != null) {
                    fail(Messages.raw("regeneration.reason.chunks", "error", messageOf(preloadFailure)));
                    return;
                }
                preloader.tick(settings);
                if (preloader.isReady()) {
                    ready = true;
                    lastNotifyTick = tickCounter - settings.progressUpdateIntervalTicks();
                    notifyProgress(settings, false);
                } else {
                    notifyPreloading(settings);
                }
                return;
            }

            long tickStart = System.nanoTime();
            long deadline = tickStart + settings.targetTickTimeMillis() * 1_000_000L;
            int budget = settings.blocksPerTick();
            int processed = 0;
            int index = cursor;
            int x = cursorX;
            int y = cursorY;
            int z = cursorZ;
            while (processed < budget && index < volume) {
                restoreBlock(index, x, y, z);
                processed++;
                if (++x >= width) {
                    x = 0;
                    if (++z >= length) {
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
                notifyProgress(settings, false);
            }
        } catch (RuntimeException exception) {
            debug.logException("Yenileme sırasında beklenmeyen hata: " + metadata.name(), exception);
            fail(Messages.raw("regeneration.reason.unexpected", "error", messageOf(exception)));
        }
    }

    private void recordTickCost(long tickNanos, PluginSettings settings) {
        long tickMillis = tickNanos / 1_000_000L;
        if (tickMillis > maxTickMillis) {
            maxTickMillis = tickMillis;
        }
        if (tickNanos > settings.targetTickTimeMillis() * 1_000_000L) {
            overBudgetTicks++;
        }
    }

    private void restoreBlock(int index, int x, int y, int z) {
        int worldX = metadata.minX() + x;
        int worldY = metadata.minY() + y;
        int worldZ = metadata.minZ() + z;

        BlockData desired = palette[blockIndices[index]];
        BlockData current = world.getBlockData(worldX, worldY, worldZ);
        if (current.equals(desired)) {
            skippedBlocks++;
        } else {
            Block block = world.getBlockAt(worldX, worldY, worldZ);
            block.setBlockData(desired, false);
            changedBlocks++;
        }

        while (blockEntityPointer < blockEntityIndices.length
                && blockEntityIndices[blockEntityPointer] == index) {
            applyBlockEntity(blockEntityRecords[blockEntityPointer++], worldX, worldY, worldZ);
        }
    }

    private void applyBlockEntity(BlockEntityRecord record, int worldX, int worldY, int worldZ) {
        BlockState state = world.getBlockState(worldX, worldY, worldZ);
        if (!(state instanceof TileState)) {
            failedBlockEntities++;
            debug.error("Block entity konumunda tile state bulunamadı: " + metadata.name() + " @ "
                    + worldX + "," + worldY + "," + worldZ + " (" + record.id() + ")");
            return;
        }
        try {
            if (BlockEntityCodec.apply(state, record.data())) {
                state.update(true, false);
                restoredBlockEntities++;
            }
        } catch (IOException | RuntimeException exception) {
            failedBlockEntities++;
            debug.error("Block entity geri yüklenemedi: " + metadata.name() + " @ "
                    + worldX + "," + worldY + "," + worldZ + " (" + record.id() + "): " + messageOf(exception),
                    exception);
        }
    }

    private void finish() {
        if (finished) {
            return;
        }
        finished = true;
        cleanup();
        long elapsedMillis = (System.nanoTime() - startedNanos) / 1_000_000L;
        Component summary = Messages.success("regeneration.completed",
                "name", metadata.name(),
                "changed", FormatUtil.number(changedBlocks),
                "skipped", FormatUtil.number(skippedBlocks),
                "blockEntities", FormatUtil.number(restoredBlockEntities),
                "peakTick", maxTickMillis,
                "duration", FormatUtil.seconds(elapsedMillis));
        if (failedBlockEntities > 0) {
            summary = summary.append(Component.newline())
                    .append(Messages.text("regeneration.failed-block-entities",
                            "count", FormatUtil.number(failedBlockEntities)));
        }
        if (overBudgetTicks > 0) {
            summary = summary.append(Component.newline())
                    .append(Messages.text("regeneration.budget-overrun",
                            "ticks", FormatUtil.number(overBudgetTicks)));
        }
        Send.to(sender, summary);
        debug.usage("Yenileme tamamlandı: " + metadata.name() + ", değişen=" + changedBlocks
                + ", atlanan=" + skippedBlocks + ", block-entity=" + restoredBlockEntities
                + ", hatalı-block-entity=" + failedBlockEntities + ", en-yogun-tick-ms=" + maxTickMillis
                + ", butce-asimi=" + overBudgetTicks + ", süre=" + elapsedMillis + "ms");
    }

    private void fail(String reason) {
        if (finished) {
            return;
        }
        finished = true;
        cleanup();
        debug.error("Yenileme başarısız: " + metadata.name() + " - " + reason);
        Send.to(sender, Messages.error("regeneration.failed",
                "name", metadata.name(),
                "reason", reason));
    }

    void cancel() {
        if (finished) {
            return;
        }
        finished = true;
        cancelled = true;
        cleanup();
        debug.usage("Yenileme iptal edildi (plugin kapanıyor): " + metadata.name());
    }

    private void cleanup() {
        if (cleanedUp) {
            return;
        }
        cleanedUp = true;
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (preloader != null) {
            preloader.cancel();
            preloader = null;
        }
        tickets.releaseAll();
        service.detach(metadata.name(), this);
        guard.finishRegeneration(metadata.name());
    }

    private void notifyPreloading(PluginSettings settings) {
        if (!settings.progressActionBar()
                || tickCounter - lastNotifyTick < settings.progressUpdateIntervalTicks()) {
            return;
        }
        lastNotifyTick = tickCounter;
        ProgressNotifier.broadcastAdmins(ProgressNotifier.preparing(metadata.name(), preloader.pendingChunks()));
    }

    private void notifyProgress(PluginSettings settings, boolean force) {
        if (!settings.progressActionBar()) {
            return;
        }
        if (!force && cursor < volume && tickCounter - lastNotifyTick < settings.progressUpdateIntervalTicks()) {
            return;
        }
        lastNotifyTick = tickCounter;
        ProgressNotifier.broadcastAdmins(ProgressNotifier.working(metadata.name(), "progress.stage.regenerate", cursor, volume));
    }

    private static String messageOf(Throwable throwable) {
        if (throwable == null) {
            return "bilinmeyen hata";
        }
        String message = throwable.getMessage();
        return message == null || message.isBlank() ? throwable.getClass().getSimpleName() : message;
    }
}
