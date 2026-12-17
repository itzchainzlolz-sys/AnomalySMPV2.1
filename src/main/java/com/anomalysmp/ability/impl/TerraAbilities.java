package com.anomalysmp.ability.impl;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.ability.AbilityBase;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.anomaly.Variant;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class TerraAbilities {

    private TerraAbilities() {}

    /** Absorption + resistance, with orbiting stone and damage reflection. */
    public static final class BedrockAegis extends AbilityBase {

        private final Map<UUID, Long> active = new HashMap<>();
        private boolean reflecting = false;

        public BedrockAegis(AnomalySMP plugin) {
            super(plugin, AnomalyType.TERRA, 1);
        }

        public boolean isActive(Player p) {
            Long end = active.get(p.getUniqueId());
            if (end == null) return false;
            if (end < System.currentTimeMillis()) {
                active.remove(p.getUniqueId());
                return false;
            }
            return true;
        }

        /** Reflect part of incoming damage back at the attacker. Guarded against reflect loops. */
        public void reflect(Player victim, LivingEntity attacker, double finalDamage) {
            if (reflecting || !isActive(victim) || attacker.equals(victim)) return;
            double amount = Math.min(cfg("reflect-cap", 6), finalDamage * cfg("reflect-fraction", 0.3));
            if (amount <= 0.1) return;
            reflecting = true;
            try {
                damage.hit(victim, attacker, amount, false);
            } finally {
                reflecting = false;
            }
            Location c = targets.body(attacker);
            fx.particle(c, Particle.CRIT, 12, 0.3, 0.5, 0.3, 0.3);
            fx.particle(victim.getLocation().add(0, 1, 0), Particle.BLOCK, 12, 0.4, 0.6, 0.4, 0.1, Material.STONE.createBlockData());
            fx.sound(victim.getLocation(), "block.anvil.land", 0.6f, 1.6f);
            fx.sound(victim.getLocation(), "block.stone.hit", 1.0f, 0.6f);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final int duration = (int) cfg("duration-ticks", 160);
            final int absorptionAmp = (int) cfg("absorption-amplifier", 1);
            final int resistAmp = (int) cfg("resistance-amplifier", 1);
            active.put(caster.getUniqueId(), System.currentTimeMillis() + duration * 50L);
            caster.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, duration, absorptionAmp, false, true, true));
            caster.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, duration, resistAmp, false, true, true));

            fx.sound(caster.getLocation(), "block.anvil.place", 1.2f, 0.5f);
            fx.sound(caster.getLocation(), "block.deepslate.break", 1.5f, 0.6f);
            fx.particle(caster.getLocation().add(0, 1, 0), Particle.BLOCK, 60, 0.6, 0.9, 0.6, 0.1, Material.DEEPSLATE.createBlockData());

            final Material[] mats = {Material.STONE, Material.COBBLESTONE, Material.DEEPSLATE, Material.ANDESITE,
                    Material.POLISHED_DEEPSLATE, Material.COBBLED_DEEPSLATE};
            final List<BlockDisplay> rocks = new ArrayList<>();
            for (Material m : mats) {
                rocks.add(displays.block(caster.getLocation(), m, new Vector3f(0.45f, 0.45f, 0.45f),
                        new Vector3f(-0.225f, -0.225f, -0.225f)));
            }

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    t++;
                    boolean over = t > duration || !caster.isOnline() || caster.isDead() || !isActive(caster);
                    if (over) {
                        cancel();
                        Location c = caster.isOnline() ? caster.getLocation().add(0, 1, 0) : rocks.get(0).getLocation();
                        for (BlockDisplay d : rocks) if (d.isValid()) d.remove();
                        active.remove(caster.getUniqueId());
                        fx.particle(c, Particle.BLOCK, 50, 0.8, 0.8, 0.8, 0.25, Material.STONE.createBlockData());
                        fx.sound(c, "block.stone.break", 1.5f, 0.6f);
                        return;
                    }
                    Location base = caster.getLocation();
                    for (int i = 0; i < rocks.size(); i++) {
                        double a = t * 0.14 + i * (Math.PI * 2 / rocks.size());
                        double y = 1.0 + 0.45 * Math.sin(t * 0.09 + i);
                        rocks.get(i).teleport(base.clone().add(Math.cos(a) * 1.5, y, Math.sin(a) * 1.5));
                    }
                    if (t % 6 == 0) {
                        fx.particle(base.clone().add(0, 1, 0), Particle.BLOCK, 4, 0.35, 0.8, 0.35, 0.0, Material.STONE.createBlockData());
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }

    /** Launch high, slam down, shockwave with flying rocks. */
    public static final class CataclysmLeap extends AbilityBase {

        private static final class Rock {
            final BlockDisplay display;
            final Vector vel;
            final Location loc;

            Rock(BlockDisplay display, Vector vel, Location loc) {
                this.display = display;
                this.vel = vel;
                this.loc = loc;
            }
        }

        public CataclysmLeap(AnomalySMP plugin) {
            super(plugin, AnomalyType.TERRA, 2);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            if (caster.isInsideVehicle() || caster.isGliding()) {
                fail(caster, "You can't leap right now.");
                return false;
            }
            final double launch = cfg("launch-power", 1.25);
            final double forward = cfg("forward-power", 0.5);
            final double slamSpeed = cfg("slam-speed", 2.2);
            final double radius = cfg("radius", 8);
            final double dmg = cfg("damage", 7);
            final double knock = cfg("knockback", 1.2);

            Vector look = caster.getLocation().getDirection().setY(0);
            if (look.lengthSquared() > 1.0E-6) look.normalize().multiply(forward);
            caster.setVelocity(new Vector(look.getX(), launch, look.getZ()));
            plugin.noFall().grant(caster, 10000);

            Block under = caster.getLocation().subtract(0, 0.5, 0).getBlock();
            BlockData launchData = under.getType().isAir() ? Material.STONE.createBlockData() : under.getBlockData();
            fx.particle(caster.getLocation(), Particle.BLOCK, 60, 0.8, 0.2, 0.8, 0.2, launchData);
            fx.particle(caster.getLocation(), Particle.CLOUD, 20, 0.6, 0.1, 0.6, 0.1);
            fx.sound(caster.getLocation(), "entity.iron_golem.attack", 1.5f, 0.5f);
            fx.sound(caster.getLocation(), "block.stone.break", 1.5f, 0.5f);

            new BukkitRunnable() {
                int t = 0;
                int phase = 0;     // 0 ascend, 1 slam
                int slamTicks = 0;

                @Override
                public void run() {
                    t++;
                    if (!caster.isOnline() || caster.isDead() || t > 120) {
                        cancel();
                        return;
                    }
                    caster.setFallDistance(0);
                    Location l = caster.getLocation();
                    if (phase == 0) {
                        fx.particle(l, Particle.BLOCK, 6, 0.3, 0.2, 0.3, 0.05, launchData);
                        fx.particle(l, Particle.CLOUD, 2, 0.2, 0.1, 0.2, 0.02);
                        if ((t >= 6 && caster.getVelocity().getY() <= 0.05) || t >= 18) {
                            phase = 1;
                            fx.sound(l, "entity.ender_dragon.flap", 1.2f, 0.6f);
                        }
                    } else {
                        slamTicks++;
                        caster.setVelocity(new Vector(0, -slamSpeed, 0));
                        fx.particle(l.clone().add(0, 1, 0), Particle.BLOCK, 10, 0.3, 0.6, 0.3, 0.05, launchData);
                        fx.particle(l.clone().add(0, 1, 0), Particle.CRIT, 4, 0.3, 0.6, 0.3, 0.2);
                        if (slamTicks >= 3 && (caster.isOnGround() || l.clone().subtract(0, 0.3, 0).getBlock().getType().isSolid())) {
                            cancel();
                            impact(caster.getLocation());
                        } else if (slamTicks > 60) {
                            cancel();
                        }
                    }
                }

                private void impact(Location at) {
                    caster.setVelocity(new Vector(0, 0, 0));
                    caster.setFallDistance(0);
                    fx.sound(at, "entity.generic.explode", 2.0f, 0.6f);
                    fx.sound(at, "item.mace.smash_ground_heavy", 2.0f, 0.7f);
                    fx.sound(at, "block.deepslate.break", 2.0f, 0.5f);

                    List<Material> pool = new ArrayList<>();
                    for (int dx = -2; dx <= 2; dx++) {
                        for (int dz = -2; dz <= 2; dz++) {
                            Block b = at.getBlock().getRelative(dx, -1, dz);
                            Material m = b.getType();
                            if (m.isSolid() && m.isBlock() && m != Material.BEDROCK && b.getType().isOccluding()) pool.add(m);
                        }
                    }
                    if (pool.isEmpty()) pool.add(Material.STONE);
                    BlockData ground = pool.get(0).createBlockData();

                    fx.particle(at.clone().add(0, 0.3, 0), Particle.EXPLOSION, 2, 0.5, 0.2, 0.5, 0);
                    fx.particle(at.clone().add(0, 0.5, 0), Particle.BLOCK, 120, 1.5, 0.4, 1.5, 0.3, ground);

                    for (LivingEntity e : targets.enemies(caster, at, radius)) {
                        double d = e.getLocation().distance(at);
                        double scale = 1.0 - Math.min(0.5, d / radius * 0.5);
                        damage.hit(caster, e, dmg * scale, false);
                        Vector out = awayFrom(at, e.getLocation()).multiply(knock * scale).setY(0.6);
                        e.setVelocity(out);
                    }

                    // flying rocks (manual ballistics, no real falling blocks -> no griefing)
                    ThreadLocalRandom rnd = ThreadLocalRandom.current();
                    final List<Rock> rocks = new ArrayList<>();
                    int count = fx.n(10);
                    for (int i = 0; i < count; i++) {
                        Material m = pool.get(rnd.nextInt(pool.size()));
                        float s = 0.4f + rnd.nextFloat() * 0.35f;
                        Location start = at.clone().add(rnd.nextDouble() * 2 - 1, 0.5, rnd.nextDouble() * 2 - 1);
                        BlockDisplay d = displays.block(start, m, new Vector3f(s, s, s), new Vector3f(-s / 2, -s / 2, -s / 2));
                        double a = rnd.nextDouble() * Math.PI * 2;
                        double sp = 0.25 + rnd.nextDouble() * 0.35;
                        rocks.add(new Rock(d, new Vector(Math.cos(a) * sp, 0.55 + rnd.nextDouble() * 0.45, Math.sin(a) * sp), start));
                    }
                    final Set<Rock> done = new HashSet<>();
                    new BukkitRunnable() {
                        int s = 0;

                        @Override
                        public void run() {
                            s++;
                            for (Rock r : rocks) {
                                if (done.contains(r)) continue;
                                r.loc.add(r.vel);
                                r.vel.setY(r.vel.getY() - 0.08).multiply(0.98);
                                boolean landed = r.loc.getBlock().getType().isSolid() && s > 3;
                                if (landed || s > 30) {
                                    fx.particle(r.loc, Particle.BLOCK, 8, 0.2, 0.2, 0.2, 0.05, ground);
                                    r.display.remove();
                                    done.add(r);
                                } else {
                                    r.display.teleport(r.loc);
                                }
                            }
                            if (done.size() >= rocks.size() || s > 32) {
                                for (Rock r : rocks) if (r.display.isValid()) r.display.remove();
                                cancel();
                            }
                        }
                    }.runTaskTimer(plugin, 1L, 1L);

                    // radial cracks + expanding ring
                    new BukkitRunnable() {
                        int s = 0;

                        @Override
                        public void run() {
                            s++;
                            double r = radius * s / 10.0;
                            fx.ring(at, r, 70, 0.2, 0, p -> fx.particle(p, Particle.BLOCK, 3, 0.2, 0.3, 0.2, 0.05, ground));
                            for (int spoke = 0; spoke < 8; spoke++) {
                                double a = spoke * Math.PI / 4 + 0.2;
                                Location p = at.clone().add(Math.cos(a) * r, 0.15, Math.sin(a) * r);
                                fx.particle(p, Particle.SMOKE, 2, 0.1, 0.05, 0.1, 0.01);
                            }
                            if (s >= 10) cancel();
                        }
                    }.runTaskTimer(plugin, 1L, 1L);
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }
}
