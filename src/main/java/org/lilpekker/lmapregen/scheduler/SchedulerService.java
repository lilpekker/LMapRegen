package org.lilpekker.lmapregen.scheduler;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.lilpekker.lmapregen.config.PluginSettings;
import org.lilpekker.lmapregen.debug.DebugLogger;
import org.lilpekker.lmapregen.regen.RegenerationService;
import org.lilpekker.lmapregen.schematic.SchematicRepository;

import java.util.LinkedHashMap;
import java.util.Map;

public final class SchedulerService {

    private final Plugin plugin;
    private final RegenerationService regenerationService;
    private final SchematicRepository repository;
    private final DebugLogger debug;
    private final Map<String, BukkitTask> tasks = new LinkedHashMap<>();

    public SchedulerService(Plugin plugin, RegenerationService regenerationService,
                            SchematicRepository repository, DebugLogger debug) {
        this.plugin = plugin;
        this.regenerationService = regenerationService;
        this.repository = repository;
        this.debug = debug;
    }

    public void reload(PluginSettings settings) {
        cancelAll();
        if (!settings.schedulerEnabled()) {
            debug.usage("Zamanlayıcı devre dışı.");
            return;
        }
        for (PluginSettings.ScheduledRefresh refresh : settings.scheduledRefreshes()) {
            String name = refresh.schematic();
            if (!repository.exists(name)) {
                plugin.getLogger().warning("Zamanlayıcı görevi için kayıtlı schematic bulunamadı, atlandı: " + name);
                debug.error("Zamanlayıcı görevi atlandı; kayıtlı olmayan schematic: " + name);
                continue;
            }
            long intervalTicks = refresh.intervalSeconds() * 20L;
            try {
                BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> trigger(name),
                        intervalTicks, intervalTicks);
                tasks.put(name, task);
                debug.usage("Zamanlayıcı görevi eklendi: " + name + ", aralık=" + refresh.intervalSeconds() + " sn");
            } catch (RuntimeException exception) {
                debug.logException("Zamanlayıcı görevi oluşturulamadı: " + name, exception);
            }
        }
    }

    private void trigger(String name) {
        if (!plugin.isEnabled()) {
            return;
        }
        if (!repository.exists(name)) {
            plugin.getLogger().warning("Zamanlayıcı görevi için schematic artık kayıtlı değil, atlandı: " + name);
            debug.error("Zamanlayıcı görevi atlandı; schematic artık kayıtlı değil: " + name);
            return;
        }
        RegenerationService.StartResult result = regenerationService.start(null, name);
        switch (result) {
            case STARTED -> debug.usage("Zamanlayıcı yenilemesi başlatıldı: " + name);
            case NAME_BUSY -> debug.usage("Zamanlayıcı yenilemesi atlandı; aynı schematic için işlem sürüyor: " + name);
            case TOO_LARGE -> debug.error("Zamanlayıcı yenilemesi atlandı; schematic limitleri aşıyor: " + name);
            default -> debug.error("Zamanlayıcı yenilemesi başlatılamadı: " + name + " (" + result + ")");
        }
    }

    public void cancelAll() {
        for (BukkitTask task : tasks.values()) {
            task.cancel();
        }
        tasks.clear();
    }

    public int taskCount() {
        return tasks.size();
    }
}
