package com.anomalysmp.mace;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Mace cooldown: after a mace hits a PLAYER, that mace goes on cooldown. The cooldown overlay shows on the mace
 * in the hotbar, mace hits are blocked while it runs, and when it ends the owner (and only the owner) gets a
 * chat message. Toggle with /macecooldown on|off (admin). The switch is saved in mace.yml.
 */
public final class MaceCooldownManager implements Listener {

    private final AnomalySMP plugin;
    private final File file;
    private final Set<UUID> notifying = new HashSet<>();
    private boolean enabled;

    public MaceCooldownManager(AnomalySMP plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "mace.yml");
        if (file.exists()) {
            enabled = YamlConfiguration.loadConfiguration(file).getBoolean("enabled", true);
        } else {
            enabled = plugin.settings().flag("mace-cooldown.enabled", true);
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean on) {
        this.enabled = on;
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("enabled", on);
        try {
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save mace.yml: " + ex.getMessage());
        }
    }

    public int cooldownTicks() {
        return Math.max(1, (int) Math.round(plugin.settings().num("mace-cooldown.seconds", 5) * 20));
    }

    private boolean isMaceHitOnPlayer(EntityDamageByEntityEvent e) {
        return e.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK
                && e.getDamager() instanceof Player attacker
                && e.getEntity() instanceof Player
                && attacker.getInventory().getItemInMainHand().getType() == Material.MACE;
    }

    /** A mace on cooldown can't hit players (the item cooldown alone would not stop a melee swing). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwing(EntityDamageByEntityEvent e) {
        if (!enabled || !isMaceHitOnPlayer(e)) return;
        Player p = (Player) e.getDamager();
        if (p.getCooldown(Material.MACE) > 0) {
            e.setCancelled(true);
        }
    }

    /** The hit landed: start the cooldown. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!enabled || !isMaceHitOnPlayer(e)) return;
        Player p = (Player) e.getDamager();
        if (p.getCooldown(Material.MACE) > 0) return;
        int ticks = cooldownTicks();
        p.setCooldown(Material.MACE, ticks);
        if (notifying.add(p.getUniqueId())) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> notifyWhenDone(p), ticks + 1L);
        }
    }

    private void notifyWhenDone(Player p) {
        if (!p.isOnline()) {
            notifying.remove(p.getUniqueId());
            return;
        }
        int left = p.getCooldown(Material.MACE);
        if (left > 0) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> notifyWhenDone(p), left + 1L);
            return;
        }
        notifying.remove(p.getUniqueId());
        if (enabled) {
            Msg.sendOk(p, "Your mace cooldown is finished.");
        }
    }
}
