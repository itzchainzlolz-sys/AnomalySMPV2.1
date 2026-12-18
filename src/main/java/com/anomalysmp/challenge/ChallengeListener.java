package com.anomalysmp.challenge;

import com.anomalysmp.AnomalySMP;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.LootGenerateEvent;

public final class ChallengeListener implements Listener {

    private final AnomalySMP plugin;
    private final ChallengeManager mgr;

    public ChallengeListener(AnomalySMP plugin, ChallengeManager mgr) {
        this.plugin = plugin;
        this.mgr = mgr;
        // State-based objectives (survive time, vanilla advancements) are polled every 5 seconds.
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) mgr.poll(p);
        }, 100L, 100L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMobDeath(EntityDeathEvent e) {
        LivingEntity dead = e.getEntity();
        if (dead instanceof Player) return;
        Player killer = dead.getKiller();
        if (killer != null) mgr.onKill(killer, dead.getType().name());
    }

    /** LOW so this runs before DeathListener releases the victim's anomaly (we need to know if they held one). */
    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        Player killer = victim.getKiller();
        if (killer != null && !killer.equals(victim)) {
            mgr.onPlayerKill(killer, victim, plugin.ownership().has(victim.getUniqueId()));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onLoot(LootGenerateEvent e) {
        if (e.getEntity() instanceof Player p) {
            mgr.onLoot(p, e.getLootTable().getKey().getKey());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        mgr.onMine(e.getPlayer(), e.getBlock().getType().name());
    }

    @EventHandler
    public void onAdvancement(PlayerAdvancementDoneEvent e) {
        mgr.poll(e.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> mgr.poll(e.getPlayer()), 40L);
    }
}
