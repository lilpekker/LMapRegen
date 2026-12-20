package org.lilpekker.lmapregen.regen;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.block.data.BlockData;
import org.lilpekker.lmapregen.LMapRegen;
import org.lilpekker.lmapregen.chunk.ChunkTicketManager;
import org.lilpekker.lmapregen.config.PluginSettings;
import org.lilpekker.lmapregen.debug.DebugLogger;
import org.lilpekker.lmapregen.operation.OperationGuard;
import org.lilpekker.lmapregen.schematic.LoadedSchematic;
import org.lilpekker.lmapregen.schematic.SchematicData;
import org.lilpekker.lmapregen.schematic.SchematicMetadata;
import org.lilpekker.lmapregen.schematic.SchematicRepository;
import org.lilpekker.lmapregen.util.FormatUtil;
import org.lilpekker.lmapregen.util.Messages;
import org.lilpekker.lmapregen.util.SchedulerUtil;
import org.lilpekker.lmapregen.util.Send;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;

public final class RegenerationService {

    private static final int MAX_WORLD_COORDINATE = 30_000_000;

    private final LMapRegen plugin;
    private final OperationGuard guard;
    private final SchematicRepository repository;
    private final ChunkTicketManager ticketManager;
    private final Supplier<PluginSettings> settingsSupplier;
    private final DebugLogger debug;
    private final Map<String, RegenerationJob> activeJobs = new HashMap<>();

    public RegenerationService(LMapRegen plugin, OperationGuard guard, SchematicRepository repository,
                               ChunkTicketManager ticketManager, Supplier<PluginSettings> settingsSupplier,
                               DebugLogger debug) {
        this.plugin = plugin;
        this.guard = guard;
        this.repository = repository;
        this.ticketManager = ticketManager;
        this.settingsSupplier = settingsSupplier;
        this.debug = debug;
    }

    public StartResult start(CommandSender sender, String name) {
        if (!plugin.isEnabled()) {
            return StartResult.DISABLED;
        }
        SchematicMetadata metadata = repository.get(name);
        if (metadata == null) {
            return StartResult.NOT_FOUND;
        }
        if (!metadata.hasConsistentGeometry()) {
            debug.error("Schematic metadata kaydı tutarsız: " + name);
            return StartResult.INVALID_METADATA;
        }
        PluginSettings settings = settingsSupplier.get();
        if (metadata.width() > settings.maxDimension() || metadata.height() > settings.maxDimension()
                || metadata.length() > settings.maxDimension()) {
            Send.to(sender, Messages.error("regeneration.too-large-dimensions",
                    "dimensions", FormatUtil.dimensions(metadata.width(), metadata.height(), metadata.length()),
                    "max", settings.maxDimension()));
            return StartResult.TOO_LARGE;
        }
        long volume = metadata.totalBlocks();
        if (volume <= 0 || volume > settings.maxBlocks()) {
            Send.to(sender, Messages.error("regeneration.too-large-blocks",
                    "volume", volume,
                    "max", settings.maxBlocks()));
            return StartResult.TOO_LARGE;
        }
        if (Math.abs((long) metadata.minX()) > MAX_WORLD_COORDINATE
                || Math.abs((long) metadata.maxX()) > MAX_WORLD_COORDINATE
                || Math.abs((long) metadata.minZ()) > MAX_WORLD_COORDINATE
                || Math.abs((long) metadata.maxZ()) > MAX_WORLD_COORDINATE) {
            return StartResult.INVALID_COORDINATES;
        }
        World world = Bukkit.getWorld(metadata.world());
        if (world == null) {
            return StartResult.WORLD_MISSING;
        }
        if (metadata.minY() < world.getMinHeight() || metadata.maxY() >= world.getMaxHeight()) {
            return StartResult.OUTSIDE_WORLD_HEIGHT;
        }
        if (!guard.tryStartRegeneration(name)) {
            return StartResult.NAME_BUSY;
        }

        boolean loadStarted = false;
        try {
            Send.to(sender, Messages.info("regeneration.loading",
                    "name", name,
                    "dimensions", FormatUtil.dimensions(metadata.width(), metadata.height(), metadata.length()),
                    "blocks", FormatUtil.number(volume)));
            debug.usage("Yenileme için schematic yükleniyor: " + name + (sender == null ? " (zamanlayıcı)"
                    : ", isteyen=" + sender.getName()));
            repository.loadAsync(name, settings.maxSchematicFileBytes(), settings.maxBlocks())
                    .whenComplete((loaded, error) -> SchedulerUtil.runSync(plugin,
                            () -> onLoaded(sender, name, loaded, error)));
            loadStarted = true;
            return StartResult.STARTED;
        } catch (RuntimeException exception) {
            debug.logException("Yenileme başlatılamadı: " + name, exception);
            if (!loadStarted) {
                guard.finishRegeneration(name);
            }
            return StartResult.FAILED;
        }
    }

    private void onLoaded(CommandSender sender, String name, LoadedSchematic loaded, Throwable error) {
        if (error != null) {
            guard.finishRegeneration(name);
            Throwable cause = unwrap(error);
            debug.error("Schematic yüklenemedi: " + name + " (" + messageOf(cause) + ")", cause);
            Send.to(sender, Messages.error("regeneration.load-failed",
                    "name", name,
                    "error", messageOf(cause)));
            return;
        }
        if (!plugin.isEnabled()) {
            guard.finishRegeneration(name);
            return;
        }
        try {
            SchematicMetadata metadata = loaded.metadata();
            SchematicData data = loaded.data();
            if (data.width() != metadata.width() || data.height() != metadata.height()
                    || data.length() != metadata.length()) {
                throw new IllegalArgumentException("Schematic dosyası ile schematics.yml boyutları uyuşmuyor.");
            }
            if (repository.get(name) == null) {
                throw new IllegalArgumentException("Schematic kaydı artık mevcut değil.");
            }
            World world = Bukkit.getWorld(metadata.world());
            if (world == null) {
                guard.finishRegeneration(name);
                Send.to(sender, Messages.error("regeneration.world-missing", "world", metadata.world()));
                return;
            }
            if (metadata.minY() < world.getMinHeight() || metadata.maxY() >= world.getMaxHeight()) {
                guard.finishRegeneration(name);
                Send.to(sender, Messages.error("regeneration.outside-world-height"));
                return;
            }
            BlockData[] palette = parsePalette(data.palette());
            RegenerationJob job = new RegenerationJob(plugin, guard, ticketManager.newBatch(), settingsSupplier, debug,
                    this, sender, metadata, data, palette, world);
            activeJobs.put(name, job);
            try {
                job.start();
            } catch (RuntimeException exception) {
                activeJobs.remove(name, job);
                job.abortWithoutStart();
                throw exception;
            }
            Send.to(sender, Messages.info("regeneration.preparing", "name", name));
        } catch (RuntimeException exception) {
            guard.finishRegeneration(name);
            debug.logException("Yenileme başlatılamadı: " + name, exception);
            Send.to(sender, Messages.error("regeneration.start-failed",
                    "name", name,
                    "error", messageOf(exception)));
        }
    }

    void detach(String name, RegenerationJob job) {
        activeJobs.remove(name, job);
    }

    public boolean isAnyActive() {
        return !activeJobs.isEmpty();
    }

    public int activeJobCount() {
        return activeJobs.size();
    }

    public void shutdown() {
        for (RegenerationJob job : new ArrayList<>(activeJobs.values())) {
            job.cancel();
        }
        activeJobs.clear();
    }

    private static BlockData[] parsePalette(String[] strings) {
        BlockData[] parsed = new BlockData[strings.length];
        for (int i = 0; i < strings.length; i++) {
            try {
                parsed[i] = Bukkit.createBlockData(strings[i]);
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException("Paletteki blok durumu geçersiz: " + strings[i], exception);
            }
        }
        return parsed;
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
            return Messages.raw("common.unknown-error");
        }
        String message = throwable.getMessage();
        return message == null || message.isBlank() ? throwable.getClass().getSimpleName() : message;
    }

    public enum StartResult {
        STARTED,
        NOT_FOUND,
        NAME_BUSY,
        INVALID_METADATA,
        WORLD_MISSING,
        INVALID_COORDINATES,
        OUTSIDE_WORLD_HEIGHT,
        TOO_LARGE,
        DISABLED,
        FAILED
    }
}
