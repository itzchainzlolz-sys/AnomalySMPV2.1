package com.anomalysmp.listener;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.Settings;
import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.anomaly.Variant;
import com.anomalysmp.item.AnomalyItems;
import com.anomalysmp.ownership.OwnershipManager;
import com.anomalysmp.util.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Optional;

/** Consuming anomaly items, plus protection against destruction, spoofing and misuse of the items. */
public final class AnomalyItemListener implements Listener {

    private final AnomalySMP plugin;
    private final AnomalyItems items;
    private final OwnershipManager ownership;

    public AnomalyItemListener(AnomalySMP plugin, Settings settings, AnomalyItems items, OwnershipManager ownership) {
        this.plugin = plugin;
        this.items = items;
        this.ownership = ownership;
    }

    // ------------------------------------------------------------ consume

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        ItemStack held = event.getItem();
        EquipmentSlot hand = event.getHand();
        if (hand == null || !items.isTagged(held)) return;

        event.setCancelled(true);
        Player player = event.getPlayer();

        Optional<AnomalyStamp> read = items.read(held);
        if (read.isEmpty()) {
            player.getInventory().setItem(hand, null);
            plugin.getLogger().warning("Removed a forged/invalid anomaly item from " + player.getName());
            player.sendMessage(Msg.err("That item is invalid and was removed."));
            return;
        }
        AnomalyStamp stamp = read.get();

        // Only ONE exclusive of each anomaly may exist: reset / duplicate exclusives are rejected.
        if (stamp.variant() == Variant.EXCLUSIVE && !plugin.challenges().isValidExclusive(stamp.type(), stamp.serial())) {
            player.getInventory().setItem(hand, null);
            plugin.getLogger().warning("Removed an invalid exclusive " + stamp.type().id() + " (serial "
                    + stamp.serial() + ") from " + player.getName());
            player.sendMessage(Msg.err("That exclusive anomaly is no longer valid and was removed."));
            return;
        }

        switch (ownership.consume(player.getUniqueId(), stamp)) {
            case SERIAL_IN_USE -> {
                // A copy of this exact anomaly is already active: this item is a duplicate.
                player.getInventory().setItem(hand, null);
                plugin.getLogger().warning("Removed a duplicate anomaly item (serial " + stamp.serial()
                        + ") from " + player.getName());
                player.sendMessage(Msg.err("That item is invalid and was removed."));
            }
            case ALREADY_OWNS -> {
                // Private feedback only; never announced server-wide.
                player.sendMessage(Msg.err("You already hold an anomaly. Withdraw it first with /anomaly withdraw."));
            }
            case SUCCESS -> {
                player.getInventory().setItem(hand, null);
                player.showTitle(Title.title(
                        Component.text(stamp.type().displayName(), stamp.type().color()),
                        Component.text(stamp.variant().displayName() + " Anomaly", NamedTextColor.GRAY)));
                player.playSound(player.getLocation(), "block.beacon.activate", SoundCategory.PLAYERS, 1.0f, 1.3f);
                player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1, 0),
                        30, 0.4, 0.6, 0.4, 0.05);
            }
        }
    }

    // ------------------------------------------------------------ dropped item protection

    /** Covers every way an anomaly item can become an entity (Q-drop, death, withdraw overflow, containers). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onItemSpawn(ItemSpawnEvent event) {
        if (items.isTagged(event.getEntity().getItemStack())) {
            items.protect(event.getEntity());
        }
    }

    @EventHandler
    public void onDespawn(ItemDespawnEvent event) {
        if (items.isTagged(event.getEntity().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onItemDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Item item && items.isTagged(item.getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onHopperPickup(InventoryPickupItemEvent event) {
        if (items.isTagged(event.getItem().getItemStack())) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------ misuse prevention

    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        for (ItemStack stack : event.getInventory().getMatrix()) {
            if (items.isTagged(stack)) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        for (ItemStack stack : event.getInventory().getContents()) {
            if (items.isTagged(stack)) {
                event.setResult(null);
                return;
            }
        }
    }
}
