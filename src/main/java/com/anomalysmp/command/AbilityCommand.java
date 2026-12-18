package com.anomalysmp.command;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.ability.AbilityUser;
import com.anomalysmp.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;

public final class AbilityCommand implements CommandExecutor, TabCompleter {

    private final AnomalySMP plugin;

    public AbilityCommand(AnomalySMP plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.sendErr(sender, "Only players can use abilities.");
            return true;
        }
        if (args.length != 1 || !(args[0].equals("1") || args[0].equals("2"))) {
            Msg.sendErr(sender, "Usage: /ability <1|2>   (see also /keybind)");
            return true;
        }
        AbilityUser.Outcome out = plugin.abilityUser().use(player, Integer.parseInt(args[0]));
        switch (out.result()) {
            case NO_ANOMALY -> Msg.sendErr(sender, "You don't have an anomaly. Craft one at the Anomaly Forge.");
            case NOT_IMPLEMENTED -> Msg.sendErr(sender, out.abilityName() + " is not implemented in this build yet.");
            case COOLDOWN -> Msg.sendErr(sender, out.abilityName() + " is on cooldown for " + Msg.duration(out.remainingMillis()) + ".");
            default -> { }   // OK / REFUSED: the ability itself already explained a refusal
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
