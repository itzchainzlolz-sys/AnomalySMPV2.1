package com.anomalysmp.mace;

import com.anomalysmp.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;
import java.util.Locale;

/** /macecooldown [on|off|status] */
public final class MaceCooldownCommand implements CommandExecutor, TabCompleter {

    private final MaceCooldownManager mace;

    public MaceCooldownCommand(MaceCooldownManager mace) {
        this.mace = mace;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("anomalysmp.macecooldown")) {
            Msg.sendErr(sender, "You don't have permission to do that.");
            return true;
        }
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "on" -> {
                mace.setEnabled(true);
                Msg.sendOk(sender, "Mace cooldown is now ON (" + mace.cooldownTicks() / 20.0 + "s after a mace hits a player).");
            }
            case "off" -> {
                mace.setEnabled(false);
                Msg.sendOk(sender, "Mace cooldown is now OFF.");
            }
            case "status" -> Msg.sendInfo(sender, "Mace cooldown is " + (mace.isEnabled() ? "ON" : "OFF")
                    + " (" + mace.cooldownTicks() / 20.0 + "s). Use /macecooldown on|off.");
            default -> Msg.sendErr(sender, "Usage: /macecooldown <on|off|status>");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1 && sender.hasPermission("anomalysmp.macecooldown")) {
            return List.of("on", "off", "status").stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        return List.of();
    }
}
