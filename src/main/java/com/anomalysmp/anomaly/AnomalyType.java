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
            "Aim a gravity well that drags nearby enemies inward for 3 seconds, then implodes for damage.",
            "Conjure a black hole with an accretion disk and energy jets. It crushes nearby enemies for 5 seconds, then blasts them away.",
            "Slightly reduces incoming knockback.", "Nearby dropped items slowly move toward you."),
    CHRONO("Chrono", NamedTextColor.GOLD,
            "Hourglass Field", "Temporal Rewind",
            "Creates a large clock-shaped field. Enemies inside are slowed; you and your allies are sped up.",
            "Return to where you were 4 seconds ago, restore some health, clear debuffs (including freezes), rewind your armor durability (broken armor comes back too) and shockwave the spot you left.",
            "Slowness effects last 10% less.", "Slightly reduces hunger exhaustion."),
    GLACIER("Glacier", NamedTextColor.AQUA,
            "Frost Nova", "Glacial Impale",
            "An expanding ice ring damages enemies and freezes them solid. Frozen players cannot move at all.",
            "A line of massive ice spikes erupts through the ground, damaging and rooting enemies.",
            "Fire damage duration is reduced by 10%.", "Ice particles appear while sprinting."),
    PLAGUE("Plague", NamedTextColor.GREEN,
            "Miasma", "Contagion",
            "A toxic cloud follows you, damaging nearby enemies over time and healing you.",
            "Infect an enemy. The infection spreads to nearby players, then bursts. Water or milk cleanses it.",
            "Poison effects last slightly less.", "Occasional green particles."),
    PHANTASM("Phantasm", NamedTextColor.GRAY,
            "Wraith Veil", "Rift Step",
            "True invisibility: your armor and held items vanish too, and you move faster. Your next melee hit is a powerful ambush.",
            "Dash forward through enemies, damaging everyone in your path.",
            "Slightly reduces fall damage.", "Ghost particles appear while sneaking."),
    TERRA("Terra", TextColor.color(0x8B5A2B),
            "Bedrock Fist", "Cataclysm Leap",
            "A giant hand of blocks rises from the sky and smashes the enemy you are aiming at, pinning them to the ground.",
            "Launch into the air, then slam into the ground, creating a shockwave of flying rock.",
            "Slightly reduces fall damage.", "Small chance to resist explosion knockback."),
    NOVA("Nova", TextColor.color(0xFF8800),
            "Solar Flare", "Meteor Shower",
            "A bright burst of solar energy that blinds and scorches nearby enemies.",
            "Mark an area and rain fiery meteors from the sky for 5 seconds. Each meteor explodes for 2.5 hearts, ignites enemies and never hurts you or your allies.",
            "Fire Resistance effects last 10% longer.", "Flame particles appear while sprinting."),
    TIDAL("Tidal", TextColor.color(0x1E90FF),
            "Riptide Surge", "Tsunami",
            "Fire a crushing water lance. The first enemy hit takes damage, is dragged to you, is soaked (slowed) and has their shield disabled.",
            "Summon a massive wall of water that carries enemies forward before crashing down on them.",
            "Permanent Water Breathing.", "Faster swimming."),
    TEMPEST("Tempest", TextColor.color(0xCFE8FF),
            "Stormchain", "Cyclone",
            "Call down a bolt on the enemy you aim at. The lightning chains to up to 3 more nearby enemies, shocking them (slowed, draws interrupted) and locking their ender pearls and chorus fruit for a few seconds.",
            "Create a tornado that lifts and spins enemies, then hurls them high into the air for heavy fall damage.",
            "Double Jump: one extra lunge forward while airborne, no cooldown, refreshes on landing.",
            "You take no fall damage."),
    SERAPH("Seraph", TextColor.color(0xFFE9A8),
            "Radiant Renewal", "Blossom Sanctuary",
            "A wave of holy light heals you and your allies (teammates and trusted players) nearby, grants Regeneration and cleanses poison, wither and fire.",
            "Plant a sanctuary of blooming flowers. Allies inside heal rapidly and gain Resistance; enemies inside are weakened and slowed.",
            "Slightly faster natural health regeneration.",
            "You heal 20% more from golden apples, potions and regeneration.");

    private final String displayName;
    private final TextColor color;
    private final String[] abilityNames;
    private final String[] abilityDescriptions;
    private final List<String> passives;

    AnomalyType(String displayName, TextColor color, String ability1, String ability2,
                String description1, String description2, String passive1, String passive2) {
        this.displayName = displayName;
        this.color = color;
        this.abilityNames = new String[]{ability1, ability2};
        this.abilityDescriptions = new String[]{description1, description2};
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

    /** @param index 1 or 2 */
    public String abilityDescription(int index) {
        return abilityDescriptions[index - 1];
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
