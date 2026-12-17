package com.anomalysmp.util;

import com.anomalysmp.Settings;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.Map;

/**
 * Counterplay: after being pulled / rooted / lifted, an entity is immune to that kind of
 * crowd control for counterplay.cc-immunity-seconds, so nobody can be chain-locked.
 */
public final class CrowdControl {

    private final JavaPlugin plugin;
    private final Settings settings;
    private final NamespacedKey rootKey;
    private final Map<String, Long> immune = new HashMap<>();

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
}
