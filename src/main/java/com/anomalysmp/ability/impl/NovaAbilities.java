package com.anomalysmp.ability.impl;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.ability.AbilityBase;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.anomaly.Variant;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.FluidCollisionMode;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class NovaAbilities {

    private static final Color SUN = Color.fromRGB(255, 210, 60);
    private static final Color FIRE = Color.fromRGB(255, 120, 20);
    private static final Color WHITE_HOT = Color.fromRGB(255, 245, 200);
    private static final Color RED = Color.fromRGB(230, 40, 20);

    private NovaAbilities() {}

    /** Bright burst of solar energy: blinds and scorches. */
    public static final class SolarFlare extends AbilityBase {

        public SolarFlare(AnomalySMP plugin) {
            super(plugin, AnomalyType.NOVA, 1);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final Location center = caster.getLocation().clone().add(0, 1, 0);
            final double radius = cfg("radius", 9);
            final double dmg = cfg("damage", 4);
            final int blindTicks = (int) cfg("blind-ticks", 60);
            final int burnTicks = (int) cfg("burn-ticks", 80);

            fx.sound(center, "entity.firework_rocket.large_blast", 2.0f, 0.6f);
            fx.sound(center, "item.firecharge.use", 1.5f, 0.5f);
            fx.sound(center, "entity.blaze.shoot", 1.5f, 0.6f);
            // white-hot flash around the caster (dense bright burst)
            fx.dust(center, WHITE_HOT, 4.0f, 30, 0.5);
            fx.particle(center, Particle.END_ROD, 60, 0.5, 0.5, 0.5, 0.6);
            fx.particle(center, Particle.FIREWORK, 40, 0.3, 0.3, 0.3, 0.5);

            for (LivingEntity e : targets.enemies(caster, center, radius)) {
                double dist = targets.body(e).distance(center);
                int blind = (int) (blindTicks * (1.0 - 0.5 * dist / radius));
                e.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, Math.max(20, blind), 0, false, false, true));
                e.setFireTicks(Math.max(e.getFireTicks(), burnTicks));
                damage.hit(caster, e, dmg, false);
                fx.particle(targets.body(e), Particle.FLAME, 20, 0.3, 0.6, 0.3, 0.05);
                fx.sound(e.getLocation(), "entity.player.hurt_on_fire", 1.0f, 1.0f);
            }

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    t++;
                    double r = radius * t / 8.0;
                    fx.sphere(center, r, 90, p -> {
                        fx.dustPoint(p, t % 2 == 0 ? SUN : FIRE, 1.5f);
                        if (Math.random() < 0.12) fx.particle(p, Particle.FLAME, 1, 0.05, 0.05, 0.05, 0.01);
                    });
                    if (t <= 3) {
                        for (int ray = 0; ray < 16; ray++) {
                            double a = ray * Math.PI / 8;
                            for (double d = 1; d <= radius; d += 0.8) {
                                fx.dustPoint(center.clone().add(Math.cos(a) * d, 0, Math.sin(a) * d), WHITE_HOT, 1.2f);
                            }
                        }
                    }
                    if (t >= 8) cancel();
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }

    /**
     * Rains fiery meteors from the sky over an area for ~5 seconds. Meteors are simulated, so they never destroy
     * blocks and can never hurt the caster or their allies (only enemies are ever hit).
     */
    public static final class MeteorShower extends AbilityBase {

        public MeteorShower(AnomalySMP plugin) {
            super(plugin, AnomalyType.NOVA, 2);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final Location center = targets.aimPoint(caster, cfg("range", 30));
            final double radius = cfg("radius", 9);
            final int duration = (int) cfg("duration-ticks", 100);
            final int interval = Math.max(1, (int) cfg("meteor-interval-ticks", 3));
            final int warning = (int) cfg("warning-ticks", 12);
            final double aimedFraction = cfg("aimed-fraction", 0.5);
            final int flight = (int) cfg("flight-ticks", 11);

            fx.sound(center, "entity.ghast.warn", 2.5f, 0.6f);
            fx.sound(caster.getLocation(), "block.beacon.power_select", 1.5f, 0.6f);

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    t++;
                    // ground telegraph so enemies can see where the sky is about to fall
                    if (t % 3 == 0) {
                        fx.dustRing(center, radius, 56, 0.2, RED, 1.3f);
                        fx.dustRing(center, radius * 0.55, 36, 0.2, FIRE, 1.1f);
                    }
                    if (t % 10 == 0) fx.sound(center, "block.fire.ambient", 2.0f, 0.5f);
                    fx.particle(center.clone().add(0, 8, 0), Particle.FLAME, 6, radius * 0.6, 2.0, radius * 0.6, 0.02);

                    if (t > warning && t <= duration && (t - warning) % interval == 0) {
                        launch(pickImpact());
                    }
                    if (t > duration + flight) cancel();
                }

                /** Half the meteors are aimed at enemies inside the zone, the rest fall at random. */
                private Location pickImpact() {
                    ThreadLocalRandom r = ThreadLocalRandom.current();
                    if (r.nextDouble() < aimedFraction) {
                        List<LivingEntity> in = targets.enemies(caster, center, radius);
                        if (!in.isEmpty()) {
                            LivingEntity e = in.get(r.nextInt(in.size()));
                            return e.getLocation().clone().add(r.nextDouble(-1.2, 1.2), 0, r.nextDouble(-1.2, 1.2));
                        }
                    }
                    double a = r.nextDouble() * Math.PI * 2;
                    double d = Math.sqrt(r.nextDouble()) * radius;
                    Location spot = center.clone().add(Math.cos(a) * d, 0, Math.sin(a) * d);
                    return ground(spot);
                }

                private Location ground(Location spot) {
                    RayTraceResult hit = spot.getWorld().rayTraceBlocks(spot.clone().add(0, 8, 0), new Vector(0, -1, 0), 20,
                            FluidCollisionMode.NEVER, true);
                    return hit != null && hit.getHitPosition() != null
                            ? hit.getHitPosition().toLocation(spot.getWorld()) : spot;
                }

                private void launch(Location impact) {
                    ThreadLocalRandom r = ThreadLocalRandom.current();
                    final double height = cfg("height", 26);
                    final Location start = impact.clone().add(r.nextDouble(-7, 7), height, r.nextDouble(-7, 7));
                    final ItemDisplay ball = displays.item(start, new ItemStack(Material.FIRE_CHARGE),
                            ItemDisplay.ItemDisplayTransform.NONE, new Vector3f(2.4f, 2.4f, 2.4f), new Quaternionf());
                    ball.setBillboard(Display.Billboard.CENTER);
                    fx.sound(start, "entity.ghast.shoot", 1.5f, 0.6f);

                    new BukkitRunnable() {
                        int f = 0;

                        @Override
                        public void run() {
                            f++;
                            double k = Math.min(1.0, (double) f / flight);
                            Location pos = start.clone().add(impact.clone().subtract(start).toVector().multiply(k));
                            if (ball.isValid()) ball.teleport(pos);
                            fx.particle(pos, Particle.FLAME, 10, 0.3, 0.3, 0.3, 0.03);
                            fx.particle(pos, Particle.LAVA, 1, 0.25, 0.25, 0.25, 0);
                            fx.particle(pos, Particle.SMOKE, 5, 0.3, 0.3, 0.3, 0.02);
                            fx.dust(pos, FIRE, 2.4f, 3, 0.3);
                            if (f >= flight) {
                                cancel();
                                if (ball.isValid()) ball.remove();
                                blast(impact);
                            }
                        }
                    }.runTaskTimer(plugin, 1L, 1L);
                }

                private void blast(Location impact) {
                    final double dmg = cfg("meteor-damage", 5);          // 5 = 2.5 hearts per meteor
                    final double blastRadius = cfg("blast-radius", 3.2);
                    final int burn = (int) cfg("burn-ticks", 60);
                    fx.sound(impact, "entity.generic.explode", 1.8f, 0.9f);
                    fx.particle(impact.clone().add(0, 0.5, 0), Particle.EXPLOSION, 2, 0.5, 0.3, 0.5, 0);
                    fx.particle(impact.clone().add(0, 0.5, 0), Particle.FLAME, 50, 1.0, 0.5, 1.0, 0.3);
                    fx.particle(impact.clone().add(0, 0.5, 0), Particle.LAVA, 12, 0.8, 0.3, 0.8, 0);
                    fx.sphere(impact.clone().add(0, 0.8, 0), blastRadius, 36, p -> fx.dustPoint(p, SUN, 1.5f));
                    // enemies() never contains the caster or their allies, so meteors can't hurt them
                    for (LivingEntity e : targets.enemies(caster, impact.clone().add(0, 0.8, 0), blastRadius)) {
                        damage.hit(caster, e, dmg, true);
                        e.setFireTicks(Math.max(e.getFireTicks(), burn));
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }
}
