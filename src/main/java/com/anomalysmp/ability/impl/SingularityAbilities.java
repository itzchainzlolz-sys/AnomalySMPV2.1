package com.anomalysmp.ability.impl;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.ability.AbilityBase;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.anomaly.Variant;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class SingularityAbilities {

    private static final Color VOID = Color.fromRGB(15, 0, 30);
    private static final Color PURPLE = Color.fromRGB(150, 60, 255);
    private static final Color VIOLET = Color.fromRGB(200, 140, 255);
    private static final Color ORANGE = Color.fromRGB(255, 150, 40);
    private static final Color PINK = Color.fromRGB(255, 90, 200);

    private SingularityAbilities() {}

    /** Gravity well: pulls enemies inward for a few seconds, then implodes. */
    public static final class EventHorizon extends AbilityBase {

        public EventHorizon(AnomalySMP plugin) {
            super(plugin, AnomalyType.SINGULARITY, 1);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final Location core = targets.aimPoint(caster, cfg("range", 14)).add(0, 1.0, 0);
            final double radius = cfg("radius", 8);
            final int duration = (int) cfg("pull-ticks", 60);
            final double pull = cfg("pull-strength", 0.2);
            final double dmg = cfg("damage", 6);
            final double implodeRadius = cfg("implode-radius", 4);
            final int arms = 3;

            fx.sound(core, "entity.enderman.teleport", 1.5f, 0.4f);
            fx.sound(core, "block.beacon.activate", 1.2f, 0.5f);

            new BukkitRunnable() {
                int t = 0;
                final Map<UUID, Boolean> affected = new HashMap<>();

                @Override
                public void run() {
                    t++;
                    double progress = Math.min(1.0, (double) t / duration);
                    int steps = fx.n(9);
                    for (int arm = 0; arm < arms; arm++) {
                        double base = t * 0.32 + arm * (Math.PI * 2 / arms);
                        for (int k = 0; k < steps; k++) {
                            double rr = radius * (1 - progress * 0.7) * (1 - k / (double) (steps + 1)) + 0.6;
                            double a = base + k * 0.55;
                            Location p = core.clone().add(Math.cos(a) * rr, (k - steps / 2.0) * 0.05, Math.sin(a) * rr);
                            fx.dustPoint(p, k % 2 == 0 ? PURPLE : VIOLET, 1.2f);
                        }
                    }
                    fx.dust(core, VOID, 3.0f, 8, 0.25);
                    fx.particle(core, Particle.PORTAL, 10, 1.2, 1.2, 1.2, 0.3);
                    if (t % 4 == 0) {
                        fx.dustRing(core, radius * (1 - progress * 0.5), 28, -0.9, PURPLE, 1.0f);
                    }
                    if (t % 10 == 0) {
                        fx.sound(core, "block.portal.ambient", 0.8f, 0.5f + (float) progress);
                    }

                    for (LivingEntity e : targets.enemies(caster, core, radius)) {
                        Boolean ok = affected.get(e.getUniqueId());
                        if (ok == null) {
                            ok = cc.tryApply(e, "pull", duration * 50L);
                            affected.put(e.getUniqueId(), ok);
                        }
                        if (ok) pullToward(e, core, pull, 0.85);
                    }

                    if (t >= duration) {
                        cancel();
                        implode();
                    }
                }

                private void implode() {
                    fx.sound(core, "entity.generic.explode", 2.0f, 0.5f);
                    fx.sound(core, "entity.warden.sonic_boom", 1.0f, 0.7f);
                    fx.sphere(core, 3.0, 70, p -> fx.dustPoint(p, VOID, 1.8f));
                    fx.sphere(core, 4.5, 60, p -> fx.dustPoint(p, PURPLE, 1.4f));
                    fx.particle(core, Particle.REVERSE_PORTAL, 90, 1.0, 1.0, 1.0, 0.6);
                    fx.particle(core, Particle.END_ROD, 40, 0.6, 0.6, 0.6, 0.35);
                    fx.particle(core, Particle.EXPLOSION, 3, 0.8, 0.8, 0.8, 0.0);
                    for (LivingEntity e : targets.enemies(caster, core, implodeRadius)) {
                        damage.hit(caster, e, dmg, false);
                        Vector in = core.toVector().subtract(targets.body(e).toVector());
                        if (in.lengthSquared() > 0.01) {
                            e.setVelocity(in.normalize().multiply(0.5).setY(0.35));
                        }
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }

    /** Black hole with accretion disk and jets: crushes for 5s, then blasts everything away. */
    public static final class BlackHoleCollapse extends AbilityBase {

        public BlackHoleCollapse(AnomalySMP plugin) {
            super(plugin, AnomalyType.SINGULARITY, 2);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final Location core = targets.aimPoint(caster, cfg("range", 18)).add(0, cfg("height", 3), 0);
            final double radius = cfg("radius", 10);
            final int duration = (int) cfg("crush-ticks", 100);
            final double pull = cfg("pull-strength", 0.28);
            final double crushRadius = cfg("crush-radius", 4.5);
            final double crushDamage = cfg("crush-damage", 1.5);
            final double blastDamage = cfg("blast-damage", 7);
            final double blastKnock = cfg("blast-knockback", 1.8);

            final Vector axis = new Vector(0.35, 1, 0.2).normalize();
            final Vector u = axis.clone().crossProduct(new Vector(0, 0, 1)).normalize();
            final Vector w = axis.clone().crossProduct(u).normalize();
            final double[] ringRadii = {2.4, 3.2, 4.0, 4.9};
            final Color[] ringColors = {ORANGE, PINK, PURPLE, VIOLET};

            fx.sound(core, "entity.wither.spawn", 1.2f, 0.5f);
            fx.sound(core, "block.end_portal.spawn", 1.0f, 0.6f);

            new BukkitRunnable() {
                int t = 0;
                final Map<UUID, Boolean> affected = new HashMap<>();

                @Override
                public void run() {
                    t++;
                    double grow = Math.min(1.0, t / 12.0);
                    double coreR = (0.9 + 0.25 * Math.sin(t * 0.3)) * grow;

                    fx.sphere(core, coreR, 26, p -> fx.dustPoint(p, VOID, 2.2f));

                    for (int r = 0; r < ringRadii.length; r++) {
                        double rad = ringRadii[r] * grow;
                        double omega = 1.8 / ringRadii[r];
                        int pts = fx.n(16);
                        for (int i = 0; i < pts; i++) {
                            double a = t * omega + i * (Math.PI * 2 / pts);
                            Location p = core.clone()
                                    .add(u.clone().multiply(Math.cos(a) * rad))
                                    .add(w.clone().multiply(Math.sin(a) * rad));
                            fx.dustPoint(p, ringColors[r], 1.3f);
                        }
                    }

                    int jetSteps = fx.n(10);
                    for (int sign = -1; sign <= 1; sign += 2) {
                        for (int k = 1; k <= jetSteps; k++) {
                            double d = coreR + k * 0.9;
                            Location p = core.clone().add(axis.clone().multiply(sign * d))
                                    .add(Math.random() * 0.2 - 0.1, 0, Math.random() * 0.2 - 0.1);
                            if (k % 2 == 0) {
                                fx.particle(p, Particle.END_ROD, 1, 0.03, 0.03, 0.03, 0.01);
                            } else {
                                fx.dustPoint(p, VIOLET, 1.0f);
                            }
                        }
                    }

                    if (t % 5 == 0) {
                        fx.dustRing(core, radius, 40, -core.getY() + core.getWorld().getHighestBlockYAt(core) + 1.1,
                                PURPLE, 1.0f);
                    }
                    if (t % 10 == 0) {
                        fx.sound(core, "block.beacon.ambient", 1.0f, 0.5f);
                    }

                    for (LivingEntity e : targets.enemies(caster, core, radius)) {
                        Boolean ok = affected.get(e.getUniqueId());
                        if (ok == null) {
                            ok = cc.tryApply(e, "pull", duration * 50L);
                            affected.put(e.getUniqueId(), ok);
                        }
                        if (!ok) continue;
                        pullToward(e, core, pull, 0.95);
                        if (t % 10 == 0 && targets.body(e).distance(core) <= crushRadius) {
                            damage.hit(caster, e, crushDamage, false);
                            fx.particle(targets.body(e), Particle.SMOKE, 8, 0.3, 0.5, 0.3, 0.02);
                            fx.sound(targets.body(e), "entity.player.hurt", 0.6f, 0.6f);
                        }
                    }

                    if (t >= duration) {
                        cancel();
                        blast();
                    }
                }

                private void blast() {
                    fx.sound(core, "entity.generic.explode", 3.0f, 0.5f);
                    fx.sound(core, "entity.ender_dragon.growl", 1.5f, 0.6f);
                    fx.particle(core, Particle.EXPLOSION_EMITTER, 1, 0, 0, 0, 0);
                    fx.particle(core, Particle.END_ROD, 80, 1.0, 1.0, 1.0, 0.8);
                    fx.particle(core, Particle.REVERSE_PORTAL, 120, 1.5, 1.5, 1.5, 1.0);
                    // expanding shock sphere over 8 ticks
                    new BukkitRunnable() {
                        int s = 0;

                        @Override
                        public void run() {
                            s++;
                            double r = radius * s / 8.0;
                            fx.sphere(core, r, 90, p -> fx.dustPoint(p, s % 2 == 0 ? PURPLE : VIOLET, 1.6f));
                            if (s >= 8) cancel();
                        }
                    }.runTaskTimer(plugin, 1L, 1L);

                    for (LivingEntity e : targets.enemies(caster, core, radius + 1)) {
                        double dist = targets.body(e).distance(core);
                        Vector out = targets.body(e).toVector().subtract(core.toVector());
                        if (out.lengthSquared() < 0.01) out = new Vector(0, 1, 0);
                        double scale = 1.0 - Math.min(0.5, dist / (radius + 1) * 0.5);
                        damage.hit(caster, e, blastDamage * scale, false);
                        e.setVelocity(out.normalize().multiply(blastKnock * scale).setY(0.7));
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }
}
