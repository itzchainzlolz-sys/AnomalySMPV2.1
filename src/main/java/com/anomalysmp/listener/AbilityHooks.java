package com.anomalysmp.listener;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.ability.AbilityHandles;
import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.anomaly.AnomalyType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.Material;

import java.util.Optional;

/** Event-driven halves of abilities: no-fall windows, ambush, reflection, interruption, cleansing. */
public final class AbilityHooks implements Listener {

    private final AnomalySMP plugin;
    private final AbilityHandles handles;

    public AbilityHooks(AnomalySMP plugin, AbilityHandles handles) {
        this.plugin = plugin;
        this.handles = handles;
    }

    private Optional<AnomalyType> typeOf(Player p) {
        return plugin.ownership().get(p.getUniqueId()).map(AnomalyStamp::type);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent e) {
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL
                && e.getEntity() instanceof Player p && plugin.noFall().active(p)) {
            e.setCancelled(true);
        }
    }

    /** Wraith Veil: the next melee hit becomes an ambush. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMelee(EntityDamageByEntityEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!(e.getDamager() instanceof Player attacker) || !(e.getEntity() instanceof LivingEntity victim)) return;
        if (typeOf(attacker).orElse(null) != AnomalyType.PHANTASM) return;
        double bonus = handles.veil().consumeAmbush(attacker, victim);
        if (bonus > 0) {
            e.setDamage(e.getDamage() + bonus);
        }
    }

    /** Bedrock Aegis reflection and Supernova interruption, using the final damage dealt. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamaged(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        double dealt = e.getFinalDamage();
        if (dealt <= 0) return;
        AnomalyType t = typeOf(victim).orElse(null);
        if (t == AnomalyType.TERRA) {
            LivingEntity attacker = resolveAttacker(e.getDamager());
            if (attacker != null) handles.aegis().reflect(victim, attacker, dealt);
        } else if (t == AnomalyType.NOVA) {
            handles.supernova().onDamaged(victim, dealt);
        }
    }

    /** Damage that is not entity-sourced (fire, fall, etc.) still interrupts a Supernova charge. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnvDamaged(EntityDamageEvent e) {
        if (e instanceof EntityDamageByEntityEvent) return;
        if (e.getEntity() instanceof Player victim && typeOf(victim).orElse(null) == AnomalyType.NOVA) {
            handles.supernova().onDamaged(victim, e.getFinalDamage());
        }
    }

    /** Milk cleanses Contagion. */
    @EventHandler
    public void onConsume(PlayerItemConsumeEvent e) {
        if (e.getItem().getType() == Material.MILK_BUCKET) {
            handles.contagion().cleanse(e.getPlayer());
        }
    }

    private LivingEntity resolveAttacker(Entity damager) {
        if (damager instanceof Projectile proj && proj.getShooter() instanceof LivingEntity shooter) return shooter;
        return damager instanceof LivingEntity le ? le : null;
    }
}
