package com.anomalysmp.forge;

import com.anomalysmp.AnomalySMP;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.bukkit.util.Transformation;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Forge registry + physical presence. A Forge is an indestructible Barrier block (collision) plus a display
 * entity (the custom look) and an Interaction entity (reliable click target). Visuals self-heal.
 */
public final class ForgeManager {

    private final AnomalySMP plugin;
    private final File file;
    private final NamespacedKey idKey;
    private final Map<Integer, Forge> forges = new LinkedHashMap<>();
    private final Map<String, Forge> byPos = new LinkedHashMap<>();
    private int nextId = 1;
    private boolean dirty;

    public ForgeManager(AnomalySMP plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "forges.yml");
        this.idKey = new NamespacedKey(plugin, "forge_id");
    }

    public NamespacedKey idKey() {
        return idKey;
    }

    // ------------------------------------------------------------ persistence

    public void load() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        nextId = Math.max(1, yaml.getInt("next-id", 1));
        ConfigurationSection sec = yaml.getConfigurationSection("forges");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            try {
                int id = Integer.parseInt(key);
                UUID world = UUID.fromString(sec.getString(key + ".world", ""));
                Forge f = new Forge(id, world, sec.getInt(key + ".x"), sec.getInt(key + ".y"), sec.getInt(key + ".z"));
                forges.put(id, f);
                byPos.put(f.posKey(), f);
                nextId = Math.max(nextId, id + 1);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Skipping corrupt forges.yml entry: " + key);
            }
        }
    }

    public void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("next-id", nextId);
        for (Forge f : forges.values()) {
            String b = "forges." + f.id();
            yaml.set(b + ".world", f.worldId().toString());
            yaml.set(b + ".x", f.x());
            yaml.set(b + ".y", f.y());
            yaml.set(b + ".z", f.z());
        }
        try {
            yaml.save(file);
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Failed to save forges.yml: " + ex.getMessage());
        }
    }

    public boolean isDirty() {
        return dirty;
    }

    // ------------------------------------------------------------ queries

    public Collection<Forge> all() {
        return List.copyOf(forges.values());
    }

    public Optional<Forge> byId(int id) {
        return Optional.ofNullable(forges.get(id));
    }

    public Optional<Forge> at(Block block) {
        return Optional.ofNullable(byPos.get(block.getWorld().getUID() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ()));
    }

    public Optional<Forge> nearest(Location loc, double maxDistance) {
        Forge best = null;
        double bestD = maxDistance * maxDistance;
        for (Forge f : forges.values()) {
            if (!f.worldId().equals(loc.getWorld().getUID())) continue;
            double dx = f.x() + 0.5 - loc.getX();
            double dy = f.y() + 0.5 - loc.getY();
            double dz = f.z() + 0.5 - loc.getZ();
            double d = dx * dx + dy * dy + dz * dz;
            if (d <= bestD) {
                bestD = d;
                best = f;
            }
        }
        return Optional.ofNullable(best);
    }

    // ------------------------------------------------------------ create / remove

    public Forge place(Location blockLoc) {
        Forge f = new Forge(nextId++, blockLoc.getWorld().getUID(), blockLoc.getBlockX(), blockLoc.getBlockY(), blockLoc.getBlockZ());
        forges.put(f.id(), f);
        byPos.put(f.posKey(), f);
        dirty = true;
        save();
        ensureVisuals(f);
        return f;
    }

    public void remove(Forge f) {
        forges.remove(f.id());
        byPos.remove(f.posKey());
        World w = f.world();
        if (w != null) {
            Location base = f.base();
            for (Entity e : w.getNearbyEntities(base, 1.5, 3, 1.5)) {
                Integer id = e.getPersistentDataContainer().get(idKey, PersistentDataType.INTEGER);
                if (id != null && id == f.id()) e.remove();
            }
            Block b = w.getBlockAt(f.x(), f.y(), f.z());
            if (b.getType() == Material.BARRIER) b.setType(Material.AIR, false);
        }
        dirty = true;
        save();
    }

    // ------------------------------------------------------------ visuals

    public void ensureAll() {
        for (Forge f : forges.values()) ensureVisuals(f);
    }

    /** Makes sure the barrier, display and interaction entity exist exactly once. Skips unloaded chunks. */
    public void ensureVisuals(Forge f) {
        World w = f.world();
        if (w == null || !w.isChunkLoaded(f.x() >> 4, f.z() >> 4)) return;
        Chunk chunk = w.getChunkAt(f.x() >> 4, f.z() >> 4);
        if (!chunk.isEntitiesLoaded()) return;

        Block block = w.getBlockAt(f.x(), f.y(), f.z());
        if (block.getType() != Material.BARRIER) block.setType(Material.BARRIER, false);

        Location base = f.base();
        List<Entity> displays = new ArrayList<>();
        List<Entity> interactions = new ArrayList<>();
        for (Entity e : w.getNearbyEntities(base, 1.5, 3, 1.5)) {
            Integer id = e.getPersistentDataContainer().get(idKey, PersistentDataType.INTEGER);
            if (id == null || id != f.id()) continue;
            if (e instanceof Interaction) interactions.add(e);
            else if (e instanceof Display && !(e instanceof org.bukkit.entity.TextDisplay)) displays.add(e);
        }
        trim(displays);
        trim(interactions);
        if (displays.isEmpty()) spawnDisplay(f, w);
        if (interactions.isEmpty()) spawnInteraction(f, w);
    }

    private void trim(List<Entity> list) {
        while (list.size() > 1) {
            list.remove(list.size() - 1).remove();
        }
    }

    private void spawnDisplay(Forge f, World w) {
        if (plugin.settings().useCustomModels()) {
            ItemStack stack = new ItemStack(Material.NETHER_STAR);
            ItemMeta meta = stack.getItemMeta();
            meta.setItemModel(new NamespacedKey("anomalysmp", "forge"));
            stack.setItemMeta(meta);
            Location at = new Location(w, f.x() + 0.5, f.y() + 0.5, f.z() + 0.5);
            w.spawn(at, ItemDisplay.class, d -> {
                d.setItemStack(stack);
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setViewRange(2.0f);
                d.getPersistentDataContainer().set(idKey, PersistentDataType.INTEGER, f.id());
            });
        } else {
            Location at = new Location(w, f.x(), f.y(), f.z());
            w.spawn(at, BlockDisplay.class, d -> {
                d.setBlock(Material.ENCHANTING_TABLE.createBlockData());
                d.setViewRange(2.0f);
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1f, 1f, 1f), new Quaternionf()));
                d.getPersistentDataContainer().set(idKey, PersistentDataType.INTEGER, f.id());
            });
        }
    }

    private void spawnInteraction(Forge f, World w) {
        Location at = new Location(w, f.x() + 0.5, f.y(), f.z() + 0.5);
        w.spawn(at, Interaction.class, i -> {
            i.setInteractionWidth(1.05f);
            i.setInteractionHeight(1.2f);
            i.setInvulnerable(true);
            i.getPersistentDataContainer().set(idKey, PersistentDataType.INTEGER, f.id());
        });
    }

    /** Forge id of an entity that belongs to a forge, or null. */
    public Integer forgeIdOf(Entity e) {
        return e.getPersistentDataContainer().get(idKey, PersistentDataType.INTEGER);
    }
}
