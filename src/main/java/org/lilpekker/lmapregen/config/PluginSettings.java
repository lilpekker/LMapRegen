package org.lilpekker.lmapregen.config;

import java.util.List;

public record PluginSettings(
        DebugMode debugMode,
        int maxBlocks,
        int maxDimension,
        int blocksPerTick,
        int captureBlocksPerTick,
        int targetTickTimeMillis,
        int captureTargetTickTimeMillis,
        int maxConcurrentChunkLoads,
        int chunkLoadsPerTick,
        int maxSchematicFileSizeMb,
        boolean progressActionBar,
        int progressUpdateIntervalTicks,
        int listPageSize,
        boolean schedulerEnabled,
        List<ScheduledRefresh> scheduledRefreshes
) {

    public PluginSettings {
        scheduledRefreshes = List.copyOf(scheduledRefreshes);
    }

    public long maxSchematicFileBytes() {
        return maxSchematicFileSizeMb * 1024L * 1024L;
    }

    public record ScheduledRefresh(String schematic, long intervalSeconds) {
    }
}
