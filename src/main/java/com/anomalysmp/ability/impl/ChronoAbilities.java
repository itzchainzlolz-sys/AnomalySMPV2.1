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
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

public final class ChronoAbilities {

    private static final Color GOLD = Color.fromRGB(255, 200, 60);
    private static final Color AMBER = Color.fromRGB(255, 160, 30);
    private static final Color BLUE = Color.fromRGB(70, 150, 255);
    private static final Color CYAN = Color.fromRGB(140, 220, 255);

    private static final PotionEffectType[] DEBUFFS = {
            PotionEffectType.SLOWNESS, PotionEffectType.MINING_FATIGUE, PotionEffectType.NAUSEA,
            PotionEffectType.BLINDNESS, PotionEffectType.HUNGER, PotionEffectType.WEAKNESS,
            PotionEffectType.POISON, PotionEffectType.WITHER, PotionEffectType.LEVITATION,
            PotionEffectType.DARKNESS, PotionEffectType.UNLUCK
    };

    private ChronoAbilities() {}

    /** Large clock-shaped field: slows enemies, hastens the caster and allies. */
    public static final class HourglassField extends AbilityBase {

        public HourglassField(AnomalySMP plugin) {
            super(plugin, AnomalyType.CHRONO, 1);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final Location center = caster.getLocation().clone();
            center.setPitch(0);
            final double radius = cfg("radius", 8);
            final int duration = (int) cfg("duration-ticks", 160);
            final int slowAmp = (int) cfg("slow-amplifier", 2);
            final int fatigueAmp = (int) cfg("fatigue-amplifier", 1);
            final int speedAmp = (int) cfg("speed-amplifier", 1);
            final int hasteAmp = (int) cfg("haste-amplifier", 1);

            Quaternionf flat = new Quaternionf().rotateX((float) Math.toRadians(-90));
            float diameter = (float) (radius * 2);
            final ItemDisplay face = displays.item(center.clone().add(0, 0.06, 0), new ItemStack(Material.CLOCK),
                    ItemDisplay.ItemDisplayTransform.NONE, new Vector3f(diameter, diameter, 0.02f), flat);

            fx.sound(center, "block.beacon.activate", 1.5f, 1.4f);
            fx.sound(center, "block.bell.resonate", 1.2f, 0.7f);

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    t++;
                    if (t > duration || !face.isValid()) {
                        cancel();
                        finish();
                        return;
                    }
                    double y = 0.2;
                    // outer gold rim, inner blue rim spinning the other way
                    fx.ring(center, radius, 56, y, 0, p -> fx.dustPoint(p, GOLD, 1.2f));
                    fx.ring(center, radius * 0.55, 36, y, -t * 0.08, p -> fx.dustPoint(p, BLUE, 1.0f));
                    // hour markers
                    if (t % 3 == 0) {
                        for (int h = 0; h < 12; h++) {
                            double a = h * Math.PI / 6;
                            double len = h % 3 == 0 ? 1.6 : 0.8;
                            for (double d = 0; d <= len; d += 0.4) {
                                double rr = radius - d;
                                fx.dustPoint(center.clone().add(Math.cos(a) * rr, y, Math.sin(a) * rr), AMBER, 1.0f);
                            }
                        }
                    }
                    // hands
                    double minuteAngle = t * (Math.PI * 2 / 80.0);
                    double hourAngle = t * (Math.PI * 2 / 960.0);
                    for (double d = 0.5; d <= radius * 0.8; d += 0.5) {
                        fx.dustPoint(center.clone().add(Math.cos(minuteAngle) * d, y + 0.05, Math.sin(minuteAngle) * d), CYAN, 1.1f);
                    }
                    for (double d = 0.5; d <= radius * 0.45; d += 0.5) {
                        fx.dustPoint(center.clone().add(Math.cos(hourAngle) * d, y + 0.05, Math.sin(hourAngle) * d), GOLD, 1.4f);
                    }
                    // sparkles
                    fx.particle(center.clone().add(0, 1.2, 0), Particle.ENCHANT, 6, radius * 0.5, 0.9, radius * 0.5, 0.4);
                    if (t % 20 == 0) {
                        fx.sound(center, "block.note_block.hat", 1.0f, 0.5f);
                    }

                    if (t % 10 == 0) {
                        for (LivingEntity e : targets.enemies(caster, center, radius)) {
                            if (targets.body(e).getY() - center.getY() > 6) continue;
                            e.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 30, slowAmp, false, true, true));
                            e.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 30, fatigueAmp, false, false, false));
                            fx.particle(targets.body(e), Particle.DUST, 4, 0.3, 0.5, 0.3, 0, new Particle.DustOptions(BLUE, 1.0f));
                        }
                        applyHaste(caster);
                        for (Player ally : targets.allies(caster, center, radius)) applyHaste(ally);
                    }
                }

                private void applyHaste(Player p) {
                    if (p.getWorld() != center.getWorld() || p.getLocation().distanceSquared(center) > radius * radius) return;
                    p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 30, speedAmp, false, true, true));
                    p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 30, hasteAmp, false, false, false));
                }

                private void finish() {
                    if (face.isValid()) face.remove();
                    fx.sound(center, "block.beacon.deactivate", 1.2f, 1.2f);
                    fx.ring(center, radius, 70, 0.3, 0, p -> fx.particle(p, Particle.END_ROD, 1, 0, 0.2, 0, 0.05));
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }

    /** Returns to where you were 4s ago, heals, cleanses debuffs, and shockwaves the spot you left. */
    public static final class TemporalRewind extends AbilityBase {

        public TemporalRewind(AnomalySMP plugin) {
            super(plugin, AnomalyType.CHRONO, 2);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final int wantTicks = (int) (cfg("rewind-seconds", 4) * 20);
            final int minTicks = (int) cfg("min-history-ticks", 20);
            final double heal = cfg("heal", 6);
            final double waveRadius = cfg("shockwave-radius", 6);
            final double waveDamage = cfg("shockwave-damage", 5);
            final double waveKnock = cfg("shockwave-knockback", 1.2);

            List<Location> samples = plugin.rewind().samples(caster);
            if (samples.size() < minTicks) {
                fail(caster, "Not enough temporal data yet - wait a moment after gaining Chrono.");
                return false;
            }
            int startIdx = Math.max(0, samples.size() - 1 - wantTicks);
            Location dest = null;
            int destIdx = -1;
            for (int i = startIdx; i < samples.size(); i++) {
                Location safe = safeSpot(samples.get(i));
                if (safe != null) {
                    dest = safe;
                    destIdx = i;
                    break;
                }
            }
            if (dest == null || !dest.getWorld().equals(caster.getWorld())) {
                fail(caster, "No safe point in your past to return to.");
                return false;
            }

            final Location from = caster.getLocation().clone();
            final Location to = dest;

            // trail of the rewound path
            for (int i = destIdx; i < samples.size(); i += 2) {
                Location p = samples.get(i).clone().add(0, 1.0, 0);
                fx.dustPoint(p, i % 4 == 0 ? GOLD : BLUE, 1.2f);
            }

            caster.teleport(to, PlayerTeleportEvent.TeleportCause.PLUGIN);
            caster.setVelocity(new Vector(0, 0, 0));
            caster.setFallDistance(0);
            heal(caster, heal);
            cleanse(caster);
            int armorFixed = plugin.rewind().restoreArmor(caster, wantTicks);
            if (armorFixed > 0) {
                caster.sendMessage(net.kyori.adventure.text.Component.text("Time rewinds your armor (" + armorFixed
                        + (armorFixed == 1 ? " piece" : " pieces") + " restored).", net.kyori.adventure.text.format.NamedTextColor.GOLD));
                fx.particle(caster.getLocation().add(0, 1, 0), Particle.ENCHANT, 30, 0.5, 0.9, 0.5, 0.6);
                fx.sound(caster.getLocation(), "block.anvil.use", 0.7f, 1.6f);
            }

            fx.sound(from, "block.respawn_anchor.deplete", 1.4f, 1.6f);
            fx.sound(to, "entity.enderman.teleport", 1.0f, 1.5f);
            fx.sound(to, "block.amethyst_block.chime", 1.5f, 0.6f);
            fx.particle(to.clone().add(0, 1, 0), Particle.REVERSE_PORTAL, 60, 0.4, 0.8, 0.4, 0.4);
            fx.particle(to.clone().add(0, 1, 0), Particle.ENCHANT, 40, 0.6, 1.0, 0.6, 0.8);

            // clock burst + shockwave at the spot being left
            Quaternionf flat = new Quaternionf().rotateX((float) Math.toRadians(-90));
            final ItemDisplay clock = displays.item(from.clone().add(0, 0.1, 0), new ItemStack(Material.CLOCK),
                    ItemDisplay.ItemDisplayTransform.NONE, new Vector3f(1f, 1f, 0.02f), flat);
            displays.animate(clock, new Transformation(new Vector3f(), flat,
                    new Vector3f((float) (waveRadius * 2), (float) (waveRadius * 2), 0.02f), new Quaternionf()), 8);
            displays.removeLater(clock, 12);

            for (LivingEntity e : targets.enemies(caster, from, waveRadius)) {
                damage.hit(caster, e, waveDamage, false);
                Vector out = awayFrom(from, e.getLocation()).multiply(waveKnock).setY(0.45);
                e.setVelocity(out);
            }
            new BukkitRunnable() {
                int s = 0;

                @Override
                public void run() {
                    s++;
                    double r = waveRadius * s / 8.0;
                    fx.ring(from, r, 60, 0.25, 0, p -> fx.dustPoint(p, s % 2 == 0 ? GOLD : CYAN, 1.3f));
                    fx.ring(from, r * 0.7, 40, 0.6, 0, p -> fx.dustPoint(p, BLUE, 1.0f));
                    if (s >= 8) cancel();
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }

        private void cleanse(Player p) {
            for (PotionEffectType t : DEBUFFS) {
                p.removePotionEffect(t);
            }
            p.setFireTicks(0);
            plugin.cc().unfreeze(p);   // a Frost Nova freeze counts as a debuff too
        }

        /** Returns a safe standing location at or just above the sample, or null. */
        private Location safeSpot(Location sample) {
            for (int dy = 0; dy <= 3; dy++) {
                Location l = sample.clone().add(0, dy, 0);
                Block feet = l.getBlock();
                Block head = feet.getRelative(0, 1, 0);
                Block below = feet.getRelative(0, -1, 0);
                if (!feet.isPassable() || !head.isPassable()) continue;
                if (feet.isLiquid() || head.isLiquid()) continue;
                Material bm = below.getType();
                if (bm == Material.LAVA || bm == Material.FIRE || bm == Material.MAGMA_BLOCK
                        || bm == Material.CAMPFIRE || bm == Material.SOUL_CAMPFIRE) continue;
                if (!l.getWorld().getWorldBorder().isInside(l)) continue;
                return l;
            }
            return null;
        }
    }
}
