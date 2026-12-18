package com.anomalysmp.util;

import com.anomalysmp.Settings;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.Map;

/**
 * Counterplay: after being pulled / rooted / lifted, an entity is immune to that kind of
 * crowd control for counterplay.cc-immunity-seconds, so nobody can be chain-locked.
 */
public final class CrowdControl implements Listener {

    private final JavaPlugin plugin;
    private final Settings settings;
    private final NamespacedKey rootKey;
    private final Map<String, Long> immune = new HashMap<>();
    /** player -> epoch millis until which they are frozen solid */
    private final Map<java.util.UUID, Long> frozen = new HashMap<>();
    private final java.util.Set<java.util.UUID> frozenMobs = new java.util.HashSet<>();

    public CrowdControl(JavaPlugin plugin, Settings settings) {
        this.plugin = plugin;
        this.settings = settings;
        this.rootKey = new NamespacedKey(plugin, "root_jump");
    }

    /** @return true if the effect may be applied now; starts the immunity window after durationMs. */
    public boolean tryApply(LivingEntity e, String type, long durationMs) {
        long now = System.currentTimeMillis();
        String key = e.getUniqueId() + ":" + type;
        Long until = immune.get(key);
        if (until != null && until > now) return false;
        immune.put(key, now + durationMs + settings.ccImmunityMillis());
        if (immune.size() > 512) {
            immune.values().removeIf(v -> v <= now);
        }
        return true;
    }

    /** Can't walk (Slowness VII) and can't jump (jump-strength modifier, transient). */
    public void root(LivingEntity e, int ticks) {
        e.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, 6, false, true, true));
        AttributeInstance jump = e.getAttribute(Attribute.JUMP_STRENGTH);
        if (jump != null) {
            removeRootModifier(jump);
            jump.addTransientModifier(new AttributeModifier(rootKey, -10.0, AttributeModifier.Operation.ADD_NUMBER));
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                AttributeInstance inst = e.getAttribute(Attribute.JUMP_STRENGTH);
                if (inst != null) removeRootModifier(inst);
            }, ticks);
        }
    }

    private void removeRootModifier(AttributeInstance inst) {
        for (AttributeModifier m : inst.getModifiers()) {
            if (m.getKey().equals(rootKey)) {
                inst.removeModifier(m);
            }
        }
    }

    // ------------------------------------------------------------ full freeze

    /**
     * Freezes an entity solid: players cannot change position at all (they can still look around), cannot
     * teleport out, and mobs lose their AI. Used by Frost Nova.
     */
    public void freeze(LivingEntity e, int ticks) {
        e.setFreezeTicks(e.getMaxFreezeTicks());
        if (e instanceof Player p) {
            frozen.put(p.getUniqueId(), System.currentTimeMillis() + ticks * 50L);
            p.setVelocity(new Vector(0, 0, 0));
            p.setSprinting(false);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Long end = frozen.get(p.getUniqueId());
                if (end != null && end <= System.currentTimeMillis()) frozen.remove(p.getUniqueId());
            }, ticks + 2L);
        } else if (e instanceof Mob mob) {
            mob.setAware(false);
            frozenMobs.add(mob.getUniqueId());
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                frozenMobs.remove(mob.getUniqueId());
                if (mob.isValid()) mob.setAware(true);
            }, ticks);
        }
    }

    public boolean isFrozen(Player p) {
        Long end = frozen.get(p.getUniqueId());
        if (end == null) return false;
        if (end <= System.currentTimeMillis()) {
            frozen.remove(p.getUniqueId());
            return false;
        }
        return true;
    }

    /** Ends a freeze early (Temporal Rewind cleanses it). */
    public void unfreeze(LivingEntity e) {
        e.setFreezeTicks(0);
        if (e instanceof Player p) {
            frozen.remove(p.getUniqueId());
        } else if (e instanceof Mob mob) {
            frozenMobs.remove(mob.getUniqueId());
            mob.setAware(true);
        }
    }

    /** Frozen means frozen: being hit (by anyone, including the caster) does not knock a frozen player back. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVelocity(PlayerVelocityEvent e) {
        if (!frozen.isEmpty() && isFrozen(e.getPlayer())) {
            e.setCancelled(true);
        }
    }

    /** Same for frozen mobs: undo the knockback from the hit. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHitFrozenMob(EntityDamageByEntityEvent e) {
        if (frozenMobs.isEmpty() || !(e.getEntity() instanceof Mob mob) || !frozenMobs.contains(mob.getUniqueId())) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (mob.isValid()) mob.setVelocity(new Vector(0, 0, 0));
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (frozen.isEmpty()) return;
        Player p = e.getPlayer();
        if (!isFrozen(p)) return;
        Location from = e.getFrom();
        Location to = e.getTo();
        if (to == null) return;
        if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
            Location lock = from.clone();
            lock.setYaw(to.getYaw());
            lock.setPitch(to.getPitch());
            e.setTo(lock);
            p.setVelocity(new Vector(0, 0, 0));
        }
    }

    /** No pearl / chorus escapes while frozen. Plugin teleports (our own abilities, admins) are still allowed. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (frozen.isEmpty() || !isFrozen(e.getPlayer())) return;
        PlayerTeleportEvent.TeleportCause c = e.getCause();
        if (c == PlayerTeleportEvent.TeleportCause.ENDER_PEARL || c == PlayerTeleportEvent.TeleportCause.CHORUS_FRUIT) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        frozen.remove(e.getPlayer().getUniqueId());
    }
}
