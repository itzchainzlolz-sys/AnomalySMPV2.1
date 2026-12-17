package com.anomalysmp.command;

import com.anomalysmp.ability.Ability;
import com.anomalysmp.ability.AbilityRegistry;
import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.cooldown.CooldownManager;
import com.anomalysmp.ownership.OwnershipManager;
import com.anomalysmp.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Optional;

public final class AbilityCommand implements CommandExecutor, TabCompleter {

    private final OwnershipManager ownership;
    private final CooldownManager cooldowns;
    private final AbilityRegistry abilities;

    public AbilityCommand(OwnershipManager ownership, CooldownManager cooldowns, AbilityRegistry abilities) {
        this.ownership = ownership;
        this.cooldowns = cooldowns;
        this.abilities = abilities;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.sendErr(sender, "Only players can use abilities.");
            return true;
        }
        if (args.length != 1 || !(args[0].equals("1") || args[0].equals("2"))) {
            Msg.sendErr(sender, "Usage: /ability <1|2>");
            return true;
        }
        int index = Integer.parseInt(args[0]);

        Optional<AnomalyStamp> owned = ownership.get(player.getUniqueId());
        if (owned.isEmpty()) {
            Msg.sendErr(sender, "You don't have an anomaly. Craft one at the Anomaly Forge.");
            return true;
        }
        AnomalyStamp stamp = owned.get();
        String abilityName = stamp.type().abilityName(index);

        Ability ability = abilities.find(stamp.type(), index);
        if (ability == null) {
            Msg.sendErr(sender, abilityName + " is not implemented in this build yet.");
            return true;
        }

        long remaining = cooldowns.remainingMillis(stamp.serial(), index);
        if (remaining > 0) {
            Msg.sendErr(sender, abilityName + " is on cooldown for " + Msg.duration(remaining) + ".");
            return true;
        }

        // Only this ability's cooldown starts; the other ability is never touched.
        if (ability.cast(player, stamp.variant())) {
            cooldowns.start(stamp, index);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return List.of("1", "2").stream().filter(s -> s.startsWith(args[0])).toList();
        }
        return List.of();
    }
}
