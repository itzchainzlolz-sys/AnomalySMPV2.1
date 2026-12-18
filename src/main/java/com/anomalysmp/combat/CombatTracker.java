package com.anomalysmp.combat;

import com.anomalysmp.Settings;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Tags both players for a few seconds after player-vs-player damage. */
public final class CombatTracker implements Listener {

    private final Settings settings;
    private final Map<UUID, Long> tagged = new HashMap<>();

    public CombatTracker(Settings settings) {
        this.settings = settings;
    }

    public void tag(Player player) {
        tagged.put(player.getUniqueId(), System.currentTimeMillis() + settings.combatTagSeconds() * 1000L);
    }

    public void clear(Player player) {
        tagged.remove(player.getUniqueId());
    }

    public long remainingMillis(Player player) {
        Long end = tagged.get(player.getUniqueId());
        if (end == null) return 0L;
        long left = end - System.currentTimeMillis();
        if (left <= 0) {
            tagged.remove(player.getUniqueId());
            return 0L;
        }
        return left;
    }

    public boolean isTagged(Player player) {
        return remainingMillis(player) > 0L;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Player attacker = resolveAttacker(event.getDamager());
        if (attacker == null || attacker.equals(victim)) return;
        tag(victim);
        tag(attacker);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        clear(event.getEntity());
    }

    private static Player resolveAttacker(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player shooter) return shooter;
        return null;
    }
}
