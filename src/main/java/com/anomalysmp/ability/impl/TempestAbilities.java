package com.anomalysmp.ability.impl;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.ability.AbilityBase;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.anomaly.Variant;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class TempestAbilities {

    private static final Color WIND = Color.fromRGB(225, 240, 255);
    private static final Color STORM = Color.fromRGB(150, 175, 205);
    private static final Color SKY = Color.fromRGB(150, 215, 255);

    private TempestAbilities() {}

    /** Powerful wind blast: launches nearby enemies backward. */
    public static final class GaleForce extends AbilityBase {

        public GaleForce(AnomalySMP plugin) {
            super(plugin, AnomalyType.TEMPEST, 1);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final Location center = caster.getLocation().clone();
            final double radius = cfg("radius", 8);
            final double dmg = cfg("damage", 3);
            final double knock = cfg("knockback", 1.9);
            final double lift = cfg("lift", 0.55);

            fx.sound(center, "entity.breeze.wind_burst", 2.0f, 0.7f);
            fx.sound(center, "entity.wind_charge.wind_burst", 2.0f, 0.6f);
            fx.sound(center, "entity.phantom.flap", 1.5f, 0.5f);
            fx.particle(center.clone().add(0, 1, 0), Particle.GUST, 6, 0.5, 0.5, 0.5, 0);
            fx.particle(center.clone().add(0, 1, 0), Particle.CLOUD, 40, 0.6, 0.6, 0.6, 0.4);

            for (LivingEntity e : targets.enemies(caster, center.clone().add(0, 1, 0), radius)) {
                double d = targets.body(e).distance(center);
                double scale = 1.0 - Math.min(0.45, d / radius * 0.45);
                damage.hit(caster, e, dmg, false);
                e.setVelocity(awayFrom(center, e.getLocation()).multiply(knock * scale).setY(lift));
                fx.particle(targets.body(e), Particle.CLOUD, 10, 0.3, 0.4, 0.3, 0.1);
            }

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    t++;
                    double r = radius * t / 8.0;
                    for (int layer = 0; layer < 3; layer++) {
                        double y = 0.3 + layer * 0.7;
                        final int lyr = layer;
                        fx.ring(center, r, 60, y, t * 0.3 + layer, p -> {
                            fx.dustPoint(p, lyr == 1 ? SKY : WIND, 1.5f);
                            if (Math.random() < 0.1) fx.particle(p, Particle.CLOUD, 1, 0.05, 0.05, 0.05, 0.02);
                        });
                    }
                    if (t % 2 == 0) fx.ring(center, r, 12, 1.0, 0, p -> fx.particle(p, Particle.GUST, 1, 0, 0, 0, 0));
                    if (t >= 8) cancel();
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }

    /** Tornado that lifts enemies and spins them, then throws them outward. */
    public static final class Cyclone extends AbilityBase {

        public Cyclone(AnomalySMP plugin) {
            super(plugin, AnomalyType.TEMPEST, 2);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final Location base = targets.aimPoint(caster, cfg("range", 15));
            final double radius = cfg("radius", 5.5);
            final int duration = (int) cfg("duration-ticks", 80);
            final double funnelHeight = cfg("funnel-height", 9);
            final double throwDamage = cfg("throw-damage", 5);
            final double throwSpeed = cfg("throw-speed", 1.1);
            final double throwUp = cfg("throw-up", 2.6);
            final double liftSpeed = cfg("lift-speed", 0.42);

            Block under = base.clone().subtract(0, 0.5, 0).getBlock();
            final BlockData debris = under.getType().isAir() || !under.getType().isSolid()
                    ? Material.DIRT.createBlockData() : under.getBlockData();

            fx.sound(base, "entity.breeze.charge", 2.0f, 0.6f);
            fx.sound(base, "entity.wind_charge.throw", 2.0f, 0.5f);

            new BukkitRunnable() {
                int t = 0;
                final Map<UUID, Boolean> affected = new HashMap<>();

                @Override
                public void run() {
                    t++;
                    double grow = Math.min(1.0, t / 10.0);
                    // funnel: widening rings of spinning particles
                    int layers = fx.n(14);
                    for (int l = 0; l < layers; l++) {
                        double h = funnelHeight * grow * l / Math.max(1, layers - 1);
                        double rr = (0.7 + h * 0.5) * grow;
                        for (int k = 0; k < 3; k++) {
                            double a = t * 0.55 + h * 1.1 + k * (Math.PI * 2 / 3);
                            Location p = base.clone().add(Math.cos(a) * rr, h, Math.sin(a) * rr);
                            if (k == 0) {
                                fx.particle(p, Particle.CLOUD, 1, 0.05, 0.05, 0.05, 0.0);
                            } else {
                                fx.dustPoint(p, k == 1 ? STORM : WIND, 1.7f);
                            }
                        }
                    }
                    fx.particle(base.clone().add(0, 0.4, 0), Particle.BLOCK, 5, radius * 0.4, 0.2, radius * 0.4, 0.15, debris);
                    if (t % 6 == 0) fx.particle(base.clone().add(0, funnelHeight * 0.6, 0), Particle.GUST, 1, 1.0, 1.0, 1.0, 0);
                    if (t % 10 == 0) fx.sound(base, "entity.breeze.idle_air", 1.8f, 0.6f);

                    for (LivingEntity e : targets.enemies(caster, base.clone().add(0, funnelHeight / 2, 0), radius + 2)) {
                        double flat = Math.hypot(e.getLocation().getX() - base.getX(), e.getLocation().getZ() - base.getZ());
                        if (flat > radius) continue;
                        Boolean ok = affected.get(e.getUniqueId());
                        if (ok == null) {
                            ok = cc.tryApply(e, "airborne", (duration - t) * 50L);
                            affected.put(e.getUniqueId(), ok);
                        }
                        if (!ok) continue;
                        Vector rel = e.getLocation().toVector().subtract(base.toVector()).setY(0);
                        Vector tangent = new Vector(-rel.getZ(), 0, rel.getX());
                        if (tangent.lengthSquared() > 1.0E-6) tangent.normalize().multiply(0.18);
                        Vector inward = rel.lengthSquared() > 1.0E-6 ? rel.clone().normalize().multiply(-0.07) : new Vector();
                        double height = e.getLocation().getY() - base.getY();
                        double vy = height < funnelHeight ? liftSpeed : 0.05;
                        Vector v = tangent.add(inward).setY(vy);
                        e.setVelocity(v);
                        e.setFallDistance(0);
                    }

                    if (t >= duration) {
                        cancel();
                        finish();
                    }
                }

                private void finish() {
                    fx.sound(base, "entity.generic.explode", 1.5f, 1.6f);
                    fx.sound(base, "entity.breeze.wind_burst", 2.0f, 0.5f);
                    fx.particle(base.clone().add(0, 3, 0), Particle.CLOUD, 120, 2.0, 3.0, 2.0, 0.6);
                    fx.particle(base.clone().add(0, 3, 0), Particle.GUST, 5, 1.5, 1.5, 1.5, 0);
                    for (LivingEntity e : targets.enemies(caster, base.clone().add(0, funnelHeight / 2, 0), radius + 3)) {
                        if (!Boolean.TRUE.equals(affected.get(e.getUniqueId()))) continue;
                        damage.hit(caster, e, throwDamage, false);
                        e.setFallDistance(0);
                        e.setVelocity(awayFrom(base, e.getLocation()).multiply(throwSpeed).setY(throwUp));
                        fx.particle(targets.body(e), Particle.CLOUD, 15, 0.4, 0.5, 0.4, 0.2);
                    }
                    new BukkitRunnable() {
                        int s = 0;

                        @Override
                        public void run() {
                            s++;
                            double r = (radius + 4) * s / 8.0;
                            fx.ring(base, r, 60, 0.4, 0, p -> fx.dustPoint(p, WIND, 1.5f));
                            fx.ring(base, r * 0.8, 40, 1.4, 0, p -> fx.particle(p, Particle.CLOUD, 1, 0.1, 0.1, 0.1, 0.02));
                            if (s >= 8) cancel();
                        }
                    }.runTaskTimer(plugin, 1L, 1L);
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }
}
