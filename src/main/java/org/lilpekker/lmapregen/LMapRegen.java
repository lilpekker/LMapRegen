package org.lilpekker.lmapregen;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.lilpekker.lmapregen.capture.CaptureService;
import org.lilpekker.lmapregen.chunk.ChunkTicketManager;
import org.lilpekker.lmapregen.command.DeleteConfirmationService;
import org.lilpekker.lmapregen.command.MapregenCommand;
import org.lilpekker.lmapregen.config.PluginSettings;
import org.lilpekker.lmapregen.config.SettingsLoader;
import org.lilpekker.lmapregen.debug.DebugLogger;
import org.lilpekker.lmapregen.operation.OperationGuard;
import org.lilpekker.lmapregen.regen.RegenerationService;
import org.lilpekker.lmapregen.scheduler.SchedulerService;
import org.lilpekker.lmapregen.schematic.SchematicRepository;
import org.lilpekker.lmapregen.selection.SelectionListener;
import org.lilpekker.lmapregen.selection.SelectionManager;
import org.lilpekker.lmapregen.selection.SelectionToolService;
import org.lilpekker.lmapregen.util.Messages;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;

public final class LMapRegen extends JavaPlugin {

    private static final long IO_SHUTDOWN_TIMEOUT_SECONDS = 5L;

    private final AtomicReference<PluginSettings> settings = new AtomicReference<>();

    private DebugLogger debug;
    private ExecutorService ioExecutor;
    private SchematicRepository repository;
    private OperationGuard guard;
    private ChunkTicketManager ticketManager;
    private SelectionManager selectionManager;
    private SelectionToolService selectionToolService;
    private CaptureService captureService;
    private RegenerationService regenerationService;
    private DeleteConfirmationService deleteConfirmationService;
    private SchedulerService schedulerService;

    @Override
    public void onEnable() {
        long startedNanos = System.nanoTime();
        saveDefaultConfig();
        Messages.load(this);
        SettingsLoader.LoadResult loadResult = SettingsLoader.load(getConfig());
        settings.set(loadResult.settings());
        debug = new DebugLogger(getLogger(), loadResult.settings().debugMode());
        for (String warning : loadResult.warnings()) {
            getLogger().warning("config.yml: " + warning);
        }

        ioExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "LMapRegen-IO");
            thread.setDaemon(true);
            return thread;
        });

        repository = new SchematicRepository(this, ioExecutor);
        try {
            repository.initialize();
        } catch (RuntimeException exception) {
            getLogger().log(Level.SEVERE, "Schematic deposu başlatılamadı; plugin devre dışı bırakılıyor.",
                    exception);
            ioExecutor.shutdownNow();
            throw new IllegalStateException("LMapRegen başlatılamadı: schematic deposu hazırlanamadı.", exception);
        }

        guard = new OperationGuard();
        ticketManager = new ChunkTicketManager(this);
        selectionManager = new SelectionManager();
        selectionToolService = new SelectionToolService(this);
        captureService = new CaptureService(this, guard, repository, ticketManager, settings::get,
                selectionManager, debug);
        regenerationService = new RegenerationService(this, guard, repository, ticketManager, settings::get, debug);
        deleteConfirmationService = new DeleteConfirmationService();
        deleteConfirmationService.start(this);
        schedulerService = new SchedulerService(this, regenerationService, repository, debug);

        PluginCommand command = getCommand("mapregen");
        if (command == null) {
            shutdownServices();
            throw new IllegalStateException("plugin.yml içinde mapregen komutu tanımlı değil.");
        }
        MapregenCommand executor = new MapregenCommand(this, repository, selectionManager, selectionToolService,
                captureService, regenerationService, deleteConfirmationService, debug);
        command.setExecutor(executor);
        command.setTabCompleter(executor);

        getServer().getPluginManager().registerEvents(
                new SelectionListener(selectionManager, selectionToolService, debug), this);

        schedulerService.reload(settings.get());

        long elapsedMillis = (System.nanoTime() - startedNanos) / 1_000_000L;
        getLogger().info("LMapRegen " + getPluginMeta().getVersion() + " etkinleştirildi. Kayıtlı schematic: "
                + repository.list().size() + ", zamanlayıcı görevi: " + schedulerService.taskCount()
                + ", debug: " + settings.get().debugMode() + " (" + elapsedMillis + " ms)");
        debug.usage("Plugin etkinleştirildi. Veri klasörü: " + getDataFolder().getAbsolutePath());
    }

    @Override
    public void onDisable() {
        shutdownServices();
        if (ioExecutor != null) {
            ioExecutor.shutdown();
            try {
                if (!ioExecutor.awaitTermination(IO_SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    ioExecutor.shutdownNow();
                }
            } catch (InterruptedException exception) {
                ioExecutor.shutdownNow();
                Thread.currentThread().interrupt();
            }
            ioExecutor = null;
        }
        if (debug != null) {
            debug.usage("Plugin devre dışı bırakıldı.");
        }
        getLogger().info("LMapRegen devre dışı bırakıldı.");
    }

    private void shutdownServices() {
        if (schedulerService != null) {
            schedulerService.cancelAll();
        }
        if (captureService != null) {
            captureService.shutdown();
        }
        if (regenerationService != null) {
            regenerationService.shutdown();
        }
        if (deleteConfirmationService != null) {
            deleteConfirmationService.stop();
        }
        if (guard != null) {
            guard.clear();
        }
        if (ticketManager != null) {
            ticketManager.clear();
        }
        if (selectionManager != null) {
            selectionManager.clear();
        }
    }

    public ReloadOutcome reloadPlugin() {
        reloadConfig();
        Messages.load(this);
        SettingsLoader.LoadResult result = SettingsLoader.load(getConfig());
        settings.set(result.settings());
        if (debug != null) {
            debug.setMode(result.settings().debugMode());
        }
        if (schedulerService != null) {
            schedulerService.reload(result.settings());
        }
        if (debug != null) {
            debug.usage("Yapılandırma yeniden yüklendi. Uyarı sayısı: " + result.warnings().size());
        }
        return new ReloadOutcome(result.settings(), result.warnings());
    }

    public PluginSettings settings() {
        return settings.get();
    }

    public OperationGuard guard() {
        return guard;
    }

    public int activeRegenerationCount() {
        return regenerationService == null ? 0 : regenerationService.activeJobCount();
    }

    public boolean isCaptureActive() {
        return captureService != null && captureService.isAnyActive();
    }

    public record ReloadOutcome(PluginSettings settings, List<String> warnings) {

        public ReloadOutcome {
            warnings = List.copyOf(warnings);
        }
    }
}
