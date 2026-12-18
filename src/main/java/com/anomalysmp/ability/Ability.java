package com.anomalysmp.ability;

import com.anomalysmp.anomaly.Variant;
import org.bukkit.entity.Player;

/** One active ability. Implemented per anomaly in the ability stage. */
public interface Ability {

    /**
     * Attempts to cast. Return true if the ability actually fired (cooldown starts),
     * false if it was refused (cooldown NOT started).
     */
    boolean cast(Player caster, Variant variant);
}
