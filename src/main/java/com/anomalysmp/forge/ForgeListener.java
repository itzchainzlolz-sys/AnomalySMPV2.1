package com.anomalysmp.forge;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.util.Msg;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.Optional;

/** Opening the Forge, placing it (admins only), protecting it, and routing GUI events. */
public final class ForgeListener implements Listener {

    private static final String ADMIN = "anomalysmp.admin";

    private final AnomalySMP plugin;

    public ForgeListener(AnomalySMP plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------ opening

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractBlock(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND) return;
        Block b = e.getClickedBlock();
        if (b == null || b.getType() != Material.BARRIER) return;
        Optional<Forge> forge = plugin.forges().at(b);
        if (forge.isEmpty()) return;
        Player p = e.getPlayer();
        if (p.isSneaking() && e.getItem() != null) return;
        e.setCancelled(true);
        openOnce(p, forge.get().id());
    }

    /**
     * Right-clicking the Interaction entity fires an "at entity" event and then a plain one; handle whichever
     * arrives first and ignore the duplicate, so the window opens exactly once.
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Entity target = e.getRightClicked();
        if (!(target instanceof Interaction)) return;
        Integer id = plugin.forges().forgeIdOf(target);
        if (id == null) return;
        e.setCancelled(true);
        openOnce(e.getPlayer(), id);
    }

    private final java.util.Map<java.util.UUID, Long> lastOpen = new java.util.HashMap<>();

    private void openOnce(Player p, int forgeId) {
        long now = System.currentTimeMillis();
        Long last = lastOpen.get(p.getUniqueId());
        if (last != null && now - last < 400) return;
        lastOpen.put(p.getUniqueId(), now);
        plugin.forges().byId(forgeId).ifPresent(f -> plugin.menus().open(p, f));
    }

    // ------------------------------------------------------------ placing (admins only)

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!plugin.forgeItems().isForgeItem(e.getItemInHand())) return;
        Player p = e.getPlayer();
        if (!p.hasPermission(ADMIN)) {
            e.setCancelled(true);
            Msg.sendErr(p, "Only admins can place an Anomaly Forge.");
            return;
        }
        Forge f = plugin.forges().place(e.getBlockPlaced().getLocation());
        Msg.sendOk(p, "Anomaly Forge #" + f.id() + " placed.");
    }

    // ------------------------------------------------------------ protection

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBreak(BlockBreakEvent e) {
        if (plugin.forges().at(e.getBlock()).isPresent()) {
            e.setCancelled(true);
            Msg.sendErr(e.getPlayer(), "The Forge can't be broken. Admins: /anomalyadmin forge remove.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> plugin.forges().at(b).isPresent());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> plugin.forges().at(b).isPresent());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        for (Block b : e.getBlocks()) {
            if (plugin.forges().at(b).isPresent()) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        for (Block b : e.getBlocks()) {
            if (plugin.forges().at(b).isPresent()) {
                e.setCancelled(true);
                return;
            }
        }
    }

    // ------------------------------------------------------------ GUI routing

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        plugin.menus().handleClick(e);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        plugin.menus().handleDrag(e);
    }

    /**
     * The Forge's crafting window is a real workbench view, so vanilla would try to show vanilla recipe results.
     * Only anomalies can ever be crafted here: the result is replaced with the anomaly preview (or nothing).
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareCraft(PrepareItemCraftEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof ForgeMenu menu) {
            e.getInventory().setResult(plugin.menus().resultFor(menu));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent e) {
        plugin.menus().handleClose(e);
    }
}
