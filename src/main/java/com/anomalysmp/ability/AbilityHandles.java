package com.anomalysmp.ability;

import com.anomalysmp.ability.impl.NovaAbilities;
import com.anomalysmp.ability.impl.PhantasmAbilities;
import com.anomalysmp.ability.impl.PlagueAbilities;
import com.anomalysmp.ability.impl.TerraAbilities;

/** The few ability instances that also need to react to events (ambush, reflect, interrupt, cleanse). */
public record AbilityHandles(
        PhantasmAbilities.WraithVeil veil,
        TerraAbilities.BedrockAegis aegis,
        NovaAbilities.Supernova supernova,
        PlagueAbilities.Contagion contagion) {
}
