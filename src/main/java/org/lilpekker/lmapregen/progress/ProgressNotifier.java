package org.lilpekker.lmapregen.progress;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.lilpekker.lmapregen.util.Messages;

import java.util.Locale;

public final class ProgressNotifier {

    public static final String ADMIN_PERMISSION = "lmapregen.admin";

    private ProgressNotifier() {
    }

    public static void sendActionBar(Player player, Component component) {
        if (player != null && player.isOnline()) {
            player.sendActionBar(component);
        }
    }

    public static void broadcastAdmins(Component component) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission(ADMIN_PERMISSION)) {
                player.sendActionBar(component);
            }
        }
    }

    public static Component preparing(String name, int remainingChunks) {
        return Messages.prefix().append(Messages.text("progress.preparing",
                "name", name,
                "remaining", remainingChunks));
    }

    public static Component working(String name, String stageKey, int done, int total) {
        return Messages.prefix().append(Messages.text("progress.working",
                "name", name,
                "stage", Messages.raw(stageKey),
                "percent", percent(done, total),
                "done", done,
                "total", total));
    }

    public static int percent(long done, long total) {
        if (total <= 0) {
            return 100;
        }
        long value = done * 100L / total;
        return (int) Math.max(0L, Math.min(100L, value));
    }

    public static String percentText(long done, long total) {
        return String.format(Locale.ROOT, "%%%d", percent(done, total));
    }
}
