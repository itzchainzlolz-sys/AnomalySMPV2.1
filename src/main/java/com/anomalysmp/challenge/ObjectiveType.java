package com.anomalysmp.challenge;

public enum ObjectiveType {
    /** Complete a vanilla advancement (target = namespaced key). Also counts if already completed. */
    ADVANCEMENT,
    /** Kill N mobs of an entity type (target = EntityType name). */
    KILL_ENTITY,
    /** Generate loot from N structure chests (target = loot-table path substring, e.g. chests/ancient_city). */
    LOOT,
    /** Break N blocks of a type (target = Material name). */
    MINE,
    /** Stay alive for N seconds without dying (statistic: time since last death). */
    SURVIVE,
    /** Kill N different players. */
    KILL_PLAYERS,
    /** Kill N players who currently hold an anomaly. */
    KILL_HOLDERS;

    public static ObjectiveType fromString(String s) {
        if (s == null) return null;
        try {
            return valueOf(s.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
