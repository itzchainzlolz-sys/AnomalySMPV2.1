package com.anomalysmp.trust;

import com.anomalysmp.AnomalySMP;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Trust lists. If you trust someone, none of YOUR abilities hurt them, and they receive the benefits of your
 * ally-effects (Chrono speed, Seraph healing, ...). Trust is one-way: they must trust you back for the same.
 */
public final class TrustManager {

    private final AnomalySMP plugin;
    private final File file;
    private final Map<UUID, Set<UUID>> trusted = new HashMap<>();

    public TrustManager(AnomalySMP plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "trust.yml");
    }

    public void load() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = yaml.getConfigurationSection("trust");
        if (sec == null) return;
        for (String owner : sec.getKeys(false)) {
            try {
                UUID id = UUID.fromString(owner);
                Set<UUID> set = new LinkedHashSet<>();
                for (String other : sec.getStringList(owner)) set.add(UUID.fromString(other));
                if (!set.isEmpty()) trusted.put(id, set);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Skipping corrupt trust.yml entry: " + owner);
            }
        }
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, Set<UUID>> e : trusted.entrySet()) {
            java.util.List<String> list = new ArrayList<>();
            for (UUID u : e.getValue()) list.add(u.toString());
            yaml.set("trust." + e.getKey(), list);
        }
        try {
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Failed to save trust.yml: " + ex.getMessage());
        }
    }

    public int maxTrusted() {
        return Math.max(1, (int) plugin.settings().num("trust.max", 15));
    }

    /** Does {@code owner} trust {@code other}? */
    public boolean trusts(UUID owner, UUID other) {
        Set<UUID> set = trusted.get(owner);
        return set != null && set.contains(other);
    }

    public boolean mutual(UUID a, UUID b) {
        return trusts(a, b) && trusts(b, a);
    }

    public Set<UUID> list(UUID owner) {
        Set<UUID> set = trusted.get(owner);
        return set == null ? Set.of() : Collections.unmodifiableSet(new HashSet<>(set));
    }

    /** @return false if already trusted */
    public boolean add(UUID owner, UUID other) {
        boolean added = trusted.computeIfAbsent(owner, k -> new LinkedHashSet<>()).add(other);
        if (added) save();
        return added;
    }

    /** @return false if they were not trusted */
    public boolean remove(UUID owner, UUID other) {
        Set<UUID> set = trusted.get(owner);
        if (set == null || !set.remove(other)) return false;
        if (set.isEmpty()) trusted.remove(owner);
        save();
        return true;
    }
}
