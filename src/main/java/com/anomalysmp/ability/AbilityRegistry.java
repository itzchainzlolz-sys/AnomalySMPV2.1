package com.anomalysmp.ability;

import com.anomalysmp.anomaly.AnomalyType;

import java.util.EnumMap;
import java.util.Map;

public final class AbilityRegistry {

    private final Map<AnomalyType, Ability[]> abilities = new EnumMap<>(AnomalyType.class);

    /** @param index 1 or 2 */
    public void register(AnomalyType type, int index, Ability ability) {
        abilities.computeIfAbsent(type, k -> new Ability[2])[index - 1] = ability;
    }

    /** @return the ability, or null if it is not implemented yet */
    public Ability find(AnomalyType type, int index) {
        Ability[] arr = abilities.get(type);
        return arr == null ? null : arr[index - 1];
    }
}
