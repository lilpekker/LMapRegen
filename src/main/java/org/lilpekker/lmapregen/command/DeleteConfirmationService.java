package org.lilpekker.lmapregen.command;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;


public final class DeleteConfirmationService {

    public static final long TIMEOUT_MILLIS = 20_000L;

    private final Map<UUID, PendingDelete> pendingByPlayer = new HashMap<>();
    private BukkitTask cleanupTask;

    public void start(Plugin plugin) {
        stop();
        cleanupTask = Bukkit.getScheduler().runTaskTimer(plugin, this::pruneExpired, 100L, 100L);
    }

    public void stop() {
        if (cleanupTask != null) {
            cleanupTask.cancel();
            cleanupTask = null;
        }
        pendingByPlayer.clear();
    }

    public PendingDelete request(UUID playerId, String schematic, long expectedCreatedAtEpochMillis) {
        pruneExpired();
        PendingDelete pending = new PendingDelete(
                UUID.randomUUID().toString().replace("-", ""),
                playerId,
                schematic,
                expectedCreatedAtEpochMillis,
                System.currentTimeMillis() + TIMEOUT_MILLIS);
        pendingByPlayer.put(playerId, pending);
        return pending;
    }


    public ConfirmResult confirm(UUID playerId, String schematic, String token,
                                 long currentCreatedAtEpochMillis) {
        return resolve(playerId, schematic, token, true, currentCreatedAtEpochMillis);
    }

    public ConfirmResult cancel(UUID playerId, String schematic, String token) {
        return resolve(playerId, schematic, token, false, 0L);
    }

    private ConfirmResult resolve(UUID playerId, String schematic, String token, boolean confirming,
                                  long currentCreatedAtEpochMillis) {
        pruneExpired();
        if (token == null || token.isBlank()) {
            return ConfirmResult.INVALID;
        }
        PendingDelete found = null;
        for (PendingDelete pending : pendingByPlayer.values()) {
            if (pending.token().equals(token)) {
                found = pending;
                break;
            }
        }
        if (found == null) {
            return ConfirmResult.EXPIRED;
        }
        if (!found.playerId().equals(playerId)) {
            return ConfirmResult.NOT_OWNER;
        }
        if (!found.schematic().equals(schematic)) {
            return ConfirmResult.INVALID;
        }
        pendingByPlayer.remove(found.playerId(), found);
        if (confirming && found.expectedCreatedAtEpochMillis() != currentCreatedAtEpochMillis) {
            return ConfirmResult.STALE;
        }
        return confirming ? ConfirmResult.CONFIRMED : ConfirmResult.CANCELLED;
    }

    private void pruneExpired() {
        long now = System.currentTimeMillis();
        pendingByPlayer.values().removeIf(pending -> pending.expiresAtEpochMillis() <= now);
    }

    public record PendingDelete(String token, UUID playerId, String schematic,
                                long expectedCreatedAtEpochMillis, long expiresAtEpochMillis) {

        public long remainingMillis() {
            return Math.max(0L, expiresAtEpochMillis - System.currentTimeMillis());
        }
    }

    public enum ConfirmResult {
        CONFIRMED,
        CANCELLED,
        INVALID,
        NOT_OWNER,
        EXPIRED,
        STALE
    }
}
