package com.anomalysmp.weapon;

import com.anomalysmp.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;
import java.util.Locale;

/** /macecooldown and /spearcooldown  [on|off|status] */
public final class WeaponCooldownCommand implements CommandExecutor, TabCompleter {

    private final WeaponCooldownManager manager;
    private final WeaponCooldownManager.Weapon weapon;

    public WeaponCooldownCommand(WeaponCooldownManager manager, WeaponCooldownManager.Weapon weapon) {
        this.manager = manager;
        this.weapon = weapon;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("anomalysmp.macecooldown")) {
            Msg.sendErr(sender, "You don't have permission to do that.");
            return true;
        }
        String name = weapon.id();
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        double seconds = manager.baseTicks(weapon) / 20.0;
        switch (sub) {
            case "on" -> {
                manager.setEnabled(weapon, true);
                Msg.sendOk(sender, name + " cooldown is now ON (" + seconds + "s after a " + name + " hits a player).");
            }
            case "off" -> {
                manager.setEnabled(weapon, false);
                Msg.sendOk(sender, name + " cooldown is now OFF.");
            }
            case "status" -> Msg.sendInfo(sender, name + " cooldown is " + (manager.isEnabled(weapon) ? "ON" : "OFF")
                    + " (" + seconds + "s). Use /" + name + "cooldown on|off.");
            default -> Msg.sendErr(sender, "Usage: /" + name + "cooldown <on|off|status>");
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
