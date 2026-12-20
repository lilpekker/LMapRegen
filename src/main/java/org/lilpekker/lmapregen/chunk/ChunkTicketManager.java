package org.lilpekker.lmapregen.chunk;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;


public final class ChunkTicketManager {

    private final Plugin plugin;
    private final Map<ChunkKey, Integer> references = new HashMap<>();

    public ChunkTicketManager(Plugin plugin) {
        this.plugin = plugin;
    }

    public TicketBatch newBatch() {
        return new TicketBatch();
    }


    public void clear() {
        for (ChunkKey key : new ArrayList<>(references.keySet())) {
            removeTicket(key);
        }
        references.clear();
    }

    public final class TicketBatch {

        private final List<ChunkKey> keys = new ArrayList<>();
        private boolean released;

        private TicketBatch() {
        }

        public void acquire(Chunk chunk) {
            if (released) {
                return;
            }
            ChunkKey key = new ChunkKey(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ());
            int count = references.merge(key, 1, Integer::sum);
            if (count == 1) {
                try {
                    chunk.addPluginChunkTicket(plugin);
                } catch (RuntimeException exception) {
                    references.remove(key);
                    throw exception;
                }
            }
            keys.add(key);
        }

        public void releaseAll() {
            if (released) {
                return;
            }
            released = true;
            for (ChunkKey key : keys) {
                release(key);
            }
            keys.clear();
        }
    }

    private void release(ChunkKey key) {
        Integer count = references.get(key);
        if (count == null) {
            return;
        }
        if (count <= 1) {
            references.remove(key);
            removeTicket(key);
        } else {
            references.put(key, count - 1);
        }
    }

    private void removeTicket(ChunkKey key) {
        World world = Bukkit.getWorld(key.worldId());
        if (world != null && world.isChunkLoaded(key.x(), key.z())) {
            world.getChunkAt(key.x(), key.z()).removePluginChunkTicket(plugin);
        }
    }

    private record ChunkKey(UUID worldId, int x, int z) {
    }
}
