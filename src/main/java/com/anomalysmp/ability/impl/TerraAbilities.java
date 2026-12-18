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

    private static final org.bukkit.Color BROWN = org.bukkit.Color.fromRGB(150, 100, 50);

    private TerraAbilities() {}

    /** A giant hand of blocks rises into the sky and smashes the targeted enemy into the ground. */
    public static final class BedrockFist extends AbilityBase {

        private static final class Part {
            final BlockDisplay display;
            final Vector offset;

            Part(BlockDisplay display, Vector offset) {
                this.display = display;
                this.offset = offset;
            }
        }

        public BedrockFist(AnomalySMP plugin) {
            super(plugin, AnomalyType.TERRA, 1);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final double range = cfg("range", 25);
            final double radius = cfg("radius", 3.5);
            final double dmg = cfg("damage", 8);
            final double hover = cfg("hover-height", 10);
            final int rise = (int) cfg("rise-ticks", 14);
            final int slam = (int) cfg("slam-ticks", 5);
            final int hold = (int) cfg("hold-ticks", 18);
            final int pin = (int) cfg("pin-ticks", 30);

            // aim at an enemy; fall back to an enemy near the crosshair, then the spot itself
            LivingEntity victim = targets.rayEnemy(caster, range);
            Location spot;
            if (victim != null) {
                spot = victim.getLocation().clone();
            } else {
                Location aim = targets.aimPoint(caster, range);
                LivingEntity near = null;
                double best = Double.MAX_VALUE;
                for (LivingEntity e : targets.enemies(caster, aim, 5)) {
                    double d = e.getLocation().distanceSquared(aim);
                    if (d < best) {
                        best = d;
                        near = e;
                    }
                }
                victim = near;
                spot = near != null ? near.getLocation().clone() : aim.clone();
            }
            final LivingEntity locked = victim;
            final Location target = spot;

            // ---- build the hand (fist seen from above) -------------------------------------------------
            final List<Part> parts = new ArrayList<>();
            final Location top = target.clone().add(0, hover, 0);
            addPart(parts, top, Material.DEEPSLATE, 2.6f, 1.8f, 2.6f, 0, 0, 0);                  // fist
            addPart(parts, top, Material.POLISHED_DEEPSLATE, 2.2f, 0.6f, 2.2f, 0, 1.1f, 0);      // back of hand
            for (int i = 0; i < 4; i++) {                                                        // knuckles
                addPart(parts, top, Material.COBBLED_DEEPSLATE, 0.75f, 1.1f, 0.9f, -1.0f + i * 0.667f, -1.1f, 0.95f);
            }
            addPart(parts, top, Material.TUFF, 0.9f, 0.9f, 1.3f, 1.65f, -0.3f, 0.35f);          // thumb
            addPart(parts, top, Material.STONE, 1.7f, 16f, 1.7f, 0, 9.0f, -0.2f);                // forearm into the sky
            addPart(parts, top, Material.ANDESITE, 0.5f, 0.5f, 0.5f, -1.9f, 0.9f, -0.8f);        // floating chunks
            addPart(parts, top, Material.ANDESITE, 0.4f, 0.4f, 0.4f, 1.8f, 1.6f, -0.9f);
            addPart(parts, top, Material.TUFF, 0.45f, 0.45f, 0.45f, -1.5f, -0.8f, -1.5f);

            fx.sound(target, "block.deepslate.break", 2.0f, 0.5f);
            fx.sound(target, "entity.iron_golem.repair", 2.0f, 0.5f);
            fx.sound(caster.getLocation(), "block.stone.place", 1.5f, 0.5f);

            new BukkitRunnable() {
                int t = 0;
                boolean landed = false;

                @Override
                public void run() {
                    t++;
                    if (!caster.isOnline()) {
                        finish();
                        return;
                    }
                    // lock-on: follow the victim until the last few ticks of the rise
                    if (!landed && t <= rise - 4 && locked != null && locked.isValid() && !locked.isDead()
                            && locked.getWorld().equals(target.getWorld())) {
                        target.setX(locked.getLocation().getX());
                        target.setZ(locked.getLocation().getZ());
                        target.setY(locked.getLocation().getY());
                    }

                    double y;
                    if (t <= rise) {
                        y = hover + Math.sin(t * 0.5) * 0.25;
                        // ground telegraph that tightens as the hand gathers
                        if (t % 2 == 0) {
                            fx.dustRing(target, radius * (1.4 - 0.4 * t / rise), 30, 0.2, BROWN, 1.3f);
                            fx.particle(target.clone().add(0, 0.3, 0), Particle.BLOCK, 6, radius * 0.6, 0.1, radius * 0.6, 0.05,
                                    Material.DEEPSLATE.createBlockData());
                        }
                        if (t % 4 == 0) fx.sound(target, "block.stone.break", 1.2f, 0.5f);
                    } else if (t <= rise + slam) {
                        double f = (double) (t - rise) / slam;
                        y = hover + (1.0 - hover) * (f * f);       // accelerating fall
                        fx.particle(target.clone().add(0, y + 1, 0), Particle.BLOCK, 14, 1.2, 0.8, 1.2, 0.05,
                                Material.DEEPSLATE.createBlockData());
                    } else {
                        y = 1.0;
                        if (!landed) {
                            landed = true;
                            impact();
                        }
                    }
                    Location h = new Location(target.getWorld(), target.getX(), target.getY() + y, target.getZ());
                    for (Part part : parts) {
                        if (part.display.isValid()) part.display.teleport(h.clone().add(part.offset));
                    }
                    if (t >= rise + slam + hold) {
                        crumble();
                        finish();
                    }
                }

                private void impact() {
                    fx.sound(target, "entity.generic.explode", 2.5f, 0.6f);
                    fx.sound(target, "item.mace.smash_ground_heavy", 2.5f, 0.6f);
                    fx.sound(target, "block.anvil.land", 2.0f, 0.5f);
                    fx.particle(target.clone().add(0, 0.5, 0), Particle.EXPLOSION, 3, 1.0, 0.2, 1.0, 0);
                    fx.particle(target.clone().add(0, 0.5, 0), Particle.BLOCK, 160, 1.8, 0.5, 1.8, 0.4,
                            Material.DEEPSLATE.createBlockData());
                    fx.particle(target.clone().add(0, 0.3, 0), Particle.CLOUD, 40, 1.8, 0.2, 1.8, 0.15);

                    for (LivingEntity e : targets.enemies(caster, target.clone().add(0, 1, 0), radius + 1)) {
                        boolean main = e.equals(locked);
                        double d = e.getLocation().distance(target);
                        double scale = main ? 1.0 : Math.max(0.4, 1.0 - d / (radius + 1) * 0.6);
                        damage.hit(caster, e, dmg * scale, false);
                        e.setVelocity(new Vector(0, -0.8, 0));
                        if (cc.tryApply(e, "root", pin * 50L)) cc.root(e, pin);
                        fx.particle(targets.body(e), Particle.CRIT, 20, 0.4, 0.6, 0.4, 0.4);
                    }
                    // shockwave ring and cracks
                    new BukkitRunnable() {
                        int s = 0;

                        @Override
                        public void run() {
                            s++;
                            double r = (radius + 3) * s / 8.0;
                            fx.ring(target, r, 60, 0.2, 0, p -> fx.particle(p, Particle.BLOCK, 2, 0.2, 0.3, 0.2, 0.05,
                                    Material.DEEPSLATE.createBlockData()));
                            for (int spoke = 0; spoke < 8; spoke++) {
                                double a = spoke * Math.PI / 4;
                                fx.particle(target.clone().add(Math.cos(a) * r, 0.15, Math.sin(a) * r), Particle.SMOKE, 2,
                                        0.1, 0.05, 0.1, 0.01);
                            }
                            if (s >= 8) cancel();
                        }
                    }.runTaskTimer(plugin, 1L, 1L);
                }

                private void crumble() {
                    Location c = target.clone().add(0, 1.5, 0);
                    fx.sound(c, "block.stone.break", 2.0f, 0.6f);
                    fx.particle(c, Particle.BLOCK, 100, 1.5, 1.2, 1.5, 0.2, Material.STONE.createBlockData());
                }

                private void finish() {
                    cancel();
                    for (Part part : parts) {
                        if (part.display.isValid()) part.display.remove();
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }

        private void addPart(List<Part> parts, Location at, Material m, float sx, float sy, float sz,
                             float ox, float oy, float oz) {
            BlockDisplay d = displays.block(at, m, new Vector3f(sx, sy, sz), new Vector3f(-sx / 2f, -sy / 2f, -sz / 2f));
            parts.add(new Part(d, new Vector(ox, oy, oz)));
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
