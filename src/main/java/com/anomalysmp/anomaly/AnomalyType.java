package com.anomalysmp.anomaly;

import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** The nine anomalies: names, colours, the two active abilities and the two passives. */
public enum AnomalyType {
    SINGULARITY("Singularity", NamedTextColor.DARK_PURPLE,
            "Event Horizon", "Black Hole Collapse",
            "Slightly reduces incoming knockback.", "Nearby dropped items slowly move toward you."),
    CHRONO("Chrono", NamedTextColor.GOLD,
            "Hourglass Field", "Temporal Rewind",
            "Slowness effects last 10% less.", "Slightly reduces hunger exhaustion."),
    GLACIER("Glacier", NamedTextColor.AQUA,
            "Frost Nova", "Glacial Impale",
            "Fire damage duration is reduced by 10%.", "Ice particles appear while sprinting."),
    PLAGUE("Plague", NamedTextColor.GREEN,
            "Miasma", "Contagion",
            "Poison effects last slightly less.", "Occasional green particles."),
    PHANTASM("Phantasm", NamedTextColor.GRAY,
            "Wraith Veil", "Rift Step",
            "Slightly reduces fall damage.", "Ghost particles appear while sneaking."),
    TERRA("Terra", TextColor.color(0x8B5A2B),
            "Bedrock Aegis", "Cataclysm Leap",
            "Slightly reduces fall damage.", "Small chance to resist explosion knockback."),
    NOVA("Nova", TextColor.color(0xFF8800),
            "Solar Flare", "Supernova",
            "Fire Resistance effects last 10% longer.", "Flame particles appear while sprinting."),
    TIDAL("Tidal", TextColor.color(0x1E90FF),
            "Riptide Surge", "Tsunami",
            "Permanent Water Breathing.", "Faster swimming."),
    TEMPEST("Tempest", TextColor.color(0xCFE8FF),
            "Gale Force", "Cyclone",
            "Double Jump: one extra jump while airborne, no cooldown, refreshes on landing.",
            "Slightly reduces fall damage.");

    private final String displayName;
    private final TextColor color;
    private final String[] abilityNames;
    private final List<String> passives;

    AnomalyType(String displayName, TextColor color, String ability1, String ability2,
                String passive1, String passive2) {
        this.displayName = displayName;
        this.color = color;
        this.abilityNames = new String[]{ability1, ability2};
        this.passives = List.of(passive1, passive2);
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String displayName() {
        return displayName;
    }

    public TextColor color() {
        return color;
    }

    /** @param index 1 or 2 */
    public String abilityName(int index) {
        return abilityNames[index - 1];
    }

    public List<String> passives() {
        return passives;
    }

    public static AnomalyType fromId(String id) {
        if (id == null) return null;
        for (AnomalyType t : values()) {
            if (t.id().equalsIgnoreCase(id)) return t;
        }
        return null;
    }

    public static List<String> ids() {
        return Arrays.stream(values()).map(AnomalyType::id).toList();
    }
}
