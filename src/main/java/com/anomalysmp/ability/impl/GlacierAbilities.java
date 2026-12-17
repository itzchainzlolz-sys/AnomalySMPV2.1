package com.anomalysmp.ability.impl;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.ability.AbilityBase;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.anomaly.Variant;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class GlacierAbilities {

    private static final Color ICE = Color.fromRGB(170, 225, 255);
    private static final Color WHITE = Color.fromRGB(240, 250, 255);
    private static final Color DEEP = Color.fromRGB(60, 130, 230);

    private GlacierAbilities() {}

    /** Expanding ice ring that damages and freezes. */
    public static final class FrostNova extends AbilityBase {

        public FrostNova(AnomalySMP plugin) {
            super(plugin, AnomalyType.GLACIER, 1);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final Location center = caster.getLocation().clone();
            final double maxRadius = cfg("radius", 10);
            final int expandTicks = (int) cfg("expand-ticks", 14);
            final double dmg = cfg("damage", 5);
            final int freezeTicks = (int) cfg("freeze-ticks", 50);

            fx.sound(center, "block.glass.break", 1.5f, 0.5f);
            fx.sound(center, "entity.player.hurt_freeze", 1.5f, 0.6f);
            fx.sound(center, "block.powder_snow.break", 1.5f, 0.7f);
            fx.particle(center.clone().add(0, 1, 0), Particle.SNOWFLAKE, 60, 0.6, 0.8, 0.6, 0.15);

            new BukkitRunnable() {
                int t = 0;
                final Set<UUID> hit = new HashSet<>();

                @Override
                public void run() {
                    t++;
                    double r = 1.0 + (maxRadius - 1.0) * t / expandTicks;
                    fx.ring(center, r, 80, 0.15, 0, p -> {
                        fx.particle(p, Particle.SNOWFLAKE, 1, 0.05, 0.3, 0.05, 0.02);
                        fx.dustPoint(p, ICE, 1.4f);
                    });
                    fx.ring(center, r, 30, 0.1, t * 0.2,
                            p -> fx.particle(p, Particle.BLOCK, 3, 0.15, 0.4, 0.15, 0.05, Material.BLUE_ICE.createBlockData()));
                    fx.ring(center, r - 0.6, 40, 0.5, 0, p -> fx.dustPoint(p, WHITE, 1.0f));

                    for (LivingEntity e : targets.enemies(caster, center.clone().add(0, 1, 0), r + 1.5)) {
                        if (hit.contains(e.getUniqueId())) continue;
                        double flat = Math.hypot(e.getLocation().getX() - center.getX(), e.getLocation().getZ() - center.getZ());
                        if (flat > r + 1.2 || flat < r - 1.8) continue;
                        if (Math.abs(e.getLocation().getY() - center.getY()) > 3.5) continue;
                        hit.add(e.getUniqueId());
                        damage.hit(caster, e, dmg, false);
                        freeze(e);
                    }
                    if (t >= expandTicks) cancel();
                }

                private void freeze(LivingEntity e) {
                    fx.sound(e.getLocation(), "block.glass.place", 1.0f, 0.5f);
                    e.setFreezeTicks(e.getMaxFreezeTicks());
                    if (!cc.tryApply(e, "freeze", freezeTicks * 50L)) return;
                    cc.freeze(e, freezeTicks);
                    Location base = e.getLocation();
                    BlockDisplay cage = displays.block(base, Material.ICE, new Vector3f(1.4f, 2.3f, 1.4f),
                            new Vector3f(-0.7f, -0.1f, -0.7f));
                    displays.removeLater(cage, freezeTicks);
                    fx.particle(base.clone().add(0, 1, 0), Particle.BLOCK, 30, 0.4, 0.8, 0.4, 0.1, Material.ICE.createBlockData());
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }

    /** A line of massive ice spikes erupting through the ground, damaging and rooting. */
    public static final class GlacialImpale extends AbilityBase {

        public GlacialImpale(AnomalySMP plugin) {
            super(plugin, AnomalyType.GLACIER, 2);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            Vector dir = caster.getLocation().getDirection().setY(0);
            if (dir.lengthSquared() < 1.0E-6) return false;
            final Vector forward = dir.normalize();
            final Location origin = caster.getLocation().clone();
            final int spikes = (int) cfg("spikes", 9);
            final double spacing = cfg("spacing", 1.6);
            final double dmg = cfg("damage", 6);
            final int rootTicks = (int) cfg("root-ticks", 40);
            final double hitRadius = cfg("hit-radius", 1.8);
            final int life = (int) cfg("spike-life-ticks", 60);

            fx.sound(origin, "block.glass.break", 1.2f, 0.4f);
            fx.sound(origin, "entity.zombie_villager.converted", 0.6f, 0.5f);

            new BukkitRunnable() {
                int i = 0;
                final Set<UUID> hit = new HashSet<>();

                @Override
                public void run() {
                    if (i >= spikes || !caster.isOnline()) {
                        cancel();
                        return;
                    }
                    Location p = origin.clone().add(forward.clone().multiply(2.0 + i * spacing));
                    Location ground = findGround(p);
                    if (ground != null) spike(ground, i);
                    i++;
                }

                private Location findGround(Location p) {
                    Location top = p.clone().add(0, 3, 0);
                    RayTraceResult r = p.getWorld().rayTraceBlocks(top, new Vector(0, -1, 0), 8,
                            FluidCollisionMode.NEVER, true);
                    if (r == null || r.getHitPosition() == null) return null;
                    return r.getHitPosition().toLocation(p.getWorld());
                }

                private void spike(Location ground, int idx) {
                    final double[] widths = {1.7, 1.3, 0.9, 0.55, 0.25};
                    final Material[] mats = {Material.BLUE_ICE, Material.PACKED_ICE, Material.PACKED_ICE, Material.ICE, Material.ICE};
                    List<BlockDisplay> parts = new ArrayList<>();
                    for (int layer = 0; layer < widths.length; layer++) {
                        float w = (float) widths[layer];
                        Location at = ground.clone();
                        BlockDisplay d = displays.block(at, mats[layer], new Vector3f(w, 0.01f, w),
                                new Vector3f(-w / 2f, layer, -w / 2f));
                        displays.animate(d, new Transformation(new Vector3f(-w / 2f, layer, -w / 2f), new Quaternionf(),
                                new Vector3f(w, 1.05f, w), new Quaternionf()), 4);
                        parts.add(d);
                    }
                    fx.particle(ground, Particle.BLOCK, 40, 0.8, 0.3, 0.8, 0.15, Material.PACKED_ICE.createBlockData());
                    fx.particle(ground.clone().add(0, 1, 0), Particle.SNOWFLAKE, 25, 0.6, 1.0, 0.6, 0.08);
                    fx.sound(ground, "block.glass.break", 1.0f, 0.5f + idx * 0.05f);
                    fx.sound(ground, "entity.player.hurt_freeze", 0.8f, 0.7f);

                    for (LivingEntity e : targets.enemies(caster, ground.clone().add(0, 2, 0), hitRadius + 3)) {
                        if (hit.contains(e.getUniqueId())) continue;
                        double flat = Math.hypot(e.getLocation().getX() - ground.getX(), e.getLocation().getZ() - ground.getZ());
                        double dy = e.getLocation().getY() - ground.getY();
                        if (flat > hitRadius || dy < -1.5 || dy > 5) continue;
                        hit.add(e.getUniqueId());
                        damage.hit(caster, e, dmg, false);
                        e.setVelocity(new Vector(0, 0.7, 0));
                        e.setFreezeTicks(e.getMaxFreezeTicks());
                        if (cc.tryApply(e, "root", rootTicks * 50L)) {
                            cc.root(e, rootTicks);
                        }
                    }

                    Bukkit_runLater(() -> {
                        fx.particle(ground.clone().add(0, 1.5, 0), Particle.BLOCK, 60, 0.7, 1.2, 0.7, 0.2, Material.ICE.createBlockData());
                        fx.sound(ground, "block.glass.break", 1.0f, 1.2f);
                        for (BlockDisplay d : parts) if (d.isValid()) d.remove();
                    }, life);
                }

                private void Bukkit_runLater(Runnable r, long ticks) {
                    org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, r, ticks);
                }
            }.runTaskTimer(plugin, 1L, 2L);
            return true;
        }
    }
}
