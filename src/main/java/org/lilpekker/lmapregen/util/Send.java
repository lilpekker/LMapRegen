package org.lilpekker.lmapregen.util;

import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class Send {

    private Send() {
    }

    public static void to(CommandSender sender, Component message) {
        if (sender == null) {
            return;
        }
        if (sender instanceof Player player && !player.isOnline()) {
            return;
        }
        sender.sendMessage(message);
    }
}
