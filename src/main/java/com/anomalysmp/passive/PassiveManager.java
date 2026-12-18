package com.anomalysmp.passive;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.anomaly.AnomalyType;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The 18 passives (exactly two per anomaly). Every value is read from passives.<anomaly>.<key>.
 * Attribute modifiers are transient (never written to player data).
 */
public final class PassiveManager implements Listener {

    private static final Color ICE = Color.fromRGB(170, 225, 255);
    private static final Color TOXIC = Color.fromRGB(90, 200, 40);
    private static final Color GHOST = Color.fromRGB(210, 230, 255);

    private final AnomalySMP plugin;
    private final NamespacedKey knockbackKey;
    private final NamespacedKey swimKey;

    private final Set<UUID> flightGranted = new HashSet<>();
    private final Set<UUID> doubleJumpUsed = new HashSet<>();
    private final Set<UUID> waterBreathing = new HashSet<>();
    private final Map<UUID, Float> lastExhaustion = new HashMap<>();
    private final Set<UUID> reapplying = new HashSet<>();
    private int tick = 0;

    public PassiveManager(AnomalySMP plugin) {
        this.plugin = plugin;
        this.knockbackKey = new NamespacedKey(plugin, "passive_knockback");
        this.swimKey = new NamespacedKey(plugin, "passive_swim");
        plugin.ownership().addChangeListener(id -> {
            Player p = Bukkit.getPlayer(id);
            if (p != null) sync(p);
        });
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private double pv(AnomalyType t, String key, double def) {
        return plugin.settings().passive(t, key, def);
    }

    private Optional<AnomalyType> typeOf(Player p) {
        return plugin.ownership().get(p.getUniqueId()).map(AnomalyStamp::type);
    }

    // ------------------------------------------------------------ attribute / state sync

    /** Brings a player's modifiers and granted states in line with their current anomaly. */
    public void sync(Player p) {
        AnomalyType t = typeOf(p).orElse(null);
        setModifier(p, Attribute.KNOCKBACK_RESISTANCE, knockbackKey,
                t == AnomalyType.SINGULARITY ? pv(AnomalyType.SINGULARITY, "knockback-resistance", 0.2) : 0);
        setModifier(p, Attribute.WATER_MOVEMENT_EFFICIENCY, swimKey,
                t == AnomalyType.TIDAL ? pv(AnomalyType.TIDAL, "swim-bonus", 0.4) : 0);
        if (t == AnomalyType.TIDAL) {
            ensureWaterBreathing(p);
        } else if (waterBreathing.remove(p.getUniqueId())) {
            p.removePotionEffect(PotionEffectType.WATER_BREATHING);
        }
        if (t != AnomalyType.TEMPEST) revokeFlight(p);
        if (t != AnomalyType.CHRONO) lastExhaustion.remove(p.getUniqueId());
    }

    private void setModifier(Player p, Attribute attribute, NamespacedKey key, double amount) {
        AttributeInstance inst = p.getAttribute(attribute);
        if (inst == null) return;
        AttributeModifier existing = null;
        for (AttributeModifier m : inst.getModifiers()) {
            if (m.getKey().equals(key)) existing = m;
        }
        if (amount == 0) {
            if (existing != null) inst.removeModifier(existing);
            return;
        }
        if (existing != null) {
            if (existing.getAmount() == amount) return;
            inst.removeModifier(existing);
        }
        inst.addTransientModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.ADD_NUMBER));
    }

    private void ensureWaterBreathing(Player p) {
        if (!p.hasPotionEffect(PotionEffectType.WATER_BREATHING)) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.WATER_BREATHING, PotionEffect.INFINITE_DURATION,
                    0, true, false, false));
        }
        waterBreathing.add(p.getUniqueId());
    }

    private void revokeFlight(Player p) {
        UUID id = p.getUniqueId();
        doubleJumpUsed.remove(id);
        if (flightGranted.remove(id)) {
            p.setFlying(false);
            p.setAllowFlight(false);
        }
    }

    /** Removes everything we granted; called on plugin disable. */
    public void shutdown() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            setModifier(p, Attribute.KNOCKBACK_RESISTANCE, knockbackKey, 0);
            setModifier(p, Attribute.WATER_MOVEMENT_EFFICIENCY, swimKey, 0);
            if (waterBreathing.contains(p.getUniqueId())) p.removePotionEffect(PotionEffectType.WATER_BREATHING);
            revokeFlight(p);
        }
        waterBreathing.clear();
    }

    // ------------------------------------------------------------ per-tick work

    private void tick() {
        tick++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            Optional<AnomalyType> opt = typeOf(p);
            if (opt.isEmpty() || p.isDead()) continue;
            AnomalyType t = opt.get();
            switch (t) {
                case SINGULARITY -> {
                    if (tick % 5 == 0) pullItems(p);
                }
                case CHRONO -> trackExhaustion(p);
                case GLACIER -> {
                    if (tick % 4 == 0 && p.isSprinting()) {
                        Location l = p.getLocation().add(0, 0.2, 0);
                        l.getWorld().spawnParticle(Particle.SNOWFLAKE, l, 3, 0.25, 0.1, 0.25, 0.02);
                        l.getWorld().spawnParticle(Particle.DUST, l, 2, 0.25, 0.1, 0.25, 0,
                                new Particle.DustOptions(ICE, 1.0f));
                    }
                }
                case PLAGUE -> {
                    if (tick % 10 == 0 && ThreadLocalRandom.current().nextDouble() < pv(t, "particle-chance", 0.3)) {
                        Location l = p.getLocation().add(0, 1.0, 0);
                        l.getWorld().spawnParticle(Particle.DUST, l, 4, 0.4, 0.6, 0.4, 0,
                                new Particle.DustOptions(TOXIC, 1.3f));
                        l.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, l, 2, 0.4, 0.6, 0.4, 0);
                    }
                }
                case PHANTASM -> {
                    if (tick % 4 == 0 && p.isSneaking()) {
                        Location l = p.getLocation().add(0, 0.9, 0);
                        l.getWorld().spawnParticle(Particle.SOUL, l, 2, 0.3, 0.5, 0.3, 0.01);
                        l.getWorld().spawnParticle(Particle.DUST, l, 2, 0.3, 0.5, 0.3, 0,
                                new Particle.DustOptions(GHOST, 1.0f));
                    }
                }
                case NOVA -> {
                    if (tick % 4 == 0 && p.isSprinting()) {
                        Location l = p.getLocation().add(0, 0.3, 0);
                        l.getWorld().spawnParticle(Particle.FLAME, l, 4, 0.25, 0.15, 0.25, 0.01);
                    }
                }
                case TIDAL -> {
                    if (tick % 20 == 0) ensureWaterBreathing(p);
                }
                case TEMPEST -> {
                    if (tick % 2 == 0) maintainDoubleJump(p);
                }
                case SERAPH -> {
                    // passive 1: slightly faster natural health regeneration
                    int every = Math.max(1, (int) pv(t, "regen-interval-ticks", 80));
                    if (tick % every == 0) seraphRegen(p, pv(t, "regen-bonus", 0.5));
                }
                default -> { }
            }
            if (tick % 40 == 0) sync(p);
        }
    }

    private void pullItems(Player p) {
        double r = pv(AnomalyType.SINGULARITY, "item-pull-radius", 6);
        double strength = pv(AnomalyType.SINGULARITY, "item-pull-strength", 0.06);
        Location target = p.getLocation().add(0, 0.5, 0);
        for (Entity e : p.getNearbyEntities(r, r, r)) {
            if (!(e instanceof Item item)) continue;
            // anomaly items are excluded so nobody can vacuum up a contested anomaly
            if (plugin.items().isTagged(item.getItemStack())) continue;
            Vector to = target.toVector().subtract(item.getLocation().toVector());
            if (to.lengthSquared() < 0.64) continue;
            item.setVelocity(item.getVelocity().add(to.normalize().multiply(strength)));
        }
    }

    private void seraphRegen(Player p, double bonus) {
        double max = p.getAttribute(Attribute.MAX_HEALTH).getValue();
        if (p.getHealth() < max && p.getFoodLevel() >= 18) {
            p.setHealth(Math.min(max, p.getHealth() + bonus));
        }
    }

    private void trackExhaustion(Player p) {
        float cur = p.getExhaustion();
        Float prev = lastExhaustion.get(p.getUniqueId());
        double reduction = pv(AnomalyType.CHRONO, "hunger-exhaustion-reduction", 0.10);
        if (prev != null && cur > prev) {
            float delta = cur - prev;
            if (delta < 3.0f) {
                p.setExhaustion((float) (cur - delta * reduction));
                cur = p.getExhaustion();
            }
        }
        lastExhaustion.put(p.getUniqueId(), cur);
    }

    private void maintainDoubleJump(Player p) {
        UUID id = p.getUniqueId();
        GameMode gm = p.getGameMode();
        boolean eligible = (gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE)
                && !p.isGliding() && !p.isInsideVehicle();
        if (!eligible) {
            revokeFlight(p);
            return;
        }
        if (flightGranted.contains(id) && !p.getAllowFlight()) {
            flightGranted.remove(id);
        }
        if (p.isOnGround()) {
            doubleJumpUsed.remove(id);
            if (!flightGranted.contains(id) && !p.getAllowFlight()) {
                p.setAllowFlight(true);
                flightGranted.add(id);
            }
        }
    }

    // ------------------------------------------------------------ events

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        sync(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        revokeFlight(p);
        lastExhaustion.remove(p.getUniqueId());
        waterBreathing.remove(p.getUniqueId());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        flightGranted.remove(p.getUniqueId());
        doubleJumpUsed.remove(p.getUniqueId());
        Bukkit.getScheduler().runTask(plugin, () -> sync(p));
    }

    @EventHandler
    public void onGameMode(PlayerGameModeChangeEvent e) {
        revokeFlight(e.getPlayer());
    }

    /** Tempest passive 1: one extra jump while airborne, refreshed on landing. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onToggleFlight(PlayerToggleFlightEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        if (!e.isFlying() || !flightGranted.contains(id)) return;
        e.setCancelled(true);
        if (p.isOnGround()) return;   // double-tapping on the ground is not an air jump

        p.setFlying(false);
        p.setAllowFlight(false);
        flightGranted.remove(id);
        doubleJumpUsed.add(id);

        // A lunge FORWARD (horizontal, in the direction you are looking) with only a tiny lift, not a hop upward.
        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 1.0E-6) dir = new Vector(0, 0, 1);
        dir.normalize().multiply(pv(AnomalyType.TEMPEST, "double-jump-forward", 0.9));
        p.setVelocity(new Vector(dir.getX(), pv(AnomalyType.TEMPEST, "double-jump-lift", 0.22), dir.getZ()));
        p.setFallDistance(0);

        Location l = p.getLocation();
        plugin.fx().particle(l, Particle.CLOUD, 12, 0.3, 0.05, 0.3, 0.05);
        plugin.fx().particle(l, Particle.GUST, 1, 0, 0, 0, 0);
        plugin.fx().sound(l, "entity.wind_charge.wind_burst", 0.7f, 1.4f);
    }

    /** Slowness (Chrono), Poison (Plague) and Fire Resistance (Nova) duration tweaks. */
    @EventHandler(ignoreCancelled = true)
    public void onEffect(EntityPotionEffectEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        PotionEffect n = e.getNewEffect();
        if (n == null || n.getDuration() < 0) return;
        if (e.getAction() != EntityPotionEffectEvent.Action.ADDED && e.getAction() != EntityPotionEffectEvent.Action.CHANGED) return;
        UUID id = p.getUniqueId();
        if (reapplying.contains(id)) return;

        AnomalyType t = typeOf(p).orElse(null);
        double factor = 1.0;
        if (t == AnomalyType.CHRONO && n.getType().equals(PotionEffectType.SLOWNESS)) {
            factor = 1.0 - pv(t, "slowness-reduction", 0.10);
        } else if (t == AnomalyType.PLAGUE && n.getType().equals(PotionEffectType.POISON)) {
            factor = 1.0 - pv(t, "poison-reduction", 0.15);
        } else if (t == AnomalyType.NOVA && n.getType().equals(PotionEffectType.FIRE_RESISTANCE)) {
            factor = 1.0 + pv(t, "fire-resistance-bonus", 0.10);
        }
        if (factor == 1.0) return;

        int newDuration = Math.max(1, (int) Math.round(n.getDuration() * factor));
        e.setCancelled(true);
        reapplying.add(id);
        try {
            p.addPotionEffect(new PotionEffect(n.getType(), newDuration, n.getAmplifier(),
                    n.isAmbient(), n.hasParticles(), n.hasIcon()));
        } finally {
            reapplying.remove(id);
        }
    }

    /** Seraph passive 2: you heal 20% more from food, potions and regeneration (not from Seraph's own abilities). */
    @EventHandler(ignoreCancelled = true)
    public void onRegain(EntityRegainHealthEvent e) {
        if (!(e.getEntity() instanceof Player p) || e.getRegainReason() == EntityRegainHealthEvent.RegainReason.CUSTOM) return;
        if (typeOf(p).orElse(null) == AnomalyType.SERAPH) {
            e.setAmount(e.getAmount() * (1.0 + pv(AnomalyType.SERAPH, "healing-bonus", 0.20)));
        }
    }

    /** Glacier passive 1: fire lasts less. */
    @EventHandler(ignoreCancelled = true)
    public void onCombust(EntityCombustEvent e) {
        if (e.getEntity() instanceof Player p && typeOf(p).orElse(null) == AnomalyType.GLACIER) {
            double factor = 1.0 - pv(AnomalyType.GLACIER, "fire-duration-reduction", 0.10);
            e.setDuration((float) (e.getDuration() * factor));
        }
    }

    /** Phantasm / Terra / Tempest fall-damage reduction and Terra's chance to resist explosion knockback. */
    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        AnomalyType t = typeOf(p).orElse(null);
        if (t == null) return;
        EntityDamageEvent.DamageCause cause = e.getCause();

        if (cause == EntityDamageEvent.DamageCause.FALL
                && (t == AnomalyType.PHANTASM || t == AnomalyType.TERRA || t == AnomalyType.TEMPEST)) {
            // Tempest takes no fall damage at all (reduction 1.0); the others only slightly less.
            double reduction = pv(t, "fall-damage-reduction",
                    t == AnomalyType.TEMPEST ? 1.0 : (t == AnomalyType.TERRA ? 0.30 : 0.25));
            if (reduction >= 1.0) {
                e.setCancelled(true);
                return;
            }
            e.setDamage(e.getDamage() * (1.0 - reduction));
        }

        if (t == AnomalyType.TERRA && (cause == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION
                || cause == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION)
                && ThreadLocalRandom.current().nextDouble() < pv(t, "explosion-resist-chance", 0.25)) {
            final Vector before = p.getVelocity();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline() && !p.isDead()) {
                    p.setVelocity(before);
                    plugin.fx().particle(p.getLocation().add(0, 1, 0), Particle.BLOCK, 20, 0.4, 0.6, 0.4, 0.05,
                            Material.STONE.createBlockData());
                }
            });
        }
    }
}
