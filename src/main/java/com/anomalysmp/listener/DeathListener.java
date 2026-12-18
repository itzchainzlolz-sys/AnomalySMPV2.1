package com.anomalysmp.listener;

import com.anomalysmp.Settings;
import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.item.AnomalyItems;
import com.anomalysmp.ownership.OwnershipManager;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.util.Optional;

/** If a player is killed by another player, their active anomaly drops as a stealable item. */
public final class DeathListener implements Listener {

    private final Settings settings;
    private final AnomalyItems items;
    private final OwnershipManager ownership;

    public DeathListener(Settings settings, AnomalyItems items, OwnershipManager ownership) {
        this.settings = settings;
        this.items = items;
        this.ownership = ownership;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        if (!ownership.has(victim.getUniqueId())) return;
        if (!killedByPlayer(event, victim)) return;

        // release() keeps the serial's cooldowns, so dying never resets them.
        Optional<AnomalyStamp> released = ownership.release(victim.getUniqueId());
        released.ifPresent(stamp ->
                victim.getWorld().dropItemNaturally(victim.getLocation(), items.create(stamp)));
        // No broadcast by design.
    }

    private boolean killedByPlayer(PlayerDeathEvent event, Player victim) {
        if (victim.getLastDamageCause() instanceof EntityDamageByEntityEvent hit) {
            Entity damager = hit.getDamager();
            if (damager instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) {
                damager = shooter;
            }
            if (damager instanceof Player killer && !killer.equals(victim)) return true;
        }
        if (settings.dropOnRecentPvp()) {
            Player recent = victim.getKiller();
            return recent != null && !recent.equals(victim);
        }
        return false;
    }
}
