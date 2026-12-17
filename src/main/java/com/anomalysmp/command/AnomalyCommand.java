package com.anomalysmp.command;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.anomaly.Variant;
import com.anomalysmp.util.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class AnomalyCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of("info", "cooldowns", "withdraw", "recipe", "challenges");

    private final AnomalySMP plugin;

    public AnomalyCommand(AnomalySMP plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.sendErr(sender, "Only players can use this command.");
            return true;
        }
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "" -> summary(player);
            case "info" -> info(player, args.length > 1 ? args[1] : null);
            case "cooldowns" -> cooldownList(player);
            case "withdraw" -> withdraw(player);
            case "recipe", "recipes" -> recipe(player, args.length > 1 ? args[1] : null);
            case "challenges" -> plugin.challenges().describe(player);
            default -> Msg.sendErr(player, "Usage: /anomaly [info [anomaly]|cooldowns|withdraw|recipe [anomaly]|challenges]");
        }
        return true;
    }

    // ------------------------------------------------------------ summary

    private void summary(Player player) {
        Optional<AnomalyStamp> owned = plugin.ownership().get(player.getUniqueId());
        if (owned.isEmpty()) {
            Msg.sendInfo(player, "You have no anomaly. Craft one at the Anomaly Forge (see /anomaly recipe).");
        } else {
            AnomalyStamp s = owned.get();
            player.sendMessage(Msg.info("Active anomaly: ")
                    .append(Component.text(s.type().displayName() + " (" + s.variant().displayName() + ")", s.type().color())));
        }
        Msg.sendInfo(player, "/anomaly info [anomaly] | cooldowns | withdraw | recipe [anomaly] | challenges   -   /ability 1|2");
    }

    // ------------------------------------------------------------ info

    private void info(Player player, String arg) {
        if (arg != null) {
            AnomalyType t = AnomalyType.fromId(arg);
            if (t == null) {
                Msg.sendErr(player, "Unknown anomaly '" + arg + "'. Options: " + String.join(", ", AnomalyType.ids()));
                return;
            }
            Optional<AnomalyStamp> mine = plugin.ownership().get(player.getUniqueId());
            Variant v = mine.isPresent() && mine.get().type() == t ? mine.get().variant() : null;
            printInfo(player, t, v);
            return;
        }
        Optional<AnomalyStamp> owned = plugin.ownership().get(player.getUniqueId());
        if (owned.isEmpty()) {
            Msg.sendInfo(player, "You don't hold an anomaly. Pick one to read about:");
            for (AnomalyType t : AnomalyType.values()) {
                player.sendMessage(Component.text("  /anomaly info " + t.id(), t.color())
                        .append(Component.text("  " + t.abilityName(1) + " / " + t.abilityName(2), NamedTextColor.GRAY)));
            }
            return;
        }
        printInfo(player, owned.get().type(), owned.get().variant());
    }

    /** @param held the variant the player holds of this anomaly, or null when just reading about it */
    private void printInfo(Player player, AnomalyType t, Variant held) {
        player.sendMessage(Component.empty());
        player.sendMessage(Component.text("━━ " + t.displayName() + " Anomaly"
                + (held != null ? " (" + held.displayName() + ")" : "") + " ━━", t.color(), TextDecoration.BOLD));
        for (int i = 1; i <= 2; i++) {
            long reg = plugin.settings().cooldownSeconds(t, i, Variant.REGULAR);
            long exc = plugin.settings().cooldownSeconds(t, i, Variant.EXCLUSIVE);
            String cd = held == null ? reg + "s regular / " + exc + "s exclusive"
                    : (held == Variant.EXCLUSIVE ? exc : reg) + "s";
            player.sendMessage(Component.text("/ability " + i + "  ", NamedTextColor.DARK_GRAY)
                    .append(Component.text(t.abilityName(i), t.color(), TextDecoration.BOLD))
                    .append(Component.text("  [" + cd + " cooldown]", NamedTextColor.GRAY)));
            player.sendMessage(Component.text("   " + t.abilityDescription(i), NamedTextColor.WHITE));
        }
        player.sendMessage(Component.text("Passives", NamedTextColor.GOLD, TextDecoration.BOLD));
        for (String passive : t.passives()) {
            player.sendMessage(Component.text("   • " + passive, NamedTextColor.GRAY));
        }
    }

    // ------------------------------------------------------------ cooldowns

    private void cooldownList(Player player) {
        Optional<AnomalyStamp> owned = plugin.ownership().get(player.getUniqueId());
        if (owned.isEmpty()) {
            Msg.sendErr(player, "You don't have an anomaly.");
            return;
        }
        AnomalyStamp s = owned.get();
        for (int i = 1; i <= 2; i++) {
            long left = plugin.cooldowns().remainingMillis(s.serial(), i);
            Component state = left == 0
                    ? Component.text("READY", NamedTextColor.GREEN)
                    : Component.text(Msg.duration(left), NamedTextColor.RED);
            player.sendMessage(Msg.info("").append(
                    Component.text(s.type().abilityName(i) + ": ", s.type().color())).append(state));
        }
    }

    // ------------------------------------------------------------ recipes

    private void recipe(Player player, String arg) {
        if (arg == null) {
            plugin.menus().openBrowser(player);
            return;
        }
        AnomalyType t = AnomalyType.fromId(arg);
        if (t == null) {
            Msg.sendErr(player, "Unknown anomaly '" + arg + "'. Options: " + String.join(", ", AnomalyType.ids()));
            return;
        }
        plugin.menus().openRecipe(player, -1, t);
    }

    // ------------------------------------------------------------ withdraw

    private void withdraw(Player player) {
        if (!plugin.ownership().has(player.getUniqueId())) {
            Msg.sendErr(player, "You don't have an anomaly to withdraw.");
            return;
        }
        if (plugin.combat().isTagged(player)) {
            Msg.sendErr(player, "You can't withdraw while in combat (" + Msg.duration(plugin.combat().remainingMillis(player)) + ").");
            return;
        }
        Optional<AnomalyStamp> released = plugin.ownership().release(player.getUniqueId());
        if (released.isEmpty()) return;

        // Same type, variant AND serial: regular/exclusive is preserved and cooldowns stay attached.
        ItemStack item = plugin.items().create(released.get());
        for (ItemStack leftover : player.getInventory().addItem(item).values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
        Msg.sendOk(player, "Anomaly withdrawn. Its abilities and passives are no longer active.");
        // No broadcast by design.
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return SUBS.stream().filter(s -> s.startsWith(prefix)).toList();
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("info") || args[0].equalsIgnoreCase("recipe")
                || args[0].equalsIgnoreCase("recipes"))) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return AnomalyType.ids().stream().filter(s -> s.startsWith(prefix)).toList();
        }
        return List.of();
    }
}
