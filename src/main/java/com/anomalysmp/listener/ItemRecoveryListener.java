package com.anomalysmp.listener;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.forge.Forge;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.util.Vector;

import java.util.Optional;
import java.util.Set;

/**
 * Anomaly items can't be burned or despawned, but plugins can't stop the void. If a verified anomaly item
 * vanishes for one of those reasons it is silently restored above the nearest Forge (or world spawn),
 * so an anomaly can never be permanently lost. Silent by design: no announcement.
 */
public final class ItemRecoveryListener implements Listener {

    private static final Set<String> RECOVER = Set.of("DEATH", "DESPAWN", "OUT_OF_WORLD", "EXPLODE");

    private final AnomalySMP plugin;

    public ItemRecoveryListener(AnomalySMP plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRemove(EntityRemoveEvent e) {
        if (!plugin.settings().recoverLostItems()) return;
        if (!(e.getEntity() instanceof Item item)) return;
        if (!RECOVER.contains(e.getCause().name())) return;

        Optional<AnomalyStamp> stamp = plugin.items().read(item.getItemStack());
        if (stamp.isEmpty()) return;
        // If that serial is currently held by a player this was a duplicate, so don't restore it.
        if (plugin.store().isSerialActive(stamp.get().serial())) return;

        World world = item.getWorld();
        Location last = item.getLocation();
        Bukkit.getScheduler().runTask(plugin, () -> restore(world, last, stamp.get()));
    }

    private void restore(World world, Location last, AnomalyStamp stamp) {
        Location at = null;
        Optional<Forge> forge = plugin.forges().nearest(last, 1.0E7);
        if (forge.isPresent() && forge.get().world() != null && forge.get().world().equals(world)) {
            at = forge.get().hover();
        }
        if (at == null) {
            at = world.getSpawnLocation().add(0.5, 2, 0.5);
        }
        world.dropItem(at, plugin.items().create(stamp), d -> d.setVelocity(new Vector(0, 0, 0)));
        plugin.getLogger().warning("Restored a lost anomaly item (" + stamp.type().id() + ", serial "
                + stamp.serial() + ") at " + at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ());
    }
}
