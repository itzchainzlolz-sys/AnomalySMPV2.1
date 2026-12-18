package com.anomalysmp.keybind;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** /keybind [on|off|status|reset|set <1|2> <shift-left|shift-right|shift-drop|none>] */
public final class KeybindCommand implements CommandExecutor, TabCompleter {

    private final AnomalySMP plugin;

    public KeybindCommand(AnomalySMP plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            Msg.sendErr(sender, "Only players can use keybinds.");
            return true;
        }
        KeybindManager kb = plugin.keybinds();
        UUID id = p.getUniqueId();
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);

        switch (sub) {
            case "on" -> {
                kb.setEnabled(id, true);
                Msg.sendOk(p, "Keybinds ON.");
                status(p);
            }
            case "off" -> {
                kb.setEnabled(id, false);
                Msg.sendOk(p, "Keybinds OFF. Use /ability 1|2 again.");
            }
            case "toggle" -> {
                kb.setEnabled(id, !kb.isEnabled(id));
                Msg.sendOk(p, "Keybinds " + (kb.isEnabled(id) ? "ON." : "OFF."));
            }
            case "reset" -> {
                kb.reset(id);
                Msg.sendOk(p, "Keybinds reset to the defaults.");
                status(p);
            }
            case "set" -> {
                if (args.length != 3 || !(args[1].equals("1") || args[1].equals("2"))) {
                    Msg.sendErr(p, "Usage: /keybind set <1|2> <shift-left|shift-right|shift-drop|none>");
                    return true;
                }
                KeybindManager.Bind bind = KeybindManager.Bind.fromId(args[2]);
                if (bind == null) {
                    Msg.sendErr(p, "Unknown trigger '" + args[2] + "'. Options: shift-left, shift-right, shift-drop, none.");
                    return true;
                }
                kb.setBind(id, Integer.parseInt(args[1]), bind);
                Msg.sendOk(p, "Ability " + args[1] + " is now bound to " + bind.id() + ".");
                if (!kb.isEnabled(id)) Msg.sendInfo(p, "Turn it on with /keybind on.");
            }
            case "status" -> status(p);
            default -> Msg.sendErr(p, "Usage: /keybind [on|off|toggle|status|reset|set <1|2> <trigger>]");
        }
        return true;
    }

    private void status(Player p) {
        KeybindManager kb = plugin.keybinds();
        UUID id = p.getUniqueId();
        Msg.sendInfo(p, "Keybinds are " + (kb.isEnabled(id) ? "ON" : "OFF") + ".");
        for (int i = 1; i <= 2; i++) {
            final int abilitySlot = i;
            String name = plugin.ownership().get(id).map(s -> s.type().abilityName(abilitySlot)).orElse("ability " + i);
            Msg.sendInfo(p, "  Ability " + i + " (" + name + "): " + describe(kb.bind(id, i)));
        }
        Msg.sendInfo(p, "Triggers: shift-left = Shift + left-click, shift-right = Shift + right-click, shift-drop = Shift + Q.");
        Msg.sendInfo(p, "Change with /keybind set <1|2> <trigger>.");
    }

    private static String describe(KeybindManager.Bind b) {
        return switch (b) {
            case SHIFT_LEFT -> "Shift + left-click";
            case SHIFT_RIGHT -> "Shift + right-click";
            case SHIFT_DROP -> "Shift + Q";
            default -> "not bound";
        };
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.addAll(List.of("on", "off", "toggle", "status", "reset", "set"));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("set")) {
            out.addAll(List.of("1", "2"));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("set")) {
            out.addAll(List.of("shift-left", "shift-right", "shift-drop", "none"));
        }
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        return out.stream().filter(s -> s.startsWith(prefix)).toList();
    }
}
