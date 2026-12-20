package org.lilpekker.lmapregen.selection;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.lilpekker.lmapregen.debug.DebugLogger;
import org.lilpekker.lmapregen.util.FormatUtil;
import org.lilpekker.lmapregen.util.Messages;

public final class SelectionListener implements Listener {

    private final SelectionManager selectionManager;
    private final SelectionToolService toolService;
    private final DebugLogger debug;

    public SelectionListener(SelectionManager selectionManager, SelectionToolService toolService, DebugLogger debug) {
        this.selectionManager = selectionManager;
        this.toolService = toolService;
        this.debug = debug;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        ItemStack usedItem = event.getItem();
        if (!toolService.isSelectionTool(usedItem)) {
            return;
        }
        Player player = event.getPlayer();
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null) {
            return;
        }
        SelectionManager.Corner corner;
        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            corner = SelectionManager.Corner.POS1;
        } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            corner = SelectionManager.Corner.POS2;
        } else {
            return;
        }

        SelectionPoint point = new SelectionPoint(block.getWorld().getUID(), block.getWorld().getName(),
                block.getX(), block.getY(), block.getZ());
        SelectionManager.SelectionUpdate update = selectionManager.select(player.getUniqueId(), point, corner);
        Selection selection = update.selection();

        String cornerKey = update.corner() == SelectionManager.Corner.POS1 ? "selection.pos1" : "selection.pos2";
        player.sendMessage(Messages.success(cornerKey,
                "coords", point.coordinates(),
                "world", point.worldName()));
        if (update.resetOther()) {
            player.sendMessage(Messages.warning("selection.reset-other"));
        }
        if (selection.isComplete()) {
            player.sendMessage(Messages.success("selection.complete",
                    "dimensions", FormatUtil.dimensions(selection.width(), selection.height(), selection.length()),
                    "volume", FormatUtil.number(selection.volume())));
            player.sendMessage(Messages.info("selection.save-hint"));
        } else {
            player.sendMessage(Messages.info("selection.other-point"));
        }
        debug.usage("Seçim güncellendi: oyuncu=" + player.getName() + ", " + update.corner()
                + "=" + point.coordinates() + ", dünya=" + point.worldName());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBlockBreak(BlockBreakEvent event) {
        if (toolService.isHoldingTool(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (toolService.isHoldingTool(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onItemDamage(PlayerItemDamageEvent event) {
        if (toolService.isSelectionTool(event.getItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player && toolService.isHoldingTool(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (toolService.isHoldingTool(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        selectionManager.remove(event.getPlayer().getUniqueId());
        debug.usage("Oyuncu ayrıldı, seçimi RAM'den silindi: " + event.getPlayer().getName());
    }
}
