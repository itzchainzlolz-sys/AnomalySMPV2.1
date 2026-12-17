package com.anomalysmp.ability.impl;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.ability.AbilityBase;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.anomaly.Variant;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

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

    /** Charges for 2 seconds, then a massive fiery explosion. Heavy damage during the charge interrupts it. */
    public static final class Supernova extends AbilityBase {

        private static final class Charge {
            double taken = 0;
            boolean interrupted = false;
        }

        private final Map<UUID, Charge> charging = new HashMap<>();

        public Supernova(AnomalySMP plugin) {
            super(plugin, AnomalyType.NOVA, 2);
        }

        /** Damage hook: enough damage taken while charging fizzles the explosion. */
        public void onDamaged(Player victim, double finalDamage) {
            Charge c = charging.get(victim.getUniqueId());
            if (c == null) return;
            c.taken += finalDamage;
            if (c.taken >= cfg("interrupt-damage", 10)) {
                c.interrupted = true;
            }
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            if (charging.containsKey(caster.getUniqueId())) return false;
            final int chargeTicks = (int) cfg("charge-ticks", 40);
            final double radius = cfg("radius", 8);
            final double dmg = cfg("damage", 12);
            final double knock = cfg("knockback", 1.4);
            final int burnTicks = (int) cfg("burn-ticks", 100);
            final int slowAmp = (int) cfg("charge-slow-amplifier", 1);

            final Charge charge = new Charge();
            charging.put(caster.getUniqueId(), charge);
            caster.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, chargeTicks + 5, slowAmp, false, false, true));
            fx.sound(caster.getLocation(), "block.beacon.power_select", 1.5f, 0.5f);

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    t++;
                    if (!caster.isOnline() || caster.isDead()) {
                        charging.remove(caster.getUniqueId());
                        cancel();
                        return;
                    }
                    if (charge.interrupted) {
                        charging.remove(caster.getUniqueId());
                        cancel();
                        Location c = caster.getLocation().add(0, 2.8, 0);
                        fx.particle(c, Particle.SMOKE, 40, 0.6, 0.6, 0.6, 0.05);
                        fx.sound(c, "block.fire.extinguish", 1.5f, 0.6f);
                        caster.sendMessage(Component.text("Supernova interrupted!", NamedTextColor.RED));
                        return;
                    }
                    double progress = (double) t / chargeTicks;
                    Location base = caster.getLocation();
                    Location orb = base.clone().add(0, 2.8, 0);

                    // growing orb
                    double orbR = 0.4 + 1.4 * progress;
                    fx.sphere(orb, orbR, 28, p -> fx.dustPoint(p, progress > 0.7 ? WHITE_HOT : SUN, 1.6f));
                    fx.dust(orb, FIRE, 2.5f, 4, orbR * 0.4);
                    // inward streaks
                    for (int i = 0; i < fx.n(6); i++) {
                        double a = Math.random() * Math.PI * 2;
                        double e = Math.random() * Math.PI - Math.PI / 2;
                        Vector off = new Vector(Math.cos(a) * Math.cos(e), Math.sin(e), Math.sin(a) * Math.cos(e)).multiply(6);
                        Location from = orb.clone().add(off);
                        fx.directional(from, Particle.FLAME, off.clone().multiply(-1).normalize(), 0.5);
                    }
                    // ground telegraph: the blast radius, so enemies can run
                    if (t % 2 == 0) {
                        fx.dustRing(base, radius, 60, 0.15, RED, 1.2f);
                        fx.dustRing(base, radius * progress, 40, 0.15, FIRE, 1.0f);
                    }
                    if (t % 5 == 0) {
                        fx.sound(base, "block.fire.ambient", 1.0f, 0.6f + (float) progress);
                        fx.sound(base, "block.beacon.ambient", 1.0f, 0.5f + (float) progress);
                    }

                    if (t >= chargeTicks) {
                        charging.remove(caster.getUniqueId());
                        cancel();
                        explode(base);
                    }
                }

                private void explode(Location at) {
                    Location c = at.clone().add(0, 1, 0);
                    fx.sound(c, "entity.generic.explode", 3.0f, 0.5f);
                    fx.sound(c, "entity.dragon_fireball.explode", 3.0f, 0.6f);
                    fx.sound(c, "entity.firework_rocket.large_blast", 3.0f, 0.5f);
                    fx.particle(c, Particle.EXPLOSION_EMITTER, 1, 0, 0, 0, 0);
                    fx.particle(c, Particle.FLAME, 120, 1.5, 1.0, 1.5, 0.5);
                    fx.particle(c, Particle.LAVA, 40, 1.5, 0.5, 1.5, 0);
                    fx.particle(c, Particle.END_ROD, 60, 1.0, 1.0, 1.0, 0.8);

                    for (LivingEntity e : targets.enemies(caster, c, radius)) {
                        double d = targets.body(e).distance(c);
                        double scale = d <= radius * 0.5 ? 1.0 : 1.0 - 0.5 * (d - radius * 0.5) / (radius * 0.5);
                        damage.hit(caster, e, dmg * scale, false);
                        e.setFireTicks(Math.max(e.getFireTicks(), burnTicks));
                        e.setVelocity(awayFrom(at, e.getLocation()).multiply(knock * scale).setY(0.6));
                    }

                    new BukkitRunnable() {
                        int s = 0;

                        @Override
                        public void run() {
                            s++;
                            double r = radius * s / 10.0;
                            fx.sphere(c, r, 100, p -> {
                                fx.dustPoint(p, s % 2 == 0 ? FIRE : SUN, 1.8f);
                                if (Math.random() < 0.15) fx.particle(p, Particle.FLAME, 1, 0.05, 0.05, 0.05, 0.02);
                            });
                            fx.ring(at, r, 60, 0.2, 0, p -> fx.particle(p, Particle.FLAME, 1, 0.1, 0.2, 0.1, 0.05));
                            // light pillar
                            for (int h = 0; h < fx.n(12); h++) {
                                fx.particle(at.clone().add(0, h * 1.6, 0), Particle.END_ROD, 1, 0.15, 0.1, 0.15, 0.0);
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
