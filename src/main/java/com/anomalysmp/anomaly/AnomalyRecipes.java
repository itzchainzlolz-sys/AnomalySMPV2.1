package com.anomalysmp.anomaly;

import org.bukkit.Material;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.bukkit.Material.*;

/**
 * The nine Anomaly Forge recipes, exactly as specified. Each is a 3x3 layout (row-major, 9 slots) and every
 * occupied slot holds exactly ONE item.
 */
public final class AnomalyRecipes {

    private static final Map<AnomalyType, Material[]> RECIPES = new EnumMap<>(AnomalyType.class);

    static {
        RECIPES.put(AnomalyType.SINGULARITY, new Material[]{
                NETHER_STAR, ECHO_SHARD, OBSIDIAN,
                ENDER_PEARL, AMETHYST_SHARD, ENDER_PEARL,
                OBSIDIAN, ECHO_SHARD, NETHERITE_INGOT});
        RECIPES.put(AnomalyType.CHRONO, new Material[]{
                CLOCK, ECHO_SHARD, GOLD_BLOCK,
                AMETHYST_SHARD, DIAMOND, AMETHYST_SHARD,
                GOLD_BLOCK, ECHO_SHARD, NETHERITE_INGOT});
        RECIPES.put(AnomalyType.GLACIER, new Material[]{
                BLUE_ICE, PACKED_ICE, SNOW_BLOCK,
                DIAMOND, HEART_OF_THE_SEA, DIAMOND,
                SNOW_BLOCK, PACKED_ICE, BLUE_ICE});
        RECIPES.put(AnomalyType.PLAGUE, new Material[]{
                WITHER_ROSE, FERMENTED_SPIDER_EYE, NETHER_WART,
                POISONOUS_POTATO, NETHER_STAR, SPIDER_EYE,
                NETHER_WART, FERMENTED_SPIDER_EYE, WITHER_ROSE});
        RECIPES.put(AnomalyType.PHANTASM, new Material[]{
                PHANTOM_MEMBRANE, ECHO_SHARD, GHAST_TEAR,
                ENDER_PEARL, AMETHYST_SHARD, ENDER_PEARL,
                GHAST_TEAR, ECHO_SHARD, PHANTOM_MEMBRANE});
        RECIPES.put(AnomalyType.TERRA, new Material[]{
                ANCIENT_DEBRIS, OBSIDIAN, EMERALD_BLOCK,
                DIAMOND_BLOCK, NETHERITE_INGOT, DIAMOND_BLOCK,
                EMERALD_BLOCK, OBSIDIAN, ANCIENT_DEBRIS});
        RECIPES.put(AnomalyType.NOVA, new Material[]{
                BLAZE_ROD, FIRE_CHARGE, GOLD_BLOCK,
                MAGMA_CREAM, NETHER_STAR, MAGMA_CREAM,
                GOLD_BLOCK, FIRE_CHARGE, BLAZE_ROD});
        RECIPES.put(AnomalyType.TIDAL, new Material[]{
                PRISMARINE_SHARD, NAUTILUS_SHELL, SPONGE,
                HEART_OF_THE_SEA, TRIDENT, HEART_OF_THE_SEA,
                SPONGE, NAUTILUS_SHELL, PRISMARINE_SHARD});
        RECIPES.put(AnomalyType.TEMPEST, new Material[]{
                BREEZE_ROD, WIND_CHARGE, FEATHER,
                PHANTOM_MEMBRANE, DIAMOND_BLOCK, PHANTOM_MEMBRANE,
                FEATHER, WIND_CHARGE, BREEZE_ROD});
        RECIPES.put(AnomalyType.SERAPH, new Material[]{
                GHAST_TEAR, TOTEM_OF_UNDYING, GHAST_TEAR,
                GOLDEN_APPLE, NETHER_STAR, GOLDEN_APPLE,
                GLISTERING_MELON_SLICE, ENCHANTED_GOLDEN_APPLE, GLISTERING_MELON_SLICE});
    }

    private AnomalyRecipes() {}

    public static Material[] layout(AnomalyType type) {
        return RECIPES.get(type).clone();
    }

    /** @param grid 9 materials row-major; null/AIR for empty slots */
    public static Optional<AnomalyType> match(Material[] grid) {
        if (grid.length != 9) return Optional.empty();
        Material[] g = new Material[9];
        for (int i = 0; i < 9; i++) g[i] = grid[i] == null ? AIR : grid[i];
        for (Map.Entry<AnomalyType, Material[]> e : RECIPES.entrySet()) {
            if (Arrays.equals(e.getValue(), g)) return Optional.of(e.getKey());
        }
        return Optional.empty();
    }

    /** "NETHER_STAR" -> "Nether Star". */
    public static String pretty(Material m) {
        String[] parts = m.name().toLowerCase(Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }
}
