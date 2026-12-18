package com.anomalysmp.trust;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.util.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** /trust <player> | /trust add|remove <player> | /trust list   and   /untrust <player> */
public final class TrustCommand implements CommandExecutor, TabCompleter {

    private final AnomalySMP plugin;
    private final boolean untrustAlias;

    public TrustCommand(AnomalySMP plugin, boolean untrustAlias) {
        this.plugin = plugin;
        this.untrustAlias = untrustAlias;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player me)) {
            Msg.sendErr(sender, "Only players can use trust.");
            return true;
        }
        TrustManager trust = plugin.trust();

        String sub;
        String name = null;
        if (untrustAlias) {
            sub = "remove";
            if (args.length >= 1) name = args[0];
        } else if (args.length == 0) {
            sub = "list";
        } else if (args[0].equalsIgnoreCase("list")) {
            sub = "list";
        } else if (args[0].equalsIgnoreCase("add") || args[0].equalsIgnoreCase("remove")
                || args[0].equalsIgnoreCase("untrust")) {
            sub = args[0].equalsIgnoreCase("add") ? "add" : "remove";
            if (args.length >= 2) name = args[1];
        } else {
            sub = "add";            // /trust <player>
            name = args[0];
        }

        if (sub.equals("list")) {
            list(me);
            return true;
        }
        if (name == null) {
            Msg.sendErr(me, untrustAlias ? "Usage: /untrust <player>" : "Usage: /trust <player> | /trust remove <player> | /trust list");
            return true;
        }
        OfflinePlayer target = resolve(name);
        if (target == null) {
            Msg.sendErr(me, "I don't know a player called '" + name + "' (they must have joined this server before).");
            return true;
        }
        if (target.getUniqueId().equals(me.getUniqueId())) {
            Msg.sendErr(me, "You always trust yourself.");
            return true;
        }
        String shown = target.getName() == null ? name : target.getName();

        if (sub.equals("add")) {
            if (trust.list(me.getUniqueId()).size() >= trust.maxTrusted()) {
                Msg.sendErr(me, "You can trust at most " + trust.maxTrusted() + " players.");
                return true;
            }
            if (!trust.add(me.getUniqueId(), target.getUniqueId())) {
                Msg.sendInfo(me, "You already trust " + shown + ".");
                return true;
            }
            Msg.sendOk(me, "You now trust " + shown + ". Your abilities won't hurt them and will help them.");
            Player online = target.getPlayer();
            if (online != null) {
                Msg.sendInfo(online, me.getName() + " now trusts you."
                        + (trust.trusts(online.getUniqueId(), me.getUniqueId()) ? "" : " Use /trust " + me.getName() + " to trust them back."));
            }
        } else {
            if (!trust.remove(me.getUniqueId(), target.getUniqueId())) {
                Msg.sendErr(me, "You don't trust " + shown + ".");
                return true;
            }
            Msg.sendOk(me, "You no longer trust " + shown + ".");
        }
        return true;
    }

    private void list(Player me) {
        TrustManager trust = plugin.trust();
        var set = trust.list(me.getUniqueId());
        if (set.isEmpty()) {
            Msg.sendInfo(me, "You don't trust anyone. Use /trust <player>.");
            return;
        }
        Msg.sendInfo(me, "You trust (" + set.size() + "/" + trust.maxTrusted() + "):");
        for (UUID u : set) {
            OfflinePlayer op = Bukkit.getOfflinePlayer(u);
            boolean back = trust.trusts(u, me.getUniqueId());
            me.sendMessage(Component.text("  " + (op.getName() == null ? u.toString() : op.getName()), NamedTextColor.YELLOW)
                    .append(Component.text(back ? "  (mutual)" : "  (they don't trust you back)", NamedTextColor.GRAY)));
        }
    }

    private OfflinePlayer resolve(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        return Bukkit.getOfflinePlayerIfCached(name);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player me)) return List.of();
        List<String> out = new ArrayList<>();
        if (untrustAlias) {
            if (args.length == 1) addTrustedNames(me, out);
        } else if (args.length == 1) {
            out.addAll(List.of("add", "remove", "list"));
            Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        } else if (args.length == 2) {
            if (args[0].equalsIgnoreCase("remove") || args[0].equalsIgnoreCase("untrust")) {
                addTrustedNames(me, out);
            } else if (args[0].equalsIgnoreCase("add")) {
                Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
            }
        }
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        return out.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(prefix)).distinct().toList();
    }

    private void addTrustedNames(Player me, List<String> out) {
        for (UUID u : plugin.trust().list(me.getUniqueId())) {
            String n = Bukkit.getOfflinePlayer(u).getName();
            if (n != null) out.add(n);
        }
    }
}
