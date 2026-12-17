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
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class PhantasmAbilities {

    private static final Color GHOST = Color.fromRGB(200, 230, 255);
    private static final Color SPECTRAL = Color.fromRGB(120, 200, 230);
    private static final Color DARK = Color.fromRGB(60, 60, 110);

    private PhantasmAbilities() {}

    /** Invisible + fast; the next melee hit becomes an ambush. */
    public static final class WraithVeil extends AbilityBase {

        private static final EquipmentSlot[] GEAR = {EquipmentSlot.HAND, EquipmentSlot.OFF_HAND,
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

        private final Map<UUID, Long> veilEnd = new HashMap<>();

        public WraithVeil(AnomalySMP plugin) {
            super(plugin, AnomalyType.PHANTASM, 1);
        }

        /** Tells every nearby client the caster wears and holds nothing (the real inventory is untouched). */
        private void hideGear(Player caster) {
            ItemStack air = new ItemStack(Material.AIR);
            for (Player viewer : caster.getWorld().getPlayers()) {
                if (viewer.equals(caster) || viewer.getLocation().distanceSquared(caster.getLocation()) > 96 * 96) continue;
                for (EquipmentSlot s : GEAR) viewer.sendEquipmentChange(caster, s, air);
            }
        }

        /** Sends the real equipment back to every nearby client. */
        private void showGear(Player caster) {
            for (Player viewer : caster.getWorld().getPlayers()) {
                if (viewer.equals(caster) || viewer.getLocation().distanceSquared(caster.getLocation()) > 96 * 96) continue;
                for (EquipmentSlot s : GEAR) {
                    ItemStack real = caster.getInventory().getItem(s);
                    viewer.sendEquipmentChange(caster, s, real == null ? new ItemStack(Material.AIR) : real);
                }
            }
        }

        public boolean isVeiled(Player p) {
            Long end = veilEnd.get(p.getUniqueId());
            if (end == null) return false;
            if (end < System.currentTimeMillis()) {
                veilEnd.remove(p.getUniqueId());
                return false;
            }
            return true;
        }

        /** Called from the damage hook for melee hits. Returns the bonus damage to add (0 if not veiled). */
        public double consumeAmbush(Player attacker, LivingEntity victim) {
            if (!isVeiled(attacker)) return 0;
            veilEnd.remove(attacker.getUniqueId());
            attacker.removePotionEffect(PotionEffectType.INVISIBILITY);
            showGear(attacker);
            Location c = targets.body(victim);
            fx.particle(c, Particle.SONIC_BOOM, 1, 0, 0, 0, 0);
            fx.particle(c, Particle.SOUL, 25, 0.4, 0.6, 0.4, 0.1);
            fx.particle(c, Particle.SWEEP_ATTACK, 3, 0.4, 0.4, 0.4, 0);
            fx.sound(c, "entity.phantom.bite", 1.5f, 0.6f);
            fx.sound(c, "entity.player.attack.crit", 1.2f, 0.7f);
            fx.sound(c, "block.sculk_shrieker.shriek", 0.6f, 1.5f);
            victim.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, (int) cfg("blind-ticks", 40), 0, false, false, false));
            return cfg("ambush-bonus-damage", 7);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final int duration = (int) cfg("duration-ticks", 160);
            final int speedAmp = (int) cfg("speed-amplifier", 1);
            veilEnd.put(caster.getUniqueId(), System.currentTimeMillis() + duration * 50L);
            caster.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, duration, 0, false, false, true));
            caster.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, duration, speedAmp, false, false, true));

            fx.sound(caster.getLocation(), "entity.phantom.flap", 1.5f, 0.5f);
            fx.sound(caster.getLocation(), "entity.vex.charge", 1.0f, 0.6f);
            fx.particle(caster.getLocation().add(0, 1, 0), Particle.SOUL, 40, 0.4, 0.8, 0.4, 0.08);
            fx.sphere(caster.getLocation().add(0, 1, 0), 1.2, 40, p -> fx.dustPoint(p, GHOST, 1.2f));

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    t++;
                    if (!caster.isOnline() || caster.isDead() || !isVeiled(caster) || t > duration) {
                        cancel();
                        veilEnd.remove(caster.getUniqueId());
                        if (caster.isOnline()) {
                            showGear(caster);
                            caster.removePotionEffect(PotionEffectType.INVISIBILITY);
                            fx.particle(caster.getLocation().add(0, 1, 0), Particle.SOUL, 20, 0.4, 0.8, 0.4, 0.05);
                        }
                        return;
                    }
                    // true invisibility: hide armor + both hands from everyone else (re-sent often because the
                    // server re-sends the real gear whenever it changes or a new viewer arrives)
                    if (t == 1 || t % 2 == 0) hideGear(caster);
                    // counterplay: only a sprinting wraith leaves a faint trail (set sprint-trail to 0 to remove it)
                    if (t % 2 == 0 && cfg("sprint-trail", 1) > 0 && caster.isSprinting()) {
                        Location p = caster.getLocation().add(0, 0.9, 0);
                        fx.dust(p, GHOST, 1.0f, 2, 0.25);
                        fx.particle(p, Particle.SOUL, 1, 0.2, 0.4, 0.2, 0.01);
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }

    /** Dashes forward through enemies, damaging everyone in the path. */
    public static final class RiftStep extends AbilityBase {

        public RiftStep(AnomalySMP plugin) {
            super(plugin, AnomalyType.PHANTASM, 2);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            if (caster.isInsideVehicle()) {
                fail(caster, "You can't dash while riding.");
                return false;
            }
            final double distance = cfg("distance", 9);
            final double dmg = cfg("damage", 6);
            final double width = cfg("path-width", 1.5);

            final Location start = caster.getLocation().clone();
            Vector dir = start.getDirection();
            dir.setY(Math.max(-0.3, Math.min(0.3, dir.getY())));
            dir.normalize();

            double allowed = distance;
            for (double yOff : new double[]{0.3, 1.0, 1.7}) {
                Location from = start.clone().add(0, yOff, 0);
                RayTraceResult r = start.getWorld().rayTraceBlocks(from, dir, distance, FluidCollisionMode.NEVER, true);
                if (r != null && r.getHitPosition() != null) {
                    allowed = Math.min(allowed, r.getHitPosition().distance(from.toVector()) - 0.7);
                }
            }
            Location dest = null;
            for (double d = allowed; d >= 1.5; d -= 0.5) {
                Location cand = start.clone().add(dir.clone().multiply(d));
                if (standable(cand)) {
                    dest = cand;
                    break;
                }
            }
            if (dest == null) {
                fail(caster, "Something blocks your path.");
                return false;
            }

            // damage everything along the segment
            final Location end = dest;
            Set<UUID> hit = new HashSet<>();
            Location mid = start.clone().add(end.clone().subtract(start).toVector().multiply(0.5));
            double reach = start.distance(end) / 2 + width + 1;
            for (Entity e : start.getWorld().getNearbyEntities(mid, reach, 4, reach)) {
                if (!targets.isEnemy(caster, e)) continue;
                LivingEntity le = (LivingEntity) e;
                if (segmentDistance(start.toVector(), end.toVector(), targets.body(le).toVector()) <= width && hit.add(le.getUniqueId())) {
                    damage.hit(caster, le, dmg, false);
                    fx.particle(targets.body(le), Particle.SOUL, 15, 0.3, 0.5, 0.3, 0.08);
                    fx.sound(targets.body(le), "entity.vex.hurt", 1.0f, 0.7f);
                }
            }

            // afterimages along the path + portals at both ends
            List<Location> images = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                images.add(start.clone().add(end.clone().subtract(start).toVector().multiply(i / 4.0)));
            }
            portal(start, dir);
            portal(end, dir);
            fx.sound(start, "entity.enderman.teleport", 1.2f, 1.6f);
            fx.sound(end, "entity.phantom.swoop", 1.2f, 0.8f);
            fx.line(start.clone().add(0, 1, 0), end.clone().add(0, 1, 0), 0.4,
                    p -> fx.particle(p, Particle.SOUL, 1, 0.1, 0.3, 0.1, 0.01));

            plugin.noFall().grant(caster, 1500);
            Location landing = end.clone();
            landing.setYaw(start.getYaw());
            landing.setPitch(start.getPitch());
            caster.teleport(landing, PlayerTeleportEvent.TeleportCause.PLUGIN);
            caster.setVelocity(dir.clone().multiply(0.4));

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    t++;
                    for (Location img : images) {
                        ghost(img, start.getYaw(), t < 6 ? GHOST : (t < 10 ? SPECTRAL : DARK));
                    }
                    if (t >= 12) cancel();
                }
            }.runTaskTimer(plugin, 1L, 2L);
            return true;
        }

        private boolean standable(Location l) {
            Block feet = l.getBlock();
            Block head = feet.getRelative(0, 1, 0);
            return feet.isPassable() && head.isPassable() && !feet.isLiquid()
                    && l.getWorld().getWorldBorder().isInside(l);
        }

        private double segmentDistance(Vector a, Vector b, Vector p) {
            Vector ab = b.clone().subtract(a);
            double len2 = ab.lengthSquared();
            if (len2 < 1.0E-9) return p.distance(a);
            double t = Math.max(0, Math.min(1, p.clone().subtract(a).dot(ab) / len2));
            return p.distance(a.clone().add(ab.multiply(t)));
        }

        /** Vertical ring perpendicular to the dash direction. */
        private void portal(Location at, Vector dir) {
            Vector right = dir.clone().crossProduct(new Vector(0, 1, 0));
            if (right.lengthSquared() < 1.0E-6) right = new Vector(1, 0, 0);
            right.normalize();
            Vector up = right.clone().crossProduct(dir).normalize();
            Location c = at.clone().add(0, 1.0, 0);
            final Vector r = right;
            final Vector u = up;
            int pts = fx.n(28);
            for (int i = 0; i < pts; i++) {
                double a = i * Math.PI * 2 / pts;
                Location p = c.clone().add(r.clone().multiply(Math.cos(a) * 1.1)).add(u.clone().multiply(Math.sin(a) * 1.4));
                fx.dustPoint(p, i % 2 == 0 ? GHOST : SPECTRAL, 1.3f);
                if (i % 4 == 0) fx.particle(p, Particle.REVERSE_PORTAL, 1, 0.05, 0.05, 0.05, 0.02);
            }
        }

        /** A body silhouette drawn with particles. */
        private void ghost(Location feet, float yaw, Color color) {
            double rad = Math.toRadians(yaw);
            double cos = Math.cos(rad);
            double sin = Math.sin(rad);
            // local x = sideways, local z = forward; rotate around Y by yaw
            double[][] pts = new double[28][];
            int n = 0;
            for (int i = 0; i < 8; i++) {                       // head
                double a = i * Math.PI / 4;
                pts[n++] = new double[]{Math.cos(a) * 0.25, 1.75 + Math.sin(a) * 0.25};
            }
            for (int i = 0; i < 6; i++) {                       // torso
                pts[n++] = new double[]{0, 0.8 + i * 0.12};
            }
            for (int i = 0; i < 4; i++) {                       // arms
                pts[n++] = new double[]{-0.15 - i * 0.1, 1.4};
                pts[n++] = new double[]{0.15 + i * 0.1, 1.4};
            }
            for (int i = 0; i < 3; i++) {                       // legs
                pts[n++] = new double[]{-0.12, 0.1 + i * 0.25};
                pts[n++] = new double[]{0.12, 0.1 + i * 0.25};
            }
            for (int i = 0; i < n; i++) {
                double lx = pts[i][0];
                double y = pts[i][1];
                double wx = lx * cos;
                double wz = lx * sin;
                fx.dustPoint(feet.clone().add(wx, y, wz), color, 0.9f);
            }
        }
    }
}
