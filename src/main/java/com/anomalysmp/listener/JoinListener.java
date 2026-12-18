package com.anomalysmp.listener;

import com.anomalysmp.AnomalySMP;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/** Restores the HUD for a returning anomaly holder. */
public final class JoinListener implements Listener {

    private final AnomalySMP plugin;

    public JoinListener(AnomalySMP plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (e.getPlayer().isOnline()) plugin.hud().refresh(e.getPlayer());
        }, 20L);
    }
}
