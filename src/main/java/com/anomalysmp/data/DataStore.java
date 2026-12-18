package com.anomalysmp.data;

import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.anomaly.Variant;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * All persistent state for stage 1: who owns which anomaly, cooldowns (keyed by anomaly serial),
 * and the item-signing secret. Main-thread only.
 */
public final class DataStore {

    private final JavaPlugin plugin;
    private final File playersFile;
    private final File cooldownsFile;
    private final File secretFile;

    private final Map<UUID, AnomalyStamp> active = new HashMap<>();
    private final Map<String, UUID> serialOwners = new HashMap<>();
    /** serial -> (ability index -> epoch millis when ready) */
    private final Map<String, Map<Integer, Long>> cooldowns = new HashMap<>();

    private byte[] secret;
    private boolean dirty;

    public DataStore(JavaPlugin plugin) {
        this.plugin = plugin;
        File dir = plugin.getDataFolder();
        this.playersFile = new File(dir, "players.yml");
        this.cooldownsFile = new File(dir, "cooldowns.yml");
        this.secretFile = new File(dir, "secret.key");
    }

    // ---------------------------------------------------------------- load / save

    public void load() {
        File dir = plugin.getDataFolder();
        if (!dir.exists() && !dir.mkdirs()) {
            plugin.getLogger().warning("Could not create plugin data folder.");
        }
        loadSecret();
        loadPlayers();
        loadCooldowns();
    }

    private void loadSecret() {
        try {
            if (secretFile.exists()) {
                secret = Base64.getDecoder().decode(Files.readString(secretFile.toPath()).trim());
            } else {
                secret = new byte[32];
                new SecureRandom().nextBytes(secret);
                Files.writeString(secretFile.toPath(), Base64.getEncoder().encodeToString(secret));
            }
        } catch (IOException | IllegalArgumentException ex) {
            throw new IllegalStateException("Could not load or create secret.key", ex);
        }
    }

    private void loadPlayers() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(playersFile);
        ConfigurationSection section = yaml.getConfigurationSection("players");
        if (section == null) return;
        for (String key : section.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                AnomalyType type = AnomalyType.fromId(section.getString(key + ".anomaly"));
                Variant variant = Variant.fromId(section.getString(key + ".variant"));
                String serial = section.getString(key + ".serial");
                if (type == null || variant == null || serial == null) {
                    plugin.getLogger().warning("Skipping corrupt players.yml entry: " + key);
                    continue;
                }
                active.put(id, new AnomalyStamp(type, variant, serial));
                serialOwners.put(serial, id);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Skipping corrupt players.yml entry: " + key);
            }
        }
    }

    private void loadCooldowns() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(cooldownsFile);
        ConfigurationSection section = yaml.getConfigurationSection("cooldowns");
        if (section == null) return;
        long now = System.currentTimeMillis();
        for (String serial : section.getKeys(false)) {
            ConfigurationSection abilities = section.getConfigurationSection(serial);
            if (abilities == null) continue;
            for (String idx : abilities.getKeys(false)) {
                try {
                    long end = abilities.getLong(idx);
                    if (end > now) {
                        cooldowns.computeIfAbsent(serial, k -> new HashMap<>()).put(Integer.parseInt(idx), end);
                    }
                } catch (NumberFormatException ignored) {
                    // skip bad key
                }
            }
        }
    }

    public void save() {
        long now = System.currentTimeMillis();
        cooldowns.values().removeIf(m -> {
            m.values().removeIf(end -> end <= now);
            return m.isEmpty();
        });

        YamlConfiguration players = new YamlConfiguration();
        for (Map.Entry<UUID, AnomalyStamp> e : active.entrySet()) {
            String base = "players." + e.getKey();
            players.set(base + ".anomaly", e.getValue().type().id());
            players.set(base + ".variant", e.getValue().variant().id());
            players.set(base + ".serial", e.getValue().serial());
        }

        YamlConfiguration cds = new YamlConfiguration();
        for (Map.Entry<String, Map<Integer, Long>> e : cooldowns.entrySet()) {
            for (Map.Entry<Integer, Long> c : e.getValue().entrySet()) {
                cds.set("cooldowns." + e.getKey() + "." + c.getKey(), c.getValue());
            }
        }

        try {
            players.save(playersFile);
            cds.save(cooldownsFile);
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Failed to save data: " + ex.getMessage());
        }
    }

    public void markDirty() {
        dirty = true;
    }

    public boolean isDirty() {
        return dirty;
    }

    public byte[] secret() {
        return secret;
    }

    // ---------------------------------------------------------------- ownership

    public Optional<AnomalyStamp> active(UUID player) {
        return Optional.ofNullable(active.get(player));
    }

    public boolean isSerialActive(String serial) {
        return serialOwners.containsKey(serial);
    }

    public Optional<UUID> ownerOfSerial(String serial) {
        return Optional.ofNullable(serialOwners.get(serial));
    }

    public Collection<UUID> owners() {
        return List.copyOf(active.keySet());
    }

    /** Replaces any existing anomaly for the player. Returns the previous one, if any. */
    public Optional<AnomalyStamp> setActive(UUID player, AnomalyStamp stamp) {
        AnomalyStamp previous = active.put(player, stamp);
        if (previous != null) serialOwners.remove(previous.serial());
        serialOwners.put(stamp.serial(), player);
        markDirty();
        return Optional.ofNullable(previous);
    }

    public Optional<AnomalyStamp> clearActive(UUID player) {
        AnomalyStamp previous = active.remove(player);
        if (previous != null) {
            serialOwners.remove(previous.serial());
            markDirty();
        }
        return Optional.ofNullable(previous);
    }

    // ---------------------------------------------------------------- cooldowns

    public long cooldownEnd(String serial, int ability) {
        Map<Integer, Long> m = cooldowns.get(serial);
        if (m == null) return 0L;
        return m.getOrDefault(ability, 0L);
    }

    public void setCooldownEnd(String serial, int ability, long endMillis) {
        if (endMillis <= System.currentTimeMillis()) {
            Map<Integer, Long> m = cooldowns.get(serial);
            if (m != null) {
                m.remove(ability);
                if (m.isEmpty()) cooldowns.remove(serial);
            }
        } else {
            cooldowns.computeIfAbsent(serial, k -> new HashMap<>()).put(ability, endMillis);
        }
        markDirty();
    }

    public void clearCooldowns(String serial) {
        if (cooldowns.remove(serial) != null) markDirty();
    }
}
