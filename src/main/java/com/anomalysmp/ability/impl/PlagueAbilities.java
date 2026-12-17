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
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class PlagueAbilities {

    private static final Color TOXIC = Color.fromRGB(90, 200, 40);
    private static final Color OLIVE = Color.fromRGB(60, 110, 20);
    private static final Color SICK = Color.fromRGB(170, 230, 60);

    private PlagueAbilities() {}

    /** Toxic cloud that follows the caster, damages enemies over time and heals the owner. */
    public static final class Miasma extends AbilityBase {

        public Miasma(AnomalySMP plugin) {
            super(plugin, AnomalyType.PLAGUE, 1);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final double radius = cfg("radius", 5);
            final int duration = (int) cfg("duration-ticks", 160);
            final int interval = (int) cfg("damage-interval-ticks", 20);
            final double dmg = cfg("damage", 1.5);
            final double healBase = cfg("heal-base", 0.5);
            final double healPerEnemy = cfg("heal-per-enemy", 1.0);
            final double healCap = cfg("heal-cap", 4);

            fx.sound(caster.getLocation(), "entity.witch.drink", 1.2f, 0.5f);
            fx.sound(caster.getLocation(), "entity.slime.squish", 1.5f, 0.5f);

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    t++;
                    if (t > duration || !caster.isOnline() || caster.isDead()) {
                        cancel();
                        if (caster.isOnline()) {
                            fx.particle(caster.getLocation().add(0, 1, 0), Particle.SNEEZE, 40, radius * 0.5, 0.8, radius * 0.5, 0.05);
                        }
                        return;
                    }
                    Location c = caster.getLocation();
                    ThreadLocalRandom rnd = ThreadLocalRandom.current();
                    int blobs = fx.n(14);
                    for (int i = 0; i < blobs; i++) {
                        double a = rnd.nextDouble() * Math.PI * 2;
                        double r = Math.sqrt(rnd.nextDouble()) * radius;
                        Location p = c.clone().add(Math.cos(a) * r, rnd.nextDouble() * 2.4, Math.sin(a) * r);
                        fx.dust(p, i % 3 == 0 ? OLIVE : TOXIC, 2.4f, 1, 0.1);
                    }
                    fx.particle(c.clone().add(0, 0.8, 0), Particle.SNEEZE, 2, radius * 0.6, 0.5, radius * 0.6, 0.01);
                    fx.particle(c.clone().add(0, 1.5, 0), Particle.SMOKE, 3, radius * 0.5, 0.8, radius * 0.5, 0.005);
                    if (t % 4 == 0) fx.dustRing(c, radius, 40, 0.2, TOXIC, 1.0f);
                    if (t % 30 == 0) fx.sound(c, "block.bubble_column.upwards_ambient", 0.8f, 0.5f);

                    if (t % interval == 0) {
                        List<LivingEntity> victims = targets.enemies(caster, c.clone().add(0, 1, 0), radius);
                        int count = 0;
                        for (LivingEntity e : victims) {
                            if (damage.hit(caster, e, dmg, false)) {
                                count++;
                                fx.dust(targets.body(e), SICK, 1.6f, 8, 0.4);
                                fx.particle(targets.body(e), Particle.HAPPY_VILLAGER, 4, 0.4, 0.6, 0.4, 0.0);
                            }
                        }
                        double heal = Math.min(healCap, healBase + healPerEnemy * count);
                        if (heal > 0) {
                            heal(caster, heal);
                            fx.particle(caster.getLocation().add(0, 1.8, 0), Particle.HEART, 2, 0.3, 0.2, 0.3, 0);
                        }
                        fx.sound(c, "entity.player.breath", 0.8f, 0.5f);
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }

    /** Infects an enemy; the infection spreads to nearby targets and bursts. Cleansed by water or milk. */
    public static final class Contagion extends AbilityBase {

        private static final class Outbreak {
            final Player caster;
            final Map<UUID, LivingEntity> infected = new HashMap<>();
            final Map<UUID, Integer> wet = new HashMap<>();

            Outbreak(Player caster) {
                this.caster = caster;
            }
        }

        private final Map<UUID, Outbreak> byVictim = new HashMap<>();

        public Contagion(AnomalySMP plugin) {
            super(plugin, AnomalyType.PLAGUE, 2);
        }

        /** Called when a player drinks milk. */
        public void cleanse(LivingEntity e) {
            Outbreak o = byVictim.remove(e.getUniqueId());
            if (o == null) return;
            o.infected.remove(e.getUniqueId());
            fx.particle(targets.body(e), Particle.CLOUD, 25, 0.4, 0.6, 0.4, 0.05);
            fx.sound(e.getLocation(), "entity.generic.extinguish_fire", 1.0f, 1.2f);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final double range = cfg("range", 25);
            final int burstTicks = (int) cfg("burst-ticks", 120);
            final double tickDmg = cfg("tick-damage", 1.0);
            final double burstDmg = cfg("burst-damage", 5);
            final double burstRadius = cfg("burst-radius", 3.5);
            final double spreadRadius = cfg("spread-radius", 4);
            final int maxInfected = (int) cfg("max-infected", 6);
            final int waterCleanseTicks = (int) cfg("water-cleanse-ticks", 10);

            LivingEntity first = targets.rayEnemy(caster, range);
            if (first == null) {
                fail(caster, "No target in sight.");
                return false;
            }
            if (byVictim.containsKey(first.getUniqueId())) {
                fail(caster, "That target is already infected.");
                return false;
            }

            final Outbreak outbreak = new Outbreak(caster);
            infect(outbreak, first);
            fx.sound(caster.getLocation(), "entity.wither.shoot", 1.0f, 0.5f);
            // projectile streak
            fx.line(caster.getEyeLocation(), targets.body(first), 0.35, p -> {
                fx.dustPoint(p, TOXIC, 1.6f);
                fx.particle(p, Particle.HAPPY_VILLAGER, 1, 0.05, 0.05, 0.05, 0);
            });
            fx.sound(first.getLocation(), "entity.slime.attack", 1.5f, 0.5f);

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    t++;
                    Iterator<Map.Entry<UUID, LivingEntity>> it = outbreak.infected.entrySet().iterator();
                    List<LivingEntity> newlyInfected = new ArrayList<>();
                    while (it.hasNext()) {
                        LivingEntity e = it.next().getValue();
                        if (!e.isValid() || e.isDead()) {
                            byVictim.remove(e.getUniqueId());
                            it.remove();
                            continue;
                        }
                        if (e.isInWater()) {
                            int w = outbreak.wet.merge(e.getUniqueId(), 1, Integer::sum);
                            if (w >= waterCleanseTicks) {
                                byVictim.remove(e.getUniqueId());
                                it.remove();
                                fx.particle(targets.body(e), Particle.CLOUD, 25, 0.4, 0.6, 0.4, 0.05);
                                fx.sound(e.getLocation(), "entity.generic.extinguish_fire", 1.0f, 1.2f);
                                continue;
                            }
                        }
                        // sickly helix around the carrier
                        double a = t * 0.45;
                        for (int k = 0; k < 2; k++) {
                            double ang = a + k * Math.PI;
                            double h = (t * 0.07 + k) % 2.0;
                            Location p = e.getLocation().add(Math.cos(ang) * 0.7, h, Math.sin(ang) * 0.7);
                            fx.dustPoint(p, TOXIC, 1.3f);
                        }
                        if (t % 6 == 0) fx.particle(targets.body(e), Particle.SNEEZE, 1, 0.3, 0.4, 0.3, 0.01);

                        if (t % 20 == 0) {
                            damage.hit(caster, e, tickDmg, false);
                            fx.particle(targets.body(e), Particle.HAPPY_VILLAGER, 5, 0.4, 0.6, 0.4, 0);
                            for (LivingEntity near : targets.enemies(caster, targets.body(e), spreadRadius)) {
                                if (byVictim.containsKey(near.getUniqueId()) || newlyInfected.contains(near)) continue;
                                if (outbreak.infected.size() + newlyInfected.size() >= maxInfected) break;
                                newlyInfected.add(near);
                                fx.line(targets.body(e), targets.body(near), 0.4, p -> fx.dustPoint(p, SICK, 1.2f));
                                fx.sound(near.getLocation(), "entity.slime.squish", 1.0f, 0.7f);
                            }
                        }
                    }
                    for (LivingEntity e : newlyInfected) infect(outbreak, e);

                    if (outbreak.infected.isEmpty()) {
                        cancel();
                        return;
                    }
                    if (t >= burstTicks) {
                        cancel();
                        burst();
                    }
                }

                private void burst() {
                    List<LivingEntity> carriers = new ArrayList<>(outbreak.infected.values());
                    for (LivingEntity e : carriers) byVictim.remove(e.getUniqueId());
                    outbreak.infected.clear();
                    for (LivingEntity e : carriers) {
                        if (!e.isValid() || e.isDead()) continue;
                        Location c = targets.body(e);
                        fx.sound(c, "entity.generic.explode", 1.2f, 1.4f);
                        fx.sound(c, "entity.slime.death", 1.5f, 0.5f);
                        fx.sphere(c, burstRadius, 50, p -> fx.dustPoint(p, TOXIC, 1.8f));
                        fx.particle(c, Particle.SNEEZE, 30, 1.0, 1.0, 1.0, 0.1);
                        fx.particle(c, Particle.EXPLOSION, 1, 0, 0, 0, 0);
                        damage.hit(caster, e, burstDmg, false);
                        for (LivingEntity near : targets.enemies(caster, c, burstRadius)) {
                            if (near.equals(e)) continue;
                            damage.hit(caster, near, burstDmg * 0.4, true);
                        }
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }

        private void infect(Outbreak o, LivingEntity e) {
            o.infected.put(e.getUniqueId(), e);
            byVictim.put(e.getUniqueId(), o);
            fx.particle(targets.body(e), Particle.HAPPY_VILLAGER, 15, 0.5, 0.8, 0.5, 0);
            if (e instanceof Player p) {
                p.sendMessage(Component.text("You are infected! Water or milk cleanses it.", NamedTextColor.GREEN));
            }
        }
    }
}
