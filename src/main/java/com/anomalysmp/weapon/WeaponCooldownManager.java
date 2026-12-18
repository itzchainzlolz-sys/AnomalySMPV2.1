package com.anomalysmp.weapon;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Mace and spear (lunge) cooldowns. After one of these weapons hits a PLAYER, that weapon goes on cooldown:
 * the cooldown overlay shows on it in the hotbar, further hits and spear charges/lunges are blocked meanwhile,
 * and when it ends only the owner gets a chat message. Each weapon has its own on/off switch
 * (/macecooldown, /spearcooldown), saved in weapon-cooldowns.yml. The custom Voidfall mace is exempt.
 */
public final class WeaponCooldownManager implements Listener {

    public enum Weapon {
        MACE("mace"), SPEAR("spear");

        private final String id;

        Weapon(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    private final AnomalySMP plugin;
    private final File file;
    private final Map<Weapon, Boolean> enabled = new EnumMap<>(Weapon.class);
    private final Set<String> notifying = new HashSet<>();

    public WeaponCooldownManager(AnomalySMP plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "weapon-cooldowns.yml");
        File legacy = new File(plugin.getDataFolder(), "mace.yml");
        YamlConfiguration yaml = file.exists() ? YamlConfiguration.loadConfiguration(file) : new YamlConfiguration();
        for (Weapon w : Weapon.values()) {
            boolean def = plugin.settings().flag(w.id() + "-cooldown.enabled", true);
            if (w == Weapon.MACE && !file.exists() && legacy.exists()) {
                def = YamlConfiguration.loadConfiguration(legacy).getBoolean("enabled", def);
            }
            enabled.put(w, yaml.getBoolean(w.id(), def));
        }
    }

    public boolean isEnabled(Weapon w) {
        return enabled.get(w);
    }

    public void setEnabled(Weapon w, boolean on) {
        enabled.put(w, on);
        YamlConfiguration yaml = new YamlConfiguration();
        for (Weapon x : Weapon.values()) yaml.set(x.id(), enabled.get(x));
        try {
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save weapon-cooldowns.yml: " + ex.getMessage());
        }
    }

    // ------------------------------------------------------------ weapon detection

    /** The cooldown-managed weapon this stack is, or null (incl. the custom Voidfall mace, which has no cooldown). */
    private Weapon weaponOf(ItemStack item) {
        if (item == null || item.getType().isAir()) return null;
        if (item.getType() == Material.MACE) {
            return plugin.voidfall().isVoidfall(item) ? null : Weapon.MACE;
        }
        // 1.21.11 spears (wooden/stone/copper/iron/golden/diamond/netherite _SPEAR): matched by name so it never
        // breaks on versions that lack them.
        if (item.getType().name().endsWith("_SPEAR")) return Weapon.SPEAR;
        return null;
    }

    private boolean hasLunge(ItemStack item) {
        for (Enchantment e : item.getEnchantments().keySet()) {
            NamespacedKey key = e.getKey();
            if (key.getKey().equals("lunge")) return true;
        }
        return false;
    }

    public int cooldownTicks(Weapon w, ItemStack item) {
        double seconds = plugin.settings().num(w.id() + "-cooldown.seconds", 5);
        if (w == Weapon.SPEAR && hasLunge(item)) {
            seconds = plugin.settings().num("spear-cooldown.lunge-seconds", seconds);
        }
        return Math.max(1, (int) Math.round(seconds * 20));
    }

    /** Ticks shown by /macecooldown status. */
    public int baseTicks(Weapon w) {
        return Math.max(1, (int) Math.round(plugin.settings().num(w.id() + "-cooldown.seconds", 5) * 20));
    }

    private boolean isHitOnPlayer(EntityDamageByEntityEvent e) {
        return e.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK
                && e.getDamager() instanceof Player
                && e.getEntity() instanceof Player;
    }

    // ------------------------------------------------------------ events

    /** A weapon on cooldown can't hit players (the item cooldown alone would not stop a plain melee swing). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwing(EntityDamageByEntityEvent e) {
        if (!isHitOnPlayer(e)) return;
        Player p = (Player) e.getDamager();
        ItemStack held = p.getInventory().getItemInMainHand();
        Weapon w = weaponOf(held);
        if (w == null || !isEnabled(w)) return;
        if (p.getCooldown(held.getType()) > 0) {
            e.setCancelled(true);
        }
    }

    /** The hit landed: start the cooldown. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!isHitOnPlayer(e)) return;
        Player p = (Player) e.getDamager();
        ItemStack held = p.getInventory().getItemInMainHand();
        Weapon w = weaponOf(held);
        if (w == null || !isEnabled(w)) return;
        Material mat = held.getType();
        if (p.getCooldown(mat) > 0) return;
        int ticks = cooldownTicks(w, held);
        p.setCooldown(mat, ticks);
        String key = p.getUniqueId() + ":" + mat.name();
        if (notifying.add(key)) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> notifyWhenDone(p, w, mat, key), ticks + 1L);
        }
    }

    private void notifyWhenDone(Player p, Weapon w, Material mat, String key) {
        if (!p.isOnline()) {
            notifying.remove(key);
            return;
        }
        int left = p.getCooldown(mat);
        if (left > 0) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> notifyWhenDone(p, w, mat, key), left + 1L);
            return;
        }
        notifying.remove(key);
        if (isEnabled(w)) {
            Msg.sendOk(p, "Your " + w.id() + " cooldown is finished.");
        }
    }
}
