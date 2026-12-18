package com.anomalysmp.ability;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.anomaly.AnomalyStamp;
import org.bukkit.entity.Player;

import java.util.Optional;

/** The single place an ability is actually used: shared by /ability and the keybind triggers. */
public final class AbilityUser {

    public enum Result { OK, NO_ANOMALY, NOT_IMPLEMENTED, COOLDOWN, REFUSED }

    public record Outcome(Result result, long remainingMillis, String abilityName) {}

    private final AnomalySMP plugin;

    public AbilityUser(AnomalySMP plugin) {
        this.plugin = plugin;
    }

    /** @param index 1 or 2 */
    public Outcome use(Player player, int index) {
        Optional<AnomalyStamp> owned = plugin.ownership().get(player.getUniqueId());
        if (owned.isEmpty()) return new Outcome(Result.NO_ANOMALY, 0, "");
        AnomalyStamp stamp = owned.get();
        String name = stamp.type().abilityName(index);

        Ability ability = plugin.abilities().find(stamp.type(), index);
        if (ability == null) return new Outcome(Result.NOT_IMPLEMENTED, 0, name);

        long remaining = plugin.cooldowns().remainingMillis(stamp.serial(), index);
        if (remaining > 0) return new Outcome(Result.COOLDOWN, remaining, name);

        // Only this ability's cooldown starts; the other ability is never touched.
        if (ability.cast(player, stamp.variant())) {
            plugin.cooldowns().start(stamp, index);
            return new Outcome(Result.OK, 0, name);
        }
        return new Outcome(Result.REFUSED, 0, name);
    }
}
