package org.lilpekker.lmapregen.chunk;

import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.lilpekker.lmapregen.config.PluginSettings;
import org.lilpekker.lmapregen.util.SchedulerUtil;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;


public final class ChunkPreloader {

    private final Plugin plugin;
    private final World world;
    private final ChunkTicketManager.TicketBatch tickets;
    private final Deque<Long> pending = new ArrayDeque<>();
    private int inFlight;
    private Throwable failure;
    private boolean cancelled;

    public ChunkPreloader(Plugin plugin, ChunkTicketManager.TicketBatch tickets, World world,
                          int minChunkX, int maxChunkX, int minChunkZ, int maxChunkZ) {
        this.plugin = plugin;
        this.world = world;
        this.tickets = tickets;
        for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
            for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
                if (world.isChunkLoaded(chunkX, chunkZ)) {
                    tickets.acquire(world.getChunkAt(chunkX, chunkZ));
                } else {
                    pending.add(pack(chunkX, chunkZ));
                }
            }
        }
    }

    public void tick(PluginSettings settings) {
        if (cancelled || failure != null) {
            return;
        }
        int started = 0;
        int maxNew = settings.chunkLoadsPerTick();
        int maxConcurrent = settings.maxConcurrentChunkLoads();
        while (started < maxNew && inFlight < maxConcurrent && !pending.isEmpty()) {
            startLoad(pending.poll());
            started++;
        }
    }

    public boolean isReady() {
        return failure == null && pending.isEmpty() && inFlight == 0;
    }

    public Throwable failure() {
        return failure;
    }

    public int pendingChunks() {
        return pending.size();
    }

    public void cancel() {
        cancelled = true;
        pending.clear();
    }

    private void startLoad(long packed) {
        int chunkX = unpackX(packed);
        int chunkZ = unpackZ(packed);
        inFlight++;
        CompletableFuture<Chunk> future;
        try {
            future = world.getChunkAtAsync(chunkX, chunkZ, true);
        } catch (RuntimeException exception) {
            inFlight--;
            failure = exception;
            return;
        }
        future.whenComplete((chunk, error) -> {
            if (cancelled) {
                return;
            }
            SchedulerUtil.runSync(plugin, () -> complete(chunkX, chunkZ, chunk, error));
        });
    }

    private void complete(int chunkX, int chunkZ, Chunk chunk, Throwable error) {
        inFlight--;
        if (cancelled || failure != null) {
            return;
        }
        if (error != null) {
            Throwable cause = error instanceof CompletionException && error.getCause() != null
                    ? error.getCause() : error;
            failure = cause;
            return;
        }
        if (chunk == null) {
            failure = new IllegalStateException("Chunk yüklenemedi: " + chunkX + ", " + chunkZ);
            return;
        }
        try {
            tickets.acquire(chunk);
        } catch (RuntimeException exception) {
            failure = exception;
        }
    }

    private static long pack(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
    }

    private static int unpackX(long packed) {
        return (int) (packed >> 32);
    }

    private static int unpackZ(long packed) {
        return (int) packed;
    }
}
