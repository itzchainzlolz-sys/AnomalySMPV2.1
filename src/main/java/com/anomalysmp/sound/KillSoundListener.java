package com.anomalysmp.sound;

import com.anomalysmp.AnomalySMP;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

/**
 * Custom kill sound: plays when a player kills another player. With the resource pack installed it plays the
 * pack's own sound (anomalysmp:kill); without it a vanilla fallback plays instead. Both are configurable under
 * kill-sound: in config.yml, so you can point it at any sound (including your own .ogg added to the pack).
 */
public final class KillSoundListener implements Listener {

    private final AnomalySMP plugin;

    public KillSoundListener(AnomalySMP plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent e) {
        if (!plugin.settings().flag("kill-sound.enabled", true)) return;
        Player victim = e.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.equals(victim)) return;

        String key = plugin.settings().useCustomModels()
                ? plugin.settings().str("kill-sound.sound", "anomalysmp:kill")
                : plugin.settings().str("kill-sound.fallback", "entity.player.levelup");
        float volume = (float) plugin.settings().num("kill-sound.volume", 1.0);
        float pitch = (float) plugin.settings().num("kill-sound.pitch", 1.0);

        killer.playSound(killer.getLocation(), key, SoundCategory.MASTER, volume, pitch);
        if (plugin.settings().flag("kill-sound.play-to-victim", false)) {
            victim.playSound(victim.getLocation(), key, SoundCategory.MASTER, volume, pitch);
        }
    }
}
