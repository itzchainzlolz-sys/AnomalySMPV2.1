package com.anomalysmp.util;

import com.anomalysmp.combat.CombatTracker;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Ability damage. Attributed to the caster, so kills, combat tags and armour/shield rules all work normally. */
public final class Damage {

    private final CombatTracker combat;

    public Damage(CombatTracker combat) {
        this.combat = combat;
    }

    public boolean hit(Player caster, LivingEntity victim, double amount, boolean keepKnockback) {
        if (amount <= 0 || !victim.isValid() || victim.isDead()) return false;
        Vector before = victim.getVelocity();
        victim.damage(amount, caster);
        if (!keepKnockback) {
            victim.setVelocity(before);
        }
        if (victim instanceof Player vp) {
            combat.tag(vp);
            combat.tag(caster);
        }
        return true;
    }
}
