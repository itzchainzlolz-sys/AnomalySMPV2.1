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
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** The healing anomaly. Allies are the caster's teammates and trusted players (/trust). */
public final class SeraphAbilities {

    private static final Color GOLD = Color.fromRGB(255, 225, 120);
    private static final Color LIGHT = Color.fromRGB(255, 250, 210);
    private static final Color GREEN = Color.fromRGB(150, 235, 130);
    private static final Color PINK = Color.fromRGB(255, 150, 190);

    private SeraphAbilities() {}

    /** A wave of holy light: heals you and nearby allies, grants Regeneration, cleanses poison/wither/fire. */
    public static final class RadiantRenewal extends AbilityBase {

        public RadiantRenewal(AnomalySMP plugin) {
            super(plugin, AnomalyType.SERAPH, 1);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final Location center = caster.getLocation().clone();
            final double radius = cfg("radius", 8);
            final double healSelf = cfg("heal-self", 8);
            final double healAlly = cfg("heal-ally", 6);
            final int regenTicks = (int) cfg("regen-ticks", 100);
            final int regenAmp = (int) cfg("regen-amplifier", 1);

            List<Player> group = new ArrayList<>();
            group.add(caster);
            group.addAll(targets.allies(caster, center.clone().add(0, 1, 0), radius));
            for (Player p : group) {
                heal(p, p.equals(caster) ? healSelf : healAlly);
                p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, regenTicks, regenAmp, false, true, true));
                p.removePotionEffect(PotionEffectType.POISON);
                p.removePotionEffect(PotionEffectType.WITHER);
                p.setFireTicks(0);
                Location b = p.getLocation().add(0, 1, 0);
                fx.particle(b, Particle.HEART, 6, 0.4, 0.6, 0.4, 0);
                fx.particle(b, Particle.HAPPY_VILLAGER, 12, 0.4, 0.7, 0.4, 0);
                fx.sphere(b, 0.9, 20, pt -> fx.dustPoint(pt, GOLD, 1.1f));
            }

            fx.sound(center, "block.amethyst_block.chime", 2.0f, 1.2f);
            fx.sound(center, "block.beacon.power_select", 1.5f, 1.5f);
            fx.sound(center, "entity.player.levelup", 1.0f, 1.4f);

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    t++;
                    double r = radius * t / 12.0;
                    fx.ring(center, r, 70, 0.2, 0, p -> fx.dustPoint(p, GOLD, 1.5f));
                    fx.ring(center, r * 0.75, 50, 0.7, t * 0.3, p -> fx.dustPoint(p, LIGHT, 1.2f));
                    fx.ring(center, r, 20, 0.4, 0, p -> fx.particle(p, Particle.END_ROD, 1, 0.05, 0.4, 0.05, 0.03));
                    // pillar of light on the caster
                    for (int h = 0; h < fx.n(10); h++) {
                        fx.particle(center.clone().add(0, h * 0.7, 0), Particle.END_ROD, 1, 0.15, 0.05, 0.15, 0.0);
                    }
                    if (t >= 12) cancel();
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }

    /** A blooming sanctuary: allies inside heal and take less damage, enemies inside are weakened and slowed. */
    public static final class BlossomSanctuary extends AbilityBase {

        private static final Material[] FLOWERS = {Material.POPPY, Material.DANDELION, Material.AZURE_BLUET,
                Material.ALLIUM, Material.CORNFLOWER, Material.LILY_OF_THE_VALLEY, Material.PINK_TULIP,
                Material.OXEYE_DAISY};

        public BlossomSanctuary(AnomalySMP plugin) {
            super(plugin, AnomalyType.SERAPH, 2);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final Location center = caster.getLocation().clone();
            final double radius = cfg("radius", 6);
            final int duration = (int) cfg("duration-ticks", 160);
            final int pulse = Math.max(1, (int) cfg("pulse-ticks", 20));
            final double healPulse = cfg("heal-per-pulse", 1.5);
            final int resistAmp = (int) cfg("resistance-amplifier", 0);
            final int weakAmp = (int) cfg("weakness-amplifier", 0);

            // flowers around the rim and in an inner ring
            final List<BlockDisplay> flowers = new ArrayList<>();
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI * 2 / 16 + rnd.nextDouble(-0.1, 0.1);
                double rr = i % 2 == 0 ? radius * 0.9 : radius * 0.5;
                Location at = center.clone().add(Math.cos(a) * rr, 0, Math.sin(a) * rr);
                float s = 0.9f + rnd.nextFloat() * 0.5f;
                flowers.add(displays.block(at, FLOWERS[i % FLOWERS.length], new Vector3f(s, s, s),
                        new Vector3f(-s / 2f, 0f, -s / 2f)));
            }

            fx.sound(center, "block.amethyst_cluster.place", 2.0f, 1.4f);
            fx.sound(center, "block.azalea_leaves.place", 2.0f, 0.8f);
            fx.sound(center, "block.beacon.activate", 1.5f, 1.6f);
            fx.particle(center.clone().add(0, 1, 0), Particle.HAPPY_VILLAGER, 60, radius * 0.5, 0.8, radius * 0.5, 0);

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    t++;
                    if (t > duration) {
                        cancel();
                        for (BlockDisplay d : flowers) if (d.isValid()) d.remove();
                        fx.particle(center.clone().add(0, 1, 0), Particle.HAPPY_VILLAGER, 40, radius * 0.5, 0.8, radius * 0.5, 0);
                        fx.sound(center, "block.beacon.deactivate", 1.5f, 1.6f);
                        return;
                    }
                    // rim, a soft dome, and rising light
                    if (t % 2 == 0) fx.dustRing(center, radius, 56, 0.15, GREEN, 1.2f);
                    if (t % 6 == 0) {
                        fx.sphere(center, radius, 50, p -> {
                            if (p.getY() >= center.getY()) fx.dustPoint(p, LIGHT, 1.0f);
                        });
                    }
                    fx.particle(center.clone().add(0, 0.3, 0), Particle.END_ROD, 2, radius * 0.6, 0.1, radius * 0.6, 0.03);
                    if (t % 4 == 0) fx.particle(center.clone().add(0, 1.2, 0), Particle.DUST, 3, radius * 0.5, 0.8, radius * 0.5, 0,
                            new Particle.DustOptions(PINK, 1.2f));

                    if (t % pulse == 0) {
                        List<Player> group = new ArrayList<>();
                        group.add(caster);
                        group.addAll(targets.allies(caster, center.clone().add(0, 1, 0), radius + 1));
                        for (Player p : group) {
                            if (!p.isOnline() || p.isDead() || !p.getWorld().equals(center.getWorld())
                                    || p.getLocation().distanceSquared(center) > radius * radius) continue;
                            heal(p, healPulse);
                            p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, pulse + 10, resistAmp, false, true, true));
                            fx.particle(p.getLocation().add(0, 1.8, 0), Particle.HEART, 1, 0.3, 0.1, 0.3, 0);
                        }
                        for (LivingEntity e : targets.enemies(caster, center.clone().add(0, 1, 0), radius)) {
                            e.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, pulse + 10, weakAmp, false, true, true));
                            e.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, pulse + 10, 0, false, true, true));
                            fx.particle(targets.body(e), Particle.SMOKE, 3, 0.3, 0.5, 0.3, 0.01);
                        }
                        fx.sound(center, "block.amethyst_block.chime", 0.8f, 1.0f + (float) Math.random() * 0.4f);
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }
}
