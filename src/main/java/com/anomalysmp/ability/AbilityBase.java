package com.anomalysmp.ability;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.Settings;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.util.CrowdControl;
import com.anomalysmp.util.Damage;
import com.anomalysmp.util.Displays;
import com.anomalysmp.util.Fx;
import com.anomalysmp.util.Targets;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Shared plumbing for the 18 abilities. Tunables come from abilities.<anomaly>.ability<n>.<key> via cfg(). */
public abstract class AbilityBase implements Ability {

    protected final AnomalySMP plugin;
    protected final AnomalyType type;
    protected final int index;
    protected final Settings settings;
    protected final Fx fx;
    protected final Targets targets;
    protected final Damage damage;
    protected final CrowdControl cc;
    protected final Displays displays;

    protected AbilityBase(AnomalySMP plugin, AnomalyType type, int index) {
        this.plugin = plugin;
        this.type = type;
        this.index = index;
        this.settings = plugin.settings();
        this.fx = plugin.fx();
        this.targets = plugin.targets();
        this.damage = plugin.damage();
        this.cc = plugin.cc();
        this.displays = plugin.displays();
    }

    protected double cfg(String key, double def) {
        return settings.ability(type, index, key, def);
    }

    protected boolean usable(Player p) {
        if (!p.isValid() || p.isDead() || p.getGameMode() == GameMode.SPECTATOR) return false;
        if (settings.disabledWorlds().contains(p.getWorld().getName())) {
            fail(p, "Abilities are disabled in this world.");
            return false;
        }
        return true;
    }

    protected void fail(Player p, String message) {
        p.sendMessage(Component.text(message, NamedTextColor.RED));
    }

    /** Pulls an entity toward a point without letting it accelerate without bound. */
    protected void pullToward(LivingEntity e, Location core, double strength, double maxSpeed) {
        Vector to = core.toVector().subtract(targets.body(e).toVector());
        double dist = to.length();
        if (dist < 0.9) {
            e.setVelocity(e.getVelocity().multiply(0.5));
            return;
        }
        double mag = Math.min(maxSpeed, strength * (1.0 + 2.0 / dist));
        Vector v = e.getVelocity().multiply(0.55).add(to.normalize().multiply(mag));
        if (v.length() > maxSpeed) {
            v.normalize().multiply(maxSpeed);
        }
        e.setVelocity(v);
    }

    /** Horizontal unit vector away from center (random if on top of it). */
    protected Vector awayFrom(Location center, Location target) {
        Vector v = target.toVector().subtract(center.toVector()).setY(0);
        if (v.lengthSquared() < 1.0E-6) {
            double a = Math.random() * Math.PI * 2;
            return new Vector(Math.cos(a), 0, Math.sin(a));
        }
        return v.normalize();
    }

    protected void heal(Player p, double amount) {
        double max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
        p.setHealth(Math.min(max, p.getHealth() + amount));
    }
}
