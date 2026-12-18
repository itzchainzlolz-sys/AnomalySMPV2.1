package com.anomalysmp.keybind;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.ability.AbilityUser;
import com.anomalysmp.util.Msg;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Optional "keybinds": Minecraft plugins can't read real keys, so abilities can be bound to Shift + a mouse click
 * instead. Per player, opt-in (/keybind on). Default binds: Shift+Left-click = ability 1, Shift+Right-click = ability 2.
 * The F key, the shield and totem controls are never touched.
 */
public final class KeybindManager implements Listener {

    public enum Bind {
        NONE("none"), SHIFT_LEFT("shift-left"), SHIFT_RIGHT("shift-right"), SHIFT_DROP("shift-drop");

        private final String id;

        Bind(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public static Bind fromId(String s) {
            if (s == null) return null;
            for (Bind b : values()) {
                if (b.id.equalsIgnoreCase(s) || b.name().equalsIgnoreCase(s)) return b;
            }
            return null;
        }
    }

    private static final class Prefs {
        boolean enabled = false;
        Bind bind1 = Bind.SHIFT_LEFT;
        Bind bind2 = Bind.SHIFT_RIGHT;
    }

    private final AnomalySMP plugin;
    private final File file;
    private final Map<UUID, Prefs> prefs = new HashMap<>();
    private final Map<UUID, Long> lastTrigger = new HashMap<>();
    private final Map<UUID, Long> lastMessage = new HashMap<>();

    public KeybindManager(AnomalySMP plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "keybinds.yml");
    }

    // ------------------------------------------------------------ persistence / access

    public void load() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = yaml.getConfigurationSection("players");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                Prefs p = new Prefs();
                p.enabled = sec.getBoolean(key + ".enabled", false);
                Bind b1 = Bind.fromId(sec.getString(key + ".ability1"));
                Bind b2 = Bind.fromId(sec.getString(key + ".ability2"));
                if (b1 != null) p.bind1 = b1;
                if (b2 != null) p.bind2 = b2;
                prefs.put(id, p);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Skipping corrupt keybinds.yml entry: " + key);
            }
        }
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, Prefs> e : prefs.entrySet()) {
            String b = "players." + e.getKey();
            yaml.set(b + ".enabled", e.getValue().enabled);
            yaml.set(b + ".ability1", e.getValue().bind1.id());
            yaml.set(b + ".ability2", e.getValue().bind2.id());
        }
        try {
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Failed to save keybinds.yml: " + ex.getMessage());
        }
    }

    private Prefs of(UUID id) {
        return prefs.computeIfAbsent(id, k -> new Prefs());
    }

    public boolean isEnabled(UUID id) {
        return of(id).enabled;
    }

    public void setEnabled(UUID id, boolean on) {
        of(id).enabled = on;
        save();
    }

    public Bind bind(UUID id, int ability) {
        return ability == 1 ? of(id).bind1 : of(id).bind2;
    }

    /** Sets a bind. If the other ability already uses that trigger, it is cleared so a trigger never does two things. */
    public void setBind(UUID id, int ability, Bind bind) {
        Prefs p = of(id);
        if (bind != Bind.NONE) {
            if (ability == 1 && p.bind2 == bind) p.bind2 = Bind.NONE;
            if (ability == 2 && p.bind1 == bind) p.bind1 = Bind.NONE;
        }
        if (ability == 1) p.bind1 = bind;
        else p.bind2 = bind;
        save();
    }

    public void reset(UUID id) {
        Prefs p = of(id);
        p.bind1 = Bind.SHIFT_LEFT;
        p.bind2 = Bind.SHIFT_RIGHT;
        save();
    }

    // ------------------------------------------------------------ triggering

    private void trigger(Player p, Bind pressed) {
        UUID id = p.getUniqueId();
        Prefs prefs = this.prefs.get(id);
        if (prefs == null || !prefs.enabled) return;
        int ability = prefs.bind1 == pressed ? 1 : (prefs.bind2 == pressed ? 2 : 0);
        if (ability == 0) return;
        if (!plugin.ownership().has(id)) return;

        long now = System.currentTimeMillis();
        Long last = lastTrigger.get(id);
        if (last != null && now - last < 300) return;     // one trigger per click, not per swing
        lastTrigger.put(id, now);

        AbilityUser.Outcome out = plugin.abilityUser().use(p, ability);
        if (out.result() == AbilityUser.Result.COOLDOWN || out.result() == AbilityUser.Result.NOT_IMPLEMENTED) {
            Long lm = lastMessage.get(id);
            if (lm == null || now - lm > 1000) {      // no chat spam while mashing the key
                lastMessage.put(id, now);
                if (out.result() == AbilityUser.Result.COOLDOWN) {
                    Msg.sendErr(p, out.abilityName() + " is on cooldown for " + Msg.duration(out.remainingMillis()) + ".");
                } else {
                    Msg.sendErr(p, out.abilityName() + " is not implemented yet.");
                }
            }
        }
    }

    /** Items whose normal sneak-right-click use must keep working (never hijacked by a keybind). */
    private boolean protectedItem(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        if (plugin.voidfall().isVoidfall(item)) return true;
        Material m = item.getType();
        if (m.isEdible()) return true;
        List<String> list = plugin.settings().stringList("keybind.skip-items");
        return list.contains(m.name());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!p.isSneaking() || e.getHand() != EquipmentSlot.HAND) return;
        Action a = e.getAction();
        if (a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK) {
            Prefs pr = prefs.get(p.getUniqueId());
            if (pr == null || !pr.enabled || (pr.bind1 != Bind.SHIFT_RIGHT && pr.bind2 != Bind.SHIFT_RIGHT)) return;
            // never interfere with the Forge, shields, totems or items you use by right-clicking
            if (e.getClickedBlock() != null && plugin.forges().at(e.getClickedBlock()).isPresent()) return;
            if (protectedItem(p.getInventory().getItemInMainHand())) return;
            if (p.getInventory().getItemInOffHand().getType() == Material.SHIELD
                    || p.getInventory().getItemInMainHand().getType() == Material.SHIELD
                    || p.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING) return;
            e.setCancelled(true);
            trigger(p, Bind.SHIFT_RIGHT);
        } else if (a == Action.LEFT_CLICK_AIR || a == Action.LEFT_CLICK_BLOCK) {
            trigger(p, Bind.SHIFT_LEFT);
        }
    }

    /** Left-clicking an entity does not fire PlayerInteractEvent, so catch attacks separately. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onAttack(PrePlayerAttackEntityEvent e) {
        Player p = e.getPlayer();
        if (p.isSneaking()) trigger(p, Bind.SHIFT_LEFT);
    }

    /** Shift + Q (drop) bind. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        if (!p.isSneaking()) return;
        Prefs pr = prefs.get(p.getUniqueId());
        if (pr == null || !pr.enabled || (pr.bind1 != Bind.SHIFT_DROP && pr.bind2 != Bind.SHIFT_DROP)) return;
        if (!plugin.ownership().has(p.getUniqueId())) return;
        e.setCancelled(true);
        trigger(p, Bind.SHIFT_DROP);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastTrigger.remove(e.getPlayer().getUniqueId());
        lastMessage.remove(e.getPlayer().getUniqueId());
    }
}
