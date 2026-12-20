package org.lilpekker.lmapregen.config;

import org.bukkit.configuration.file.FileConfiguration;
import org.lilpekker.lmapregen.util.SchematicNames;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class SettingsLoader {

    public static final int ABSOLUTE_MAX_DIMENSION = 32_767;

    private SettingsLoader() {
    }

    public static LoadResult load(FileConfiguration config) {
        List<String> warnings = new ArrayList<>();

        String rawMode = config.getString("debug.mode", "OFF");
        DebugMode debugMode = DebugMode.parse(rawMode);
        if (debugMode == null) {
            warnings.add("debug.mode gecersiz ('" + rawMode + "'); OFF kullaniliyor.");
            debugMode = DebugMode.OFF;
        }

        int maxBlocks = readInt(config, "limits.max-blocks", 250_000, 1, 10_000_000, warnings);
        int maxDimension = readInt(config, "limits.max-dimension", 512, 1, ABSOLUTE_MAX_DIMENSION, warnings);
        int blocksPerTick = readInt(config, "performance.blocks-per-tick", 2000, 1, 100_000, warnings);
        int captureBlocksPerTick = readInt(config, "performance.capture-blocks-per-tick", 2000, 1, 100_000, warnings);
        int targetTickTime = readInt(config, "performance.target-tick-time-ms", 5, 1, 40, warnings);
        int captureTargetTickTime = readInt(config, "performance.capture-target-tick-time-ms", 5, 1, 40, warnings);
        int maxConcurrentChunkLoads = readInt(config, "performance.max-concurrent-chunk-loads", 4, 1, 32, warnings);
        int chunkLoadsPerTick = readInt(config, "performance.chunk-loads-per-tick", 4, 1, 32, warnings);
        int maxFileMb = readInt(config, "performance.max-schematic-file-size-mb", 32, 1, 512, warnings);
        boolean progressActionBar = config.getBoolean("progress.action-bar", true);
        int progressInterval = readInt(config, "progress.update-interval-ticks", 10, 1, 200, warnings);
        int listPageSize = readInt(config, "list.page-size", 5, 1, 50, warnings);

        boolean schedulerEnabled = config.getBoolean("scheduler.enabled", false);
        List<PluginSettings.ScheduledRefresh> refreshes = new ArrayList<>();
        Object rawTasks = config.get("scheduler.tasks");
        List<?> rawTaskList = List.of();
        if (rawTasks instanceof List<?> list) {
            rawTaskList = list;
        } else if (rawTasks != null) {
            warnings.add("scheduler.tasks bir liste olmali; zamanlayici gorevleri yok sayildi.");
        }
        Set<String> seen = new HashSet<>();
        for (Object rawTask : rawTaskList) {
            if (!(rawTask instanceof Map<?, ?> task)) {
                warnings.add("scheduler.tasks icindeki harita olmayan giris atlandi.");
                continue;
            }
            Object rawSchematic = task.get("schematic");
            if (!(rawSchematic instanceof String schematicText)) {
                warnings.add("scheduler.tasks icinde 'schematic' alani olmayan gorev atlandi.");
                continue;
            }
            Optional<String> normalized = SchematicNames.normalize(schematicText);
            if (normalized.isEmpty()) {
                warnings.add("Zamanlayici gorevi gecersiz schematic adi iceriyor: '" + schematicText + "'.");
                continue;
            }
            Object rawInterval = task.get("interval-seconds");
            if (!(rawInterval instanceof Number intervalNumber)) {
                warnings.add("Zamanlayici gorevi icin 'interval-seconds' sayisal olmali: " + normalized.get());
                continue;
            }
            long intervalSeconds = intervalNumber.longValue();
            if (intervalNumber.doubleValue() != intervalSeconds || intervalSeconds < 1 || intervalSeconds > 31_536_000L) {
                warnings.add("Zamanlayici araligi 1 saniye ile 365 gun arasinda tam sayi olmali: " + normalized.get());
                continue;
            }
            if (!seen.add(normalized.get())) {
                warnings.add("Ayni schematic icin birden fazla zamanlayici gorevi tanimlanmis; tekrarlar atlandi: "
                        + normalized.get());
                continue;
            }
            refreshes.add(new PluginSettings.ScheduledRefresh(normalized.get(), intervalSeconds));
        }
        if (schedulerEnabled && refreshes.isEmpty()) {
            warnings.add("scheduler.enabled true ancak gecerli gorev tanimlanmamis.");
        }

        PluginSettings settings = new PluginSettings(
                debugMode, maxBlocks, maxDimension, blocksPerTick, captureBlocksPerTick,
                targetTickTime, captureTargetTickTime,
                maxConcurrentChunkLoads, chunkLoadsPerTick, maxFileMb, progressActionBar,
                progressInterval, listPageSize, schedulerEnabled, refreshes);
        return new LoadResult(settings, List.copyOf(warnings));
    }

    private static int readInt(FileConfiguration config, String path, int fallback, int min, int max,
                               List<String> warnings) {
        Object raw = config.get(path);
        if (raw == null) {
            return fallback;
        }
        if (!(raw instanceof Number number)) {
            warnings.add(path + " sayisal olmali; varsayilan " + fallback + " kullaniliyor.");
            return fallback;
        }
        long value = number.longValue();
        if (number.doubleValue() != value) {
            warnings.add(path + " tam sayi olmali; varsayilan " + fallback + " kullaniliyor.");
            return fallback;
        }
        if (value < min || value > max) {
            int clamped = (int) Math.max(min, Math.min(max, value));
            warnings.add(path + " aralik disinda (" + min + "-" + max + "); " + clamped + " kullaniliyor.");
            return clamped;
        }
        return (int) value;
    }

    public record LoadResult(PluginSettings settings, List<String> warnings) {
    }
}
