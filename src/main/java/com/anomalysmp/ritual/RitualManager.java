package com.anomalysmp.ritual;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.anomaly.Variant;
import com.anomalysmp.forge.Forge;
import com.anomalysmp.util.Msg;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The 5-minute ritual. The countdown is bound to its Forge, ignores whether the crafter is online, survives
 * restarts (remaining time is persisted and only counts down while the server runs) and can't be exploited by
 * breaking the Forge (it can't be broken, and an admin can't remove a Forge mid-ritual).
 */
public final class RitualManager implements Listener {

    private final AnomalySMP plugin;
    private final Announcer announcer;
    private final File file;
    private final Map<Integer, Ritual> active = new LinkedHashMap<>();
    private int tick = 0;
    private boolean dirty;

    public RitualManager(AnomalySMP plugin, Announcer announcer) {
        this.plugin = plugin;
        this.announcer = announcer;
        this.file = new File(plugin.getDataFolder(), "rituals.yml");
    }

    public void startTasks() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 2L);
    }

    // ------------------------------------------------------------ queries

    public boolean isActive(int forgeId) {
        return active.containsKey(forgeId);
    }

    public long remainingMillis(int forgeId) {
        Ritual r = active.get(forgeId);
        return r == null ? 0L : r.remainingMillis();
    }

    public List<Ritual> all() {
        return List.copyOf(active.values());
    }

    public Optional<Ritual> at(int forgeId) {
        return Optional.ofNullable(active.get(forgeId));
    }

    // ------------------------------------------------------------ persistence

    public void load() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = yaml.getConfigurationSection("rituals");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            try {
                int forgeId = Integer.parseInt(key);
                if (plugin.forges().byId(forgeId).isEmpty()) {
                    plugin.getLogger().warning("Dropping ritual for missing forge #" + forgeId);
                    continue;
                }
                AnomalyType type = AnomalyType.fromId(sec.getString(key + ".anomaly"));
                String serial = sec.getString(key + ".serial");
                if (type == null || serial == null) continue;
                UUID.fromString(serial);
                List<ItemStack> ingredients = new ArrayList<>();
                for (String b64 : sec.getStringList(key + ".ingredients")) {
                    ingredients.add(b64.isEmpty() ? null : ItemStack.deserializeBytes(Base64.getDecoder().decode(b64)));
                }
                Ritual r = new Ritual(forgeId, UUID.fromString(sec.getString(key + ".crafter", "")),
                        sec.getString(key + ".name", "Unknown"), type, serial,
                        sec.getLong(key + ".total-ms", plugin.settings().ritualSeconds() * 1000L),
                        sec.getLong(key + ".remaining-ms", 1000L), ingredients);
                active.put(forgeId, r);
                createBar(r);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Skipping corrupt ritual entry " + key + ": " + ex.getMessage());
            }
        }
        if (!active.isEmpty()) plugin.getLogger().info("Resumed " + active.size() + " ritual(s).");
    }

    public void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Ritual r : active.values()) {
            String b = "rituals." + r.forgeId;
            yaml.set(b + ".crafter", r.crafter.toString());
            yaml.set(b + ".name", r.crafterName);
            yaml.set(b + ".anomaly", r.type.id());
            yaml.set(b + ".serial", r.serial);
            yaml.set(b + ".total-ms", r.totalMillis);
            yaml.set(b + ".remaining-ms", r.remainingMillis());
            List<String> enc = new ArrayList<>();
            for (ItemStack s : r.ingredients) {
                enc.add(s == null ? "" : Base64.getEncoder().encodeToString(s.serializeAsBytes()));
            }
            yaml.set(b + ".ingredients", enc);
        }
        try {
            yaml.save(file);
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Failed to save rituals.yml: " + ex.getMessage());
        }
    }

    public boolean isDirty() {
        return dirty;
    }

    public void shutdown() {
        save();
        for (Ritual r : active.values()) {
            hideBar(r);
            removeText(r);
        }
    }

    // ------------------------------------------------------------ start / cancel

    /** @return false if the forge is busy or missing. Ingredients may be empty (admin start). */
    public boolean start(Forge forge, AnomalyType type, UUID crafter, String crafterName, List<ItemStack> ingredients) {
        if (active.containsKey(forge.id()) || forge.world() == null) return false;
        long total = plugin.settings().ritualSeconds() * 1000L;
        Ritual r = new Ritual(forge.id(), crafter, crafterName, type, AnomalyItemsSerial.next(), total, total,
                new ArrayList<>(ingredients));
        active.put(forge.id(), r);
        createBar(r);
        save();   // persisted immediately: a crash right after the ingredients are consumed can't lose them
        announcer.ritualStarted(crafterName, type, forge, total);

        Location top = forge.base().add(0, 1, 0);
        forge.world().strikeLightningEffect(top);
        plugin.fx().sound(top, "block.beacon.activate", 2.0f, 0.5f);
        return true;
    }

    /** Cancels and returns the exact ingredients at the forge. */
    public boolean cancel(int forgeId) {
        Ritual r = active.remove(forgeId);
        if (r == null) return false;
        hideBar(r);
        removeText(r);
        plugin.forges().byId(forgeId).ifPresent(f -> {
            Location l = f.hover();
            if (l != null) {
                for (ItemStack s : r.ingredients) {
                    if (s != null) l.getWorld().dropItemNaturally(l, s);
                }
                plugin.fx().particle(l, Particle.SMOKE, 40, 0.5, 0.5, 0.5, 0.05);
                plugin.fx().sound(l, "block.beacon.deactivate", 2.0f, 0.6f);
            }
        });
        save();
        return true;
    }

    // ------------------------------------------------------------ boss bar

    private void createBar(Ritual r) {
        r.bar = BossBar.bossBar(barTitle(r), 1.0f, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
        for (Player p : Bukkit.getOnlinePlayers()) p.showBossBar(r.bar);
    }

    private void hideBar(Ritual r) {
        if (r.bar == null) return;
        for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(r.bar);
    }

    private Component barTitle(Ritual r) {
        Forge f = plugin.forges().byId(r.forgeId).orElse(null);
        String where = f == null ? "?" : f.x() + " " + f.y() + " " + f.z();
        return Component.text("Ritual: ", NamedTextColor.GRAY)
                .append(Component.text(r.type.displayName(), r.type.color(), TextDecoration.BOLD))
                .append(Component.text("  " + r.crafterName + "  @ " + where + "  ", NamedTextColor.GRAY))
                .append(Component.text(Msg.duration(r.remainingMillis()), NamedTextColor.GREEN, TextDecoration.BOLD));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        for (Ritual r : active.values()) {
            if (r.bar != null) e.getPlayer().showBossBar(r.bar);
        }
    }

    // ------------------------------------------------------------ ticking

    private void tick() {
        tick += 2;
        if (active.isEmpty()) return;
        for (Ritual r : List.copyOf(active.values())) {
            Forge f = plugin.forges().byId(r.forgeId).orElse(null);
            if (f == null || f.world() == null) continue;
            long remaining = r.remainingMillis();

            if (tick % 20 == 0 && r.bar != null) {
                r.bar.name(barTitle(r));
                r.bar.progress((float) Math.max(0.0, Math.min(1.0, (double) remaining / r.totalMillis)));
                updateText(r, f);
            }
            if (tick % 200 == 0) dirty = true;

            if (remaining <= 0) {
                complete(r, f);
                continue;
            }
            if (nearPlayers(f)) effects(r, f, remaining);
        }
    }

    private boolean nearPlayers(Forge f) {
        Location base = f.base();
        for (Player p : f.world().getPlayers()) {
            if (p.getLocation().distanceSquared(base) <= 64 * 64) return true;
        }
        return false;
    }

    private static Color colorOf(AnomalyType t) {
        TextColor c = t.color();
        return Color.fromRGB(c.red(), c.green(), c.blue());
    }

    private void effects(Ritual r, Forge f, long remaining) {
        double progress = 1.0 - (double) remaining / r.totalMillis;
        Location base = f.base();
        Color color = colorOf(r.type);
        double t = tick * 0.12;

        // two counter-rotating rings that tighten as the ritual nears its end
        double outer = 2.6 - 1.0 * progress;
        double inner = 1.5 - 0.5 * progress;
        plugin.fx().ring(base, outer, 14, 0.15 + 0.2 * Math.sin(t), t, p -> plugin.fx().dustPoint(p, color, 1.4f));
        plugin.fx().ring(base, inner, 10, 1.0, -t * 1.3, p -> plugin.fx().dustPoint(p, color, 1.0f));
        // rising helix
        for (int strand = 0; strand < 2; strand++) {
            double a = t * 2 + strand * Math.PI;
            double h = (tick * 0.05 + strand) % 3.0;
            plugin.fx().dustPoint(base.clone().add(Math.cos(a) * 0.9, 0.3 + h, Math.sin(a) * 0.9), color, 1.2f);
        }
        // core sparks, denser as it nears completion
        Location core = base.clone().add(0, 1.6, 0);
        plugin.fx().particle(core, Particle.END_ROD, 1 + (int) (progress * 4), 0.25, 0.25, 0.25, 0.02);
        if (tick % 6 == 0) plugin.fx().particle(core, Particle.ENCHANT, 12, 1.6, 0.8, 1.6, 0.5);

        // sound design
        if (tick % 80 == 0) plugin.fx().sound(base, "block.beacon.ambient", 1.5f, 0.5f + (float) progress);
        if (tick % 200 == 0) plugin.fx().sound(base, "block.respawn_anchor.charge", 1.2f, 0.6f);
        if (remaining < 10_000 && tick % 20 == 0) {
            plugin.fx().sound(base, "block.note_block.pling", 1.5f, 0.8f + (float) (1.0 - remaining / 10_000.0));
        }
        if (remaining < 3_000 && tick % 20 == 0) {
            plugin.fx().sound(base, "entity.wither.ambient", 1.2f, 0.6f);
            base.getWorld().strikeLightningEffect(base.clone().add(Math.random() * 6 - 3, 0, Math.random() * 6 - 3));
        }
    }

    private void updateText(Ritual r, Forge f) {
        TextDisplay td = r.textDisplay == null ? null : (Bukkit.getEntity(r.textDisplay) instanceof TextDisplay d ? d : null);
        Component text = Component.text(r.type.displayName() + " Anomaly", r.type.color(), TextDecoration.BOLD)
                .append(Component.newline())
                .append(Component.text(Msg.duration(r.remainingMillis()), NamedTextColor.GREEN, TextDecoration.BOLD))
                .append(Component.newline())
                .append(Component.text("forged by " + r.crafterName, NamedTextColor.GRAY));
        if (td == null || !td.isValid()) {
            Location at = f.base().add(0, 2.7, 0);
            if (!f.world().isChunkLoaded(f.x() >> 4, f.z() >> 4)) return;
            TextDisplay created = f.world().spawn(at, TextDisplay.class, d -> {
                d.setPersistent(false);
                d.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                d.setSeeThrough(true);
                d.setViewRange(2.0f);
                d.text(Component.empty());
            });
            r.textDisplay = created.getUniqueId();
            td = created;
        }
        td.text(text);
    }

    private void removeText(Ritual r) {
        if (r.textDisplay == null) return;
        Entity e = Bukkit.getEntity(r.textDisplay);
        if (e != null) e.remove();
        r.textDisplay = null;
    }

    // ------------------------------------------------------------ completion

    private void complete(Ritual r, Forge f) {
        if (r.completing) return;
        r.completing = true;
        World w = f.world();
        Location hover = f.hover();
        w.getChunkAtAsync(f.x() >> 4, f.z() >> 4).thenAccept(chunk ->
                Bukkit.getScheduler().runTask(plugin, () -> finish(r, f, w, hover)));
    }

    private void finish(Ritual r, Forge f, World w, Location hover) {
        try {
            if (!active.containsKey(r.forgeId)) return;   // cancelled meanwhile
            ItemStack stack = plugin.items().create(new AnomalyStamp(r.type, Variant.REGULAR, r.serial));
            w.dropItem(hover, stack, item -> {
                item.setVelocity(new Vector(0, 0, 0));
                item.setGravity(false);
                item.setUnlimitedLifetime(true);
                item.setInvulnerable(true);
                item.setGlowing(true);
                item.setPickupDelay(20);
            });
            active.remove(r.forgeId);
            hideBar(r);
            removeText(r);
            save();

            Location top = f.base().add(0, 1.2, 0);
            w.strikeLightningEffect(top);
            plugin.fx().sound(top, "entity.generic.explode", 2.0f, 0.8f);
            plugin.fx().sound(top, "block.end_portal.spawn", 1.5f, 1.0f);
            plugin.fx().particle(top.clone().add(0, 0.5, 0), Particle.EXPLOSION_EMITTER, 1, 0, 0, 0, 0);
            plugin.fx().particle(top.clone().add(0, 0.5, 0), Particle.END_ROD, 80, 0.8, 0.8, 0.8, 0.5);
            plugin.fx().particle(top.clone().add(0, 0.5, 0), Particle.FIREWORK, 40, 0.8, 0.8, 0.8, 0.3);
            announcer.ritualCompleted(r.type, f);
        } catch (RuntimeException ex) {
            plugin.getLogger().severe("Ritual completion failed, retrying in 5s: " + ex);
            r.completing = false;
            r.deadlineNano = System.nanoTime() + 5_000_000_000L;
        }
    }
}
