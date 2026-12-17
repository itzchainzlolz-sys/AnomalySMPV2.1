package com.anomalysmp.challenge;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.anomaly.Variant;
import com.anomalysmp.util.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.Statistic;
import org.bukkit.advancement.Advancement;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Exclusive-anomaly trials. Each anomaly has a configurable list of objectives (rare materials, bosses,
 * structures, survival, PvP). The FIRST player to complete every objective of an anomaly receives its exclusive
 * item; the claim is permanent until an admin resets it. Objective completion is sticky per player.
 */
public final class ChallengeManager {

    private static final class Progress {
        int count;
        boolean done;
        final Set<String> seen = new HashSet<>();
    }

    private record Claim(UUID player, String name, long time) {}

    private final AnomalySMP plugin;
    private final File file;
    private final Map<AnomalyType, Challenge> challenges = new EnumMap<>(AnomalyType.class);
    private final Map<AnomalyType, Claim> claims = new EnumMap<>(AnomalyType.class);
    /** player -> "anomaly:objectiveId" -> progress */
    private final Map<UUID, Map<String, Progress>> progress = new HashMap<>();
    private boolean dirty;

    public ChallengeManager(AnomalySMP plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "challenges.yml");
    }

    // ------------------------------------------------------------ definitions

    public void loadDefinitions() {
        challenges.clear();
        for (AnomalyType t : AnomalyType.values()) {
            List<Objective> list = new ArrayList<>();
            for (Map<?, ?> m : plugin.settings().challengeObjectives(t)) {
                String id = String.valueOf(m.get("id"));
                ObjectiveType type = ObjectiveType.fromString(String.valueOf(m.get("type")));
                if (type == null || m.get("id") == null) {
                    plugin.getLogger().warning("Bad objective in advancements." + t.id() + ": " + m);
                    continue;
                }
                String target = m.get("target") == null ? "" : String.valueOf(m.get("target"));
                int amount = 1;
                if (m.get("amount") instanceof Number n) amount = Math.max(1, n.intValue());
                String desc = m.get("description") == null ? id : String.valueOf(m.get("description"));
                list.add(new Objective(id, type, target, amount, desc));
            }
            if (list.isEmpty()) {
                plugin.getLogger().warning("Anomaly " + t.id() + " has no advancement objectives configured; "
                        + "its exclusive can't be earned.");
            }
            challenges.put(t, new Challenge(t, plugin.settings().challengeTitle(t), list));
        }
    }

    public Challenge challenge(AnomalyType t) {
        return challenges.get(t);
    }

    // ------------------------------------------------------------ persistence

    public void load() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection cs = yaml.getConfigurationSection("claims");
        if (cs != null) {
            for (String key : cs.getKeys(false)) {
                AnomalyType t = AnomalyType.fromId(key);
                if (t == null) continue;
                try {
                    claims.put(t, new Claim(UUID.fromString(cs.getString(key + ".uuid", "")),
                            cs.getString(key + ".name", "?"), cs.getLong(key + ".time")));
                } catch (IllegalArgumentException ex) {
                    plugin.getLogger().warning("Skipping corrupt claim: " + key);
                }
            }
        }
        ConfigurationSection ps = yaml.getConfigurationSection("progress");
        if (ps != null) {
            for (String uuid : ps.getKeys(false)) {
                try {
                    UUID id = UUID.fromString(uuid);
                    ConfigurationSection pc = ps.getConfigurationSection(uuid);
                    if (pc == null) continue;
                    Map<String, Progress> map = new HashMap<>();
                    for (String key : pc.getKeys(false)) {
                        Progress p = new Progress();
                        p.count = pc.getInt(key + ".count");
                        p.done = pc.getBoolean(key + ".done");
                        p.seen.addAll(pc.getStringList(key + ".seen"));
                        map.put(key.replace('|', ':'), p);
                    }
                    progress.put(id, map);
                } catch (IllegalArgumentException ex) {
                    plugin.getLogger().warning("Skipping corrupt progress entry: " + uuid);
                }
            }
        }
    }

    public void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<AnomalyType, Claim> e : claims.entrySet()) {
            String b = "claims." + e.getKey().id();
            yaml.set(b + ".uuid", e.getValue().player().toString());
            yaml.set(b + ".name", e.getValue().name());
            yaml.set(b + ".time", e.getValue().time());
        }
        for (Map.Entry<UUID, Map<String, Progress>> e : progress.entrySet()) {
            for (Map.Entry<String, Progress> pe : e.getValue().entrySet()) {
                String b = "progress." + e.getKey() + "." + pe.getKey().replace(':', '|');
                yaml.set(b + ".count", pe.getValue().count);
                yaml.set(b + ".done", pe.getValue().done);
                yaml.set(b + ".seen", new ArrayList<>(pe.getValue().seen));
            }
        }
        try {
            yaml.save(file);
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Failed to save challenges.yml: " + ex.getMessage());
        }
    }

    public boolean isDirty() {
        return dirty;
    }

    // ------------------------------------------------------------ progress helpers

    private Progress progress(UUID player, AnomalyType t, Objective o) {
        return progress.computeIfAbsent(player, k -> new HashMap<>())
                .computeIfAbsent(t.id() + ":" + o.id(), k -> new Progress());
    }

    private boolean eligible(Player p) {
        return p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE;
    }

    public boolean isClaimed(AnomalyType t) {
        return claims.containsKey(t);
    }

    private interface Matcher {
        /** @return true if this objective is advanced by the event. */
        boolean matches(Objective o);
    }

    /** Advances every unclaimed anomaly's objectives of the given type that match. */
    private void advance(Player p, ObjectiveType type, Matcher matcher, String unique) {
        if (!eligible(p)) return;
        for (Challenge c : challenges.values()) {
            if (claims.containsKey(c.anomaly())) continue;
            boolean changed = false;
            for (Objective o : c.objectives()) {
                if (o.type() != type || !matcher.matches(o)) continue;
                Progress pr = progress(p.getUniqueId(), c.anomaly(), o);
                if (pr.done) continue;
                if (unique != null) {
                    if (!pr.seen.add(unique)) continue;
                }
                pr.count++;
                dirty = true;
                if (pr.count >= o.amount()) {
                    complete(p, c, o, pr);
                } else {
                    p.sendActionBar(Component.text(c.anomaly().displayName() + " trial - " + o.description()
                            + ": " + pr.count + "/" + o.amount(), c.anomaly().color()));
                }
                changed = true;
            }
            if (changed) checkClaim(p, c);
        }
    }

    private void complete(Player p, Challenge c, Objective o, Progress pr) {
        pr.done = true;
        pr.count = Math.max(pr.count, o.amount());
        dirty = true;
        p.sendMessage(Msg.ok(c.anomaly().displayName() + " trial objective complete: " + o.description()));
        p.playSound(p.getLocation(), "entity.player.levelup", org.bukkit.SoundCategory.PLAYERS, 0.8f, 1.2f);
    }

    private void checkClaim(Player p, Challenge c) {
        if (claims.containsKey(c.anomaly()) || c.objectives().isEmpty()) return;
        for (Objective o : c.objectives()) {
            if (!progress(p.getUniqueId(), c.anomaly(), o).done) return;
        }
        claim(p, c.anomaly());
    }

    /** Atomic on the main thread: the first caller wins, everyone else silently gets nothing. */
    private void claim(Player p, AnomalyType t) {
        if (claims.containsKey(t)) return;
        claims.put(t, new Claim(p.getUniqueId(), p.getName(), System.currentTimeMillis()));
        dirty = true;
        save();

        ItemStack item = plugin.items().create(plugin.items().newStamp(t, Variant.EXCLUSIVE));
        for (ItemStack left : p.getInventory().addItem(item).values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), left);
        }
        plugin.announcer().exclusiveClaimed(p.getName(), t);
    }

    // ------------------------------------------------------------ event entry points

    public void onKill(Player killer, String entityTypeName) {
        advance(killer, ObjectiveType.KILL_ENTITY, o -> o.target().equalsIgnoreCase(entityTypeName), null);
    }

    public void onLoot(Player p, String lootTablePath) {
        advance(p, ObjectiveType.LOOT, o -> !o.target().isEmpty() && lootTablePath.contains(o.target()), null);
    }

    public void onMine(Player p, String materialName) {
        advance(p, ObjectiveType.MINE, o -> o.target().equalsIgnoreCase(materialName), null);
    }

    public void onPlayerKill(Player killer, Player victim, boolean victimHeldAnomaly) {
        if (killer.equals(victim)) return;
        advance(killer, ObjectiveType.KILL_PLAYERS, o -> true, victim.getUniqueId().toString());
        if (victimHeldAnomaly) {
            advance(killer, ObjectiveType.KILL_HOLDERS, o -> true, victim.getUniqueId() + ":" + System.nanoTime());
        }
    }

    /** Polls objectives that are state-based rather than event-based. */
    public void poll(Player p) {
        if (!eligible(p)) return;
        for (Challenge c : challenges.values()) {
            if (claims.containsKey(c.anomaly())) continue;
            boolean changed = false;
            for (Objective o : c.objectives()) {
                if (o.type() != ObjectiveType.ADVANCEMENT && o.type() != ObjectiveType.SURVIVE) continue;
                Progress pr = progress(p.getUniqueId(), c.anomaly(), o);
                if (pr.done) continue;
                boolean met = o.type() == ObjectiveType.ADVANCEMENT ? advancementDone(p, o.target())
                        : p.getStatistic(Statistic.TIME_SINCE_DEATH) >= o.amount() * 20L;
                if (met) {
                    complete(p, c, o, pr);
                    changed = true;
                }
            }
            if (changed) checkClaim(p, c);
        }
    }

    private boolean advancementDone(Player p, String key) {
        NamespacedKey nk = NamespacedKey.fromString(key);
        if (nk == null) return false;
        Advancement adv = Bukkit.getAdvancement(nk);
        return adv != null && p.getAdvancementProgress(adv).isDone();
    }

    // ------------------------------------------------------------ admin

    public void reset(AnomalyType t) {
        claims.remove(t);
        String prefix = t.id() + ":";
        for (Map<String, Progress> m : progress.values()) {
            m.keySet().removeIf(k -> k.startsWith(prefix));
        }
        dirty = true;
        save();
    }

    public void status(CommandSender to) {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        Msg.sendInfo(to, "Exclusive anomaly claims:");
        for (AnomalyType t : AnomalyType.values()) {
            Claim c = claims.get(t);
            Component line = Component.text("  " + t.displayName() + ": ", t.color());
            line = c == null
                    ? line.append(Component.text("unclaimed", NamedTextColor.GREEN))
                    : line.append(Component.text("claimed by " + c.name() + " (" + fmt.format(new Date(c.time())) + ")", NamedTextColor.RED));
            to.sendMessage(line);
        }
    }

    /** Player-facing view of every trial and the player's own progress. */
    public void describe(Player p) {
        for (AnomalyType t : AnomalyType.values()) {
            Challenge c = challenges.get(t);
            if (c == null) continue;
            Component head = Component.text(t.displayName() + " - " + c.title(), t.color());
            if (claims.containsKey(t)) {
                p.sendMessage(head.append(Component.text("  [claimed]", NamedTextColor.RED)));
                continue;
            }
            p.sendMessage(head);
            for (Objective o : c.objectives()) {
                Progress pr = progress.getOrDefault(p.getUniqueId(), Map.of()).get(t.id() + ":" + o.id());
                boolean done = pr != null && pr.done;
                int count = pr == null ? 0 : pr.count;
                String suffix = o.type() == ObjectiveType.ADVANCEMENT || o.type() == ObjectiveType.SURVIVE
                        ? "" : " (" + Math.min(count, o.amount()) + "/" + o.amount() + ")";
                p.sendMessage(Component.text("  " + (done ? "✔ " : "✘ ") + o.description() + suffix,
                        done ? NamedTextColor.GREEN : NamedTextColor.GRAY));
            }
        }
    }

    public Optional<String> claimant(AnomalyType t) {
        Claim c = claims.get(t);
        return c == null ? Optional.empty() : Optional.of(c.name());
    }
}
