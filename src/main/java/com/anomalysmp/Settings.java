package com.anomalysmp;

import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.anomaly.Variant;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.List;
import java.util.Map;

/** Typed wrapper around config.yml. Always reads live values, so /anomalyadmin reload works. */
public final class Settings {

    private final AnomalySMP plugin;

    public Settings(AnomalySMP plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        plugin.reloadConfig();
    }

    private FileConfiguration cfg() {
        return plugin.getConfig();
    }

    // ------------------------------------------------------------ generic

    public double num(String path, double def) {
        return cfg().getDouble(path, def);
    }

    public List<String> stringList(String path) {
        return cfg().getStringList(path);
    }

    public boolean flag(String path, boolean def) {
        return cfg().getBoolean(path, def);
    }

    public String str(String path, String def) {
        return cfg().getString(path, def);
    }

    /** abilities.<anomaly>.ability<1|2>.<key> */
    public double ability(AnomalyType type, int index, String key, double def) {
        return num("abilities." + type.id() + ".ability" + index + "." + key, def);
    }

    /** passives.<anomaly>.<key> */
    public double passive(AnomalyType type, String key, double def) {
        return num("passives." + type.id() + "." + key, def);
    }

    // ------------------------------------------------------------ cooldowns

    /** @param ability 1 or 2 */
    public long cooldownSeconds(AnomalyType type, int ability, Variant variant) {
        String leaf = "ability" + ability + "." + variant.id();
        String specific = "cooldowns." + type.id() + "." + leaf;
        if (cfg().isSet(specific)) {
            return Math.max(0, cfg().getLong(specific));
        }
        return Math.max(0, cfg().getLong("cooldowns.default." + leaf, 60));
    }

    // ------------------------------------------------------------ misc

    public int combatTagSeconds() {
        return cfg().getInt("combat.tag-seconds", 15);
    }

    public boolean dropOnRecentPvp() {
        return cfg().getBoolean("death.drop-on-recent-pvp", true);
    }

    /** True once the resource pack (item models + HUD font) is installed on the server. */
    public boolean useCustomModels() {
        return cfg().getBoolean("resource-pack.enabled", false);
    }

    /**
     * Custom Model Data number for an anomaly item (usable in your own resource pack). Defaults:
     * regular 1001-1009, exclusive 2001-2009 (in the order of the anomaly list). Override under
     * resource-pack.custom-model-data.<anomaly>.<regular|exclusive>.
     */
    public int customModelData(AnomalyType type, Variant variant) {
        int def = (variant == Variant.EXCLUSIVE ? 2001 : 1001) + type.ordinal();
        return cfg().getInt("resource-pack.custom-model-data." + type.id() + "." + variant.id(), def);
    }

    /** Custom Model Data number of the Voidfall mace (default 3001). */
    public int customModelDataVoidfall() {
        return cfg().getInt("resource-pack.custom-model-data.voidfall", 3001);
    }

    /** Resource-location path of the anomaly's item model, e.g. "singularity" or "singularity_exclusive". */
    public static String modelPath(AnomalyType type, Variant variant) {
        return type.id() + (variant == Variant.EXCLUSIVE ? "_exclusive" : "");
    }

    public double particleMultiplier() {
        return Math.max(0.05, Math.min(1.0, num("performance.particle-multiplier", 1.0)));
    }

    public long ccImmunityMillis() {
        return (long) (Math.max(0, num("counterplay.cc-immunity-seconds", 3)) * 1000L);
    }

    public boolean affectMobs() {
        return flag("abilities.affect-mobs", true);
    }

    public List<String> disabledWorlds() {
        return cfg().getStringList("abilities.disabled-worlds");
    }

    public int ritualSeconds() {
        return Math.max(5, cfg().getInt("forge.ritual-seconds", 300));
    }

    public boolean recoverLostItems() {
        return flag("items.recover-lost", true);
    }

    public int hudIntervalTicks() {
        return Math.max(1, cfg().getInt("hud.update-ticks", 5));
    }

    public String challengeTitle(AnomalyType type) {
        return cfg().getString("advancements." + type.id() + ".title", type.displayName() + " Trial");
    }

    public List<Map<?, ?>> challengeObjectives(AnomalyType type) {
        return cfg().getMapList("advancements." + type.id() + ".objectives");
    }
}
