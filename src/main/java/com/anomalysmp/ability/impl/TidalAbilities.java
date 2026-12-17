package com.anomalysmp.ability.impl;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.ability.AbilityBase;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.anomaly.Variant;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class TidalAbilities {

    private static final Color FOAM = Color.fromRGB(235, 250, 255);
    private static final Color AQUA = Color.fromRGB(60, 170, 255);
    private static final Color DEEP = Color.fromRGB(20, 80, 200);

    private TidalAbilities() {}

    /**
     * A crushing water lance (built for PvP, not a dash). The first enemy it hits takes damage, has their shield
     * disabled, is dragged to the caster and soaked (slowed).
     */
    public static final class RiptideSurge extends AbilityBase {

        public RiptideSurge(AnomalySMP plugin) {
            super(plugin, AnomalyType.TIDAL, 1);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final double range = cfg("range", 22);
            final double speed = cfg("projectile-speed", 2.5);
            final double dmg = cfg("damage", 5);
            final double hitRadius = cfg("hit-radius", 1.6);
            final int pullTicks = (int) cfg("pull-ticks", 8);
            final double pullStrength = cfg("pull-strength", 1.1);
            final double holdDistance = cfg("hold-distance", 2.3);
            final int soakTicks = (int) cfg("soak-ticks", 50);
            final int soakAmp = (int) cfg("soak-amplifier", 1);
            final int shieldTicks = (int) cfg("shield-disable-ticks", 100);

            final Location origin = caster.getEyeLocation();
            final Vector dir = origin.getDirection().normalize();
            Vector r = dir.clone().crossProduct(new Vector(0, 1, 0));
            if (r.lengthSquared() < 1.0E-6) r = new Vector(1, 0, 0);
            final Vector right = r.normalize();
            final Vector up = right.clone().crossProduct(dir).normalize();

            fx.sound(origin, "item.trident.riptide_3", 1.5f, 1.2f);
            fx.sound(origin, "entity.player.splash.high_speed", 1.2f, 0.9f);
            fx.particle(origin.clone().add(dir.clone().multiply(0.8)), Particle.SPLASH, 40, 0.3, 0.3, 0.3, 0.3);

            new BukkitRunnable() {
                final Location head = origin.clone();
                double travelled = 0;
                int t = 0;

                @Override
                public void run() {
                    t++;
                    if (!caster.isOnline() || caster.isDead()) {
                        cancel();
                        return;
                    }
                    int sub = 3;
                    for (int i = 0; i < sub; i++) {
                        double step = speed / sub;
                        head.add(dir.clone().multiply(step));
                        travelled += step;
                        if (!head.getBlock().isPassable()) {
                            splash(head);
                            cancel();
                            return;
                        }
                        draw(head, travelled);
                        LivingEntity victim = null;
                        double best = Double.MAX_VALUE;
                        for (LivingEntity e : targets.enemies(caster, head, hitRadius)) {
                            double d = targets.body(e).distanceSquared(head);
                            if (d < best) {
                                best = d;
                                victim = e;
                            }
                        }
                        if (victim != null) {
                            cancel();
                            hit(victim);
                            return;
                        }
                        if (travelled >= range) {
                            splash(head);
                            cancel();
                            return;
                        }
                    }
                }

                private void draw(Location at, double dist) {
                    for (int k = 0; k < 4; k++) {
                        double a = dist * 2.4 + k * Math.PI / 2;
                        Location p = at.clone()
                                .add(right.clone().multiply(Math.cos(a) * 0.55))
                                .add(up.clone().multiply(Math.sin(a) * 0.55));
                        fx.dustPoint(p, k % 2 == 0 ? AQUA : FOAM, 1.4f);
                    }
                    fx.dust(at, DEEP, 2.2f, 3, 0.12);
                    fx.particle(at, Particle.SPLASH, 3, 0.2, 0.2, 0.2, 0.05);
                    fx.particle(at, Particle.BUBBLE_POP, 2, 0.25, 0.25, 0.25, 0.02);
                    fx.particle(at, Particle.FALLING_WATER, 2, 0.2, 0.2, 0.2, 0);
                }

                private void splash(Location at) {
                    fx.particle(at, Particle.SPLASH, 50, 0.5, 0.5, 0.5, 0.3);
                    fx.sphere(at, 1.2, 30, p -> fx.dustPoint(p, FOAM, 1.3f));
                    fx.sound(at, "entity.generic.splash", 1.5f, 1.0f);
                }

                private void hit(LivingEntity victim) {
                    Location c = targets.body(victim);
                    splash(c);
                    fx.sound(c, "item.trident.hit", 1.5f, 0.8f);
                    fx.sound(c, "entity.dolphin.splash", 1.5f, 0.7f);
                    fx.particle(c, Particle.BUBBLE_POP, 25, 0.4, 0.6, 0.4, 0.1);

                    // shield first, so the lance can't just be blocked
                    if (victim instanceof Player vp) {
                        vp.setCooldown(Material.SHIELD, shieldTicks);
                        if (vp.isBlocking()) vp.clearActiveItem();
                        vp.sendMessage(net.kyori.adventure.text.Component.text("Your shield was knocked aside!",
                                net.kyori.adventure.text.format.NamedTextColor.AQUA));
                    }
                    damage.hit(caster, victim, dmg, false);
                    victim.setFireTicks(0);
                    victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, soakTicks, soakAmp, false, true, true));

                    if (cc.tryApply(victim, "pull", pullTicks * 50L)) {
                        drag(victim);
                    }
                }

                /** Drags the victim to a point just in front of the caster over a few ticks, with a water tether. */
                private void drag(LivingEntity victim) {
                    new BukkitRunnable() {
                        int d = 0;

                        @Override
                        public void run() {
                            d++;
                            if (!victim.isValid() || victim.isDead() || !caster.isOnline() || d > pullTicks) {
                                cancel();
                                return;
                            }
                            Vector fwd = caster.getLocation().getDirection().setY(0);
                            if (fwd.lengthSquared() < 1.0E-6) fwd = new Vector(1, 0, 0);
                            Location goal = caster.getLocation().add(fwd.normalize().multiply(holdDistance));
                            Vector to = goal.toVector().subtract(victim.getLocation().toVector());
                            double dist = to.length();
                            if (dist > 1.0) {
                                victim.setVelocity(to.normalize().multiply(Math.min(pullStrength, dist * 0.45)).setY(0.12));
                            }
                            fx.line(caster.getEyeLocation().subtract(0, 0.3, 0), targets.body(victim), 0.5,
                                    p -> fx.dustPoint(p, AQUA, 1.1f));
                            fx.particle(targets.body(victim), Particle.SPLASH, 4, 0.3, 0.5, 0.3, 0.1);
                            if (d == 1) fx.sound(caster.getLocation(), "entity.fishing_bobber.retrieve", 1.5f, 0.8f);
                        }
                    }.runTaskTimer(plugin, 1L, 1L);
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }

    /** A massive wall of water that carries enemies, then crashes down. */
    public static final class Tsunami extends AbilityBase {

        public Tsunami(AnomalySMP plugin) {
            super(plugin, AnomalyType.TIDAL, 2);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            Vector dir = caster.getLocation().getDirection().setY(0);
            if (dir.lengthSquared() < 1.0E-6) return false;
            final Vector forward = dir.normalize();
            final Vector side = new Vector(-forward.getZ(), 0, forward.getX());
            final double width = cfg("width", 14);
            final double height = cfg("height", 6);
            final double speed = cfg("speed", 0.55);
            final int travelTicks = (int) cfg("travel-ticks", 36);
            final double crashDamage = cfg("crash-damage", 8);
            final double carryDamage = cfg("carry-damage", 2);

            final Location pos = caster.getLocation().clone().add(forward.clone().multiply(3));
            pos.setDirection(forward);
            pos.setPitch(0);
            final int segments = (int) Math.ceil(width / 2.0);
            final List<BlockDisplay> wall = new ArrayList<>();
            final float segW = 2.05f;
            for (int i = 0; i < segments; i++) {
                double off = (i - (segments - 1) / 2.0) * 2.0;
                Location at = pos.clone().add(side.clone().multiply(off));
                BlockDisplay d = displays.block(at, Material.LIGHT_BLUE_STAINED_GLASS,
                        new Vector3f(segW, (float) height, 1.6f), new Vector3f(-segW / 2f, 0f, -0.8f));
                wall.add(d);
            }
            final double[] offsets = new double[segments];
            for (int i = 0; i < segments; i++) offsets[i] = (i - (segments - 1) / 2.0) * 2.0;

            fx.sound(pos, "entity.generic.splash", 2.0f, 0.5f);
            fx.sound(pos, "entity.dolphin.splash", 2.0f, 0.5f);
            fx.sound(pos, "ambient.underwater.enter", 2.0f, 0.5f);

            new BukkitRunnable() {
                int t = 0;
                final Map<UUID, LivingEntity> carried = new HashMap<>();
                final Set<UUID> immune = new HashSet<>();

                @Override
                public void run() {
                    t++;
                    pos.add(forward.clone().multiply(speed));
                    for (int i = 0; i < wall.size(); i++) {
                        BlockDisplay d = wall.get(i);
                        if (!d.isValid()) continue;
                        Location at = pos.clone().add(side.clone().multiply(offsets[i]));
                        at.setDirection(forward);
                        d.teleport(at);
                    }
                    // foam, curtains and spray
                    int cols = fx.n(18);
                    for (int i = 0; i < cols; i++) {
                        double k = -width / 2 + width * i / Math.max(1, cols - 1);
                        Location base = pos.clone().add(side.clone().multiply(k));
                        fx.dustPoint(base.clone().add(0, height + 0.1, 0), FOAM, 1.8f);
                        fx.particle(base.clone().add(forward.clone().multiply(0.9)).add(0, height * Math.random(), 0),
                                Particle.FALLING_WATER, 2, 0.2, 0.2, 0.2, 0);
                        if (i % 2 == 0) {
                            fx.particle(base.clone().add(0, height * 0.5 * Math.random(), 0), Particle.SPLASH, 3, 0.3, 0.5, 0.3, 0.2);
                        }
                        if (i % 5 == 0) fx.dustPoint(base.clone().add(0, Math.random() * height, 0), AQUA, 1.6f);
                    }
                    if (t % 6 == 0) fx.sound(pos, "entity.player.swim", 2.0f, 0.5f);

                    // capture + carry
                    for (LivingEntity e : targets.enemies(caster, pos.clone().add(0, height / 2, 0), width / 2 + 3)) {
                        Vector rel = targets.body(e).toVector().subtract(pos.toVector());
                        double along = rel.dot(forward);
                        double lateral = Math.abs(rel.dot(side));
                        double up = targets.body(e).getY() - pos.getY();
                        if (carried.containsKey(e.getUniqueId()) || immune.contains(e.getUniqueId())) continue;
                        if (along < -2.3 || along > 2.3 || lateral > width / 2 + 0.5 || up < -1.5 || up > height + 1) continue;
                        if (!cc.tryApply(e, "carry", (travelTicks - t) * 50L)) {
                            immune.add(e.getUniqueId());
                            continue;
                        }
                        carried.put(e.getUniqueId(), e);
                        damage.hit(caster, e, carryDamage, false);
                        fx.particle(targets.body(e), Particle.SPLASH, 30, 0.4, 0.6, 0.4, 0.3);
                        fx.sound(e.getLocation(), "entity.generic.splash", 1.5f, 0.7f);
                    }
                    for (LivingEntity e : carried.values()) {
                        if (!e.isValid() || e.isDead()) continue;
                        Vector v = forward.clone().multiply(speed * 1.05);
                        double up = targets.body(e).getY() - pos.getY();
                        v.setY(up < height * 0.5 ? 0.18 : 0.02);
                        e.setVelocity(v);
                        if (t % 3 == 0) fx.particle(targets.body(e), Particle.BUBBLE_POP, 4, 0.3, 0.5, 0.3, 0.05);
                    }

                    if (t >= travelTicks) {
                        cancel();
                        crash();
                    }
                }

                private void crash() {
                    fx.sound(pos, "entity.generic.explode", 1.5f, 1.4f);
                    fx.sound(pos, "entity.generic.splash", 2.5f, 0.5f);
                    fx.sound(pos, "entity.lightning_bolt.impact", 1.0f, 1.6f);
                    for (BlockDisplay d : wall) {
                        if (d.isValid()) {
                            displays.animate(d, new Transformation(new Vector3f(-segW / 2f, 0f, -0.8f), new Quaternionf(),
                                    new Vector3f(segW, 0.05f, 2.4f), new Quaternionf()), 6);
                            displays.removeLater(d, 9);
                        }
                    }
                    for (int i = 0; i < segments; i++) {
                        double k = offsets[i];
                        Location base = pos.clone().add(side.clone().multiply(k));
                        fx.particle(base.clone().add(0, height * 0.6, 0), Particle.FALLING_WATER, 40, 1.0, height * 0.5, 0.8, 0);
                        fx.particle(base.clone().add(0, 0.5, 0), Particle.SPLASH, 40, 1.0, 0.5, 0.8, 0.4);
                    }
                    new BukkitRunnable() {
                        int s = 0;

                        @Override
                        public void run() {
                            s++;
                            double r = 7.0 * s / 8.0;
                            fx.ring(pos, r, 70, 0.3, 0, p -> {
                                fx.dustPoint(p, FOAM, 1.6f);
                                fx.particle(p, Particle.SPLASH, 2, 0.2, 0.3, 0.2, 0.15);
                            });
                            if (s >= 8) cancel();
                        }
                    }.runTaskTimer(plugin, 1L, 1L);

                    for (LivingEntity e : carried.values()) {
                        if (!e.isValid() || e.isDead()) continue;
                        damage.hit(caster, e, crashDamage, false);
                        e.setVelocity(forward.clone().multiply(0.3).setY(-1.1));
                        e.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1, false, true, true));
                        fx.particle(targets.body(e), Particle.SPLASH, 60, 0.5, 0.8, 0.5, 0.4);
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }
}
