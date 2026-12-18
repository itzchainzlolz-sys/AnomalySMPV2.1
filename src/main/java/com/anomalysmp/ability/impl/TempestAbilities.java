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
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class TempestAbilities {

    private static final Color WIND = Color.fromRGB(225, 240, 255);
    private static final Color STORM = Color.fromRGB(150, 175, 205);
    private static final Color SKY = Color.fromRGB(150, 215, 255);

    private TempestAbilities() {}

    /**
     * Chain lightning for PvP: a bolt on the enemy you aim at that chains to nearby enemies. Shocked players are
     * slowed, have any drawn bow / raised item interrupted and can't use ender pearls or chorus fruit for a while.
     */
    public static final class Stormchain extends AbilityBase {

        private static final Color BOLT = Color.fromRGB(255, 255, 170);

        public Stormchain(AnomalySMP plugin) {
            super(plugin, AnomalyType.TEMPEST, 1);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final double range = cfg("range", 25);
            final double dmg = cfg("damage", 6);
            final double falloff = cfg("chain-falloff", 0.8);
            final int maxChains = (int) cfg("max-chains", 3);
            final double chainRange = cfg("chain-range", 7);
            final int slowTicks = (int) cfg("slow-ticks", 40);
            final int lockTicks = (int) cfg("pearl-lock-ticks", 80);

            LivingEntity first = targets.rayEnemy(caster, range);
            if (first == null) {
                // forgiving aim: the nearest enemy within 5 blocks of where you are looking
                Location aim = targets.aimPoint(caster, range);
                double best = Double.MAX_VALUE;
                for (LivingEntity e : targets.enemies(caster, aim, 5)) {
                    double d = targets.body(e).distanceSquared(aim);
                    if (d < best) {
                        best = d;
                        first = e;
                    }
                }
            }
            if (first == null) {
                fail(caster, "No target in sight.");
                return false;
            }

            final List<LivingEntity> chain = new ArrayList<>();
            final Set<UUID> used = new HashSet<>();
            chain.add(first);
            used.add(first.getUniqueId());
            LivingEntity cur = first;
            for (int i = 0; i < maxChains; i++) {
                LivingEntity next = null;
                double best = Double.MAX_VALUE;
                for (LivingEntity e : targets.enemies(caster, targets.body(cur), chainRange)) {
                    if (used.contains(e.getUniqueId())) continue;
                    double d = targets.body(e).distanceSquared(targets.body(cur));
                    if (d < best) {
                        best = d;
                        next = e;
                    }
                }
                if (next == null) break;
                chain.add(next);
                used.add(next.getUniqueId());
                cur = next;
            }

            fx.sound(caster.getLocation(), "entity.lightning_bolt.thunder", 1.5f, 1.4f);
            fx.sound(caster.getLocation(), "entity.breeze.charge", 1.5f, 1.6f);

            new BukkitRunnable() {
                int i = 0;
                Location from = caster.getEyeLocation().subtract(0, 0.3, 0);

                @Override
                public void run() {
                    if (i >= chain.size() || !caster.isOnline()) {
                        cancel();
                        return;
                    }
                    LivingEntity e = chain.get(i);
                    if (e.isValid() && !e.isDead()) {
                        Location to = targets.body(e);
                        bolt(from, to);
                        damage.hit(caster, e, dmg * Math.pow(falloff, i), false);
                        shock(e);
                        if (i == 0) e.getWorld().strikeLightningEffect(e.getLocation());   // visual + thunder only
                        fx.particle(to, Particle.ELECTRIC_SPARK, 40, 0.4, 0.6, 0.4, 0.5);
                        fx.sound(to, "entity.lightning_bolt.impact", 1.2f, 1.5f);
                        from = to;
                    }
                    i++;
                }

                private void shock(LivingEntity e) {
                    e.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, slowTicks, 0, false, true, true));
                    if (e instanceof Player vp) {
                        vp.setCooldown(Material.ENDER_PEARL, lockTicks);
                        vp.setCooldown(Material.CHORUS_FRUIT, lockTicks);
                        if (vp.isHandRaised()) vp.clearActiveItem();      // interrupts a drawn bow / raised shield
                        vp.sendMessage(net.kyori.adventure.text.Component.text(
                                "Shocked! Ender pearls and chorus fruit are locked for " + lockTicks / 20 + "s.",
                                net.kyori.adventure.text.format.NamedTextColor.YELLOW));
                    }
                }

                private void bolt(Location a, Location b) {
                    Vector dir = b.toVector().subtract(a.toVector());
                    double len = dir.length();
                    if (len < 0.01) return;
                    dir.multiply(1.0 / len);
                    ThreadLocalRandom r = ThreadLocalRandom.current();
                    for (double s = 0; s <= len; s += 0.5) {
                        Location p = a.clone().add(dir.clone().multiply(s))
                                .add(r.nextDouble(-0.3, 0.3), r.nextDouble(-0.3, 0.3), r.nextDouble(-0.3, 0.3));
                        fx.dustPoint(p, BOLT, 1.4f);
                        if (((int) (s * 2)) % 2 == 0) fx.particle(p, Particle.ELECTRIC_SPARK, 1, 0.05, 0.05, 0.05, 0.02);
                    }
                }
            }.runTaskTimer(plugin, 1L, 3L);
            return true;
        }
    }

    /** Tornado that lifts enemies and spins them, then throws them outward. */
    public static final class Cyclone extends AbilityBase {

        public Cyclone(AnomalySMP plugin) {
            super(plugin, AnomalyType.TEMPEST, 2);
        }

        @Override
        public boolean cast(Player caster, Variant variant) {
            if (!usable(caster)) return false;
            final Location base = targets.aimPoint(caster, cfg("range", 15));
            final double radius = cfg("radius", 5.5);
            final int duration = (int) cfg("duration-ticks", 80);
            final double funnelHeight = cfg("funnel-height", 9);
            final double throwDamage = cfg("throw-damage", 5);
            final double throwSpeed = cfg("throw-speed", 1.1);
            final double throwUp = cfg("throw-up", 2.6);
            final double liftSpeed = cfg("lift-speed", 0.42);

            Block under = base.clone().subtract(0, 0.5, 0).getBlock();
            final BlockData debris = under.getType().isAir() || !under.getType().isSolid()
                    ? Material.DIRT.createBlockData() : under.getBlockData();

            fx.sound(base, "entity.breeze.charge", 2.0f, 0.6f);
            fx.sound(base, "entity.wind_charge.throw", 2.0f, 0.5f);

            new BukkitRunnable() {
                int t = 0;
                final Map<UUID, Boolean> affected = new HashMap<>();

                @Override
                public void run() {
                    t++;
                    double grow = Math.min(1.0, t / 10.0);
                    // funnel: widening rings of spinning particles
                    int layers = fx.n(14);
                    for (int l = 0; l < layers; l++) {
                        double h = funnelHeight * grow * l / Math.max(1, layers - 1);
                        double rr = (0.7 + h * 0.5) * grow;
                        for (int k = 0; k < 3; k++) {
                            double a = t * 0.55 + h * 1.1 + k * (Math.PI * 2 / 3);
                            Location p = base.clone().add(Math.cos(a) * rr, h, Math.sin(a) * rr);
                            if (k == 0) {
                                fx.particle(p, Particle.CLOUD, 1, 0.05, 0.05, 0.05, 0.0);
                            } else {
                                fx.dustPoint(p, k == 1 ? STORM : WIND, 1.7f);
                            }
                        }
                    }
                    fx.particle(base.clone().add(0, 0.4, 0), Particle.BLOCK, 5, radius * 0.4, 0.2, radius * 0.4, 0.15, debris);
                    if (t % 6 == 0) fx.particle(base.clone().add(0, funnelHeight * 0.6, 0), Particle.GUST, 1, 1.0, 1.0, 1.0, 0);
                    if (t % 10 == 0) fx.sound(base, "entity.breeze.idle_air", 1.8f, 0.6f);

                    for (LivingEntity e : targets.enemies(caster, base.clone().add(0, funnelHeight / 2, 0), radius + 2)) {
                        double flat = Math.hypot(e.getLocation().getX() - base.getX(), e.getLocation().getZ() - base.getZ());
                        if (flat > radius) continue;
                        Boolean ok = affected.get(e.getUniqueId());
                        if (ok == null) {
                            ok = cc.tryApply(e, "airborne", (duration - t) * 50L);
                            affected.put(e.getUniqueId(), ok);
                        }
                        if (!ok) continue;
                        Vector rel = e.getLocation().toVector().subtract(base.toVector()).setY(0);
                        Vector tangent = new Vector(-rel.getZ(), 0, rel.getX());
                        if (tangent.lengthSquared() > 1.0E-6) tangent.normalize().multiply(0.18);
                        Vector inward = rel.lengthSquared() > 1.0E-6 ? rel.clone().normalize().multiply(-0.07) : new Vector();
                        double height = e.getLocation().getY() - base.getY();
                        double vy = height < funnelHeight ? liftSpeed : 0.05;
                        Vector v = tangent.add(inward).setY(vy);
                        e.setVelocity(v);
                        e.setFallDistance(0);
                    }

                    if (t >= duration) {
                        cancel();
                        finish();
                    }
                }

                private void finish() {
                    fx.sound(base, "entity.generic.explode", 1.5f, 1.6f);
                    fx.sound(base, "entity.breeze.wind_burst", 2.0f, 0.5f);
                    fx.particle(base.clone().add(0, 3, 0), Particle.CLOUD, 120, 2.0, 3.0, 2.0, 0.6);
                    fx.particle(base.clone().add(0, 3, 0), Particle.GUST, 5, 1.5, 1.5, 1.5, 0);
                    for (LivingEntity e : targets.enemies(caster, base.clone().add(0, funnelHeight / 2, 0), radius + 3)) {
                        if (!Boolean.TRUE.equals(affected.get(e.getUniqueId()))) continue;
                        damage.hit(caster, e, throwDamage, false);
                        e.setFallDistance(0);
                        e.setVelocity(awayFrom(base, e.getLocation()).multiply(throwSpeed).setY(throwUp));
                        fx.particle(targets.body(e), Particle.CLOUD, 15, 0.4, 0.5, 0.4, 0.2);
                    }
                    new BukkitRunnable() {
                        int s = 0;

                        @Override
                        public void run() {
                            s++;
                            double r = (radius + 4) * s / 8.0;
                            fx.ring(base, r, 60, 0.4, 0, p -> fx.dustPoint(p, WIND, 1.5f));
                            fx.ring(base, r * 0.8, 40, 1.4, 0, p -> fx.particle(p, Particle.CLOUD, 1, 0.1, 0.1, 0.1, 0.02));
                            if (s >= 8) cancel();
                        }
                    }.runTaskTimer(plugin, 1L, 1L);
                }
            }.runTaskTimer(plugin, 1L, 1L);
            return true;
        }
    }
}
