package org.lilpekker.lmapregen.selection;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.lilpekker.lmapregen.util.Messages;

import java.util.List;
import java.util.Map;

public final class SelectionToolService {

    private final NamespacedKey toolKey;

    public SelectionToolService(Plugin plugin) {
        this.toolKey = new NamespacedKey(plugin, "selection_tool");
    }

    public ItemStack createTool() {
        ItemStack item = new ItemStack(Material.DIAMOND_AXE);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(Messages.raw("tool.name"), NamedTextColor.AQUA)
                .decoration(TextDecoration.ITALIC, false)
                .decoration(TextDecoration.BOLD, true));
        meta.lore(List.of(
                Component.text(Messages.raw("tool.lore.pos1"), NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false),
                Component.text(Messages.raw("tool.lore.pos2"), NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false),
                Component.text(Messages.raw("tool.lore.usage"), NamedTextColor.DARK_GRAY)
                        .decoration(TextDecoration.ITALIC, false)));
        meta.setUnbreakable(true);
        meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ATTRIBUTES);
        meta.getPersistentDataContainer().set(toolKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean give(Player player) {
        if (player.getInventory().firstEmpty() < 0) {
            return false;
        }
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(createTool());
        for (ItemStack leftover : leftovers.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
        return true;
    }

    public boolean isSelectionTool(ItemStack item) {
        if (item == null || item.getType() != Material.DIAMOND_AXE || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        Byte marker = meta.getPersistentDataContainer().get(toolKey, PersistentDataType.BYTE);
        return marker != null && marker == 1;
    }

    public boolean isHoldingTool(Player player) {
        return isSelectionTool(player.getInventory().getItemInMainHand())
                || isSelectionTool(player.getInventory().getItemInOffHand());
    }
}
