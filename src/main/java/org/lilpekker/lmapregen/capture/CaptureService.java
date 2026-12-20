package org.lilpekker.lmapregen.capture;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.lilpekker.lmapregen.LMapRegen;
import org.lilpekker.lmapregen.chunk.ChunkTicketManager;
import org.lilpekker.lmapregen.config.PluginSettings;
import org.lilpekker.lmapregen.debug.DebugLogger;
import org.lilpekker.lmapregen.operation.OperationGuard;
import org.lilpekker.lmapregen.schematic.SchematicRepository;
import org.lilpekker.lmapregen.selection.Selection;
import org.lilpekker.lmapregen.selection.SelectionManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;


public final class CaptureService {

    private static final int MAX_WORLD_COORDINATE = 30_000_000;

    private final LMapRegen plugin;
    private final OperationGuard guard;
    private final SchematicRepository repository;
    private final ChunkTicketManager ticketManager;
    private final Supplier<PluginSettings> settingsSupplier;
    private final SelectionManager selectionManager;
    private final DebugLogger debug;
    private final Map<UUID, CaptureTask> activeTasks = new HashMap<>();

    public CaptureService(LMapRegen plugin, OperationGuard guard, SchematicRepository repository,
                          ChunkTicketManager ticketManager, Supplier<PluginSettings> settingsSupplier,
                          SelectionManager selectionManager, DebugLogger debug) {
        this.plugin = plugin;
        this.guard = guard;
        this.repository = repository;
        this.ticketManager = ticketManager;
        this.settingsSupplier = settingsSupplier;
        this.selectionManager = selectionManager;
        this.debug = debug;
    }

    public StartResult start(Player player, String name, boolean overwrite) {
        if (!plugin.isEnabled()) {
            return StartResult.DISABLED;
        }
        if (activeTasks.containsKey(player.getUniqueId())) {
            return StartResult.PLAYER_BUSY;
        }
        if (repository.exists(name) && !overwrite) {
            return StartResult.ALREADY_EXISTS;
        }
        if (!guard.tryStartCapture(name)) {
            return StartResult.NAME_BUSY;
        }
        boolean started = false;
        try {
            Selection selection = selectionManager.get(player.getUniqueId());
            if (selection == null || !selection.hasAnyPoint()) {
                return StartResult.NO_SELECTION;
            }
            if (!selection.isComplete()) {
                return StartResult.INCOMPLETE_SELECTION;
            }
            World world = Bukkit.getWorld(selection.worldId());
            if (world == null) {
                return StartResult.WORLD_MISSING;
            }
            int minX = selection.minX();
            int minY = selection.minY();
            int minZ = selection.minZ();
            int maxX = selection.maxX();
            int maxY = selection.maxY();
            int maxZ = selection.maxZ();
            if (Math.abs((long) minX) > MAX_WORLD_COORDINATE || Math.abs((long) maxX) > MAX_WORLD_COORDINATE
                    || Math.abs((long) minZ) > MAX_WORLD_COORDINATE || Math.abs((long) maxZ) > MAX_WORLD_COORDINATE) {
                return StartResult.INVALID_COORDINATES;
            }
            if (minY < world.getMinHeight() || maxY >= world.getMaxHeight()) {
                return StartResult.OUTSIDE_WORLD_HEIGHT;
            }
            int width = selection.width();
            int height = selection.height();
            int length = selection.length();
            PluginSettings settings = settingsSupplier.get();
            if (width > settings.maxDimension() || height > settings.maxDimension() || length > settings.maxDimension()) {
                return StartResult.TOO_WIDE;
            }
            long volume = selection.volume();
            if (volume > settings.maxBlocks()) {
                return StartResult.TOO_LARGE;
            }
            if (volume > Integer.MAX_VALUE) {
                return StartResult.TOO_LARGE;
            }
            Region region = new Region(minX, minY, minZ, maxX, maxY, maxZ, width, height, length);
            CaptureTask task = new CaptureTask(plugin, guard, repository, ticketManager, settingsSupplier, debug,
                    this, player.getUniqueId(), player.getName(), name, world, region);
            activeTasks.put(player.getUniqueId(), task);
            task.start();
            started = true;
            return StartResult.STARTED;
        } catch (RuntimeException exception) {
            debug.logException("Schematic olusturma baslatilamadi: " + name, exception);
            return StartResult.FAILED;
        } finally {
            if (!started) {
                guard.finishCapture(name);
            }
        }
    }

    void detach(UUID playerId, CaptureTask task) {
        activeTasks.remove(playerId, task);
    }

    public boolean isPlayerBusy(UUID playerId) {
        return activeTasks.containsKey(playerId);
    }

    public boolean isAnyActive() {
        return !activeTasks.isEmpty();
    }


    public void shutdown() {
        for (CaptureTask task : new ArrayList<>(activeTasks.values())) {
            task.cancel();
        }
        activeTasks.clear();
    }

    public enum StartResult {
        STARTED,
        ALREADY_EXISTS,
        PLAYER_BUSY,
        NAME_BUSY,
        NO_SELECTION,
        INCOMPLETE_SELECTION,
        WORLD_MISSING,
        INVALID_COORDINATES,
        OUTSIDE_WORLD_HEIGHT,
        TOO_WIDE,
        TOO_LARGE,
        DISABLED,
        FAILED
    }

    public record Region(int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                         int width, int height, int length) {

        public int volume() {
            return width * height * length;
        }

        public int minChunkX() {
            return minX >> 4;
        }

        public int maxChunkX() {
            return maxX >> 4;
        }

        public int minChunkZ() {
            return minZ >> 4;
        }

        public int maxChunkZ() {
            return maxZ >> 4;
        }
    }
}
