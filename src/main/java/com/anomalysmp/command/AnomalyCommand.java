package com.anomalysmp.command;

import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.challenge.ChallengeManager;
import com.anomalysmp.combat.CombatTracker;
import com.anomalysmp.cooldown.CooldownManager;
import com.anomalysmp.item.AnomalyItems;
import com.anomalysmp.ownership.OwnershipManager;
import com.anomalysmp.util.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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

    private static final List<String> SUBS = List.of("info", "cooldowns", "withdraw", "challenges");

    private final AnomalyItems items;
    private final OwnershipManager ownership;
    private final CooldownManager cooldowns;
    private final CombatTracker combat;
    private final ChallengeManager challenges;

    public AnomalyCommand(AnomalyItems items, OwnershipManager ownership,
                          CooldownManager cooldowns, CombatTracker combat, ChallengeManager challenges) {
        this.items = items;
        this.ownership = ownership;
        this.cooldowns = cooldowns;
        this.combat = combat;
        this.challenges = challenges;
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
            case "info" -> info(player);
            case "cooldowns" -> cooldownList(player);
            case "withdraw" -> withdraw(player);
            case "challenges" -> challenges.describe(player);
            default -> Msg.sendErr(player, "Usage: /anomaly [info|cooldowns|withdraw|challenges]");
        }
        return true;
    }

    private void summary(Player player) {
        Optional<AnomalyStamp> owned = ownership.get(player.getUniqueId());
        if (owned.isEmpty()) {
            Msg.sendInfo(player, "You have no anomaly. Craft one at the Anomaly Forge.");
        } else {
            AnomalyStamp s = owned.get();
            player.sendMessage(Msg.info("Active anomaly: ")
                    .append(Component.text(s.type().displayName() + " (" + s.variant().displayName() + ")", s.type().color())));
        }
        Msg.sendInfo(player, "Commands: /anomaly info | cooldowns | withdraw | challenges, /ability 1|2");
    }

    private void info(Player player) {
        Optional<AnomalyStamp> owned = ownership.get(player.getUniqueId());
        if (owned.isEmpty()) {
            Msg.sendErr(player, "You don't have an anomaly.");
            return;
        }
        AnomalyStamp s = owned.get();
        AnomalyType t = s.type();
        player.sendMessage(Msg.info("").append(Component.text(
                t.displayName() + " — " + s.variant().displayName(), t.color())));
        for (int i = 1; i <= 2; i++) {
            player.sendMessage(Component.text("  /ability " + i + " ", NamedTextColor.DARK_GRAY)
                    .append(Component.text(t.abilityName(i), t.color()))
                    .append(Component.text(" (" + cooldowns.baseSeconds(s, i) + "s cooldown)", NamedTextColor.GRAY)));
        }
        for (String passive : t.passives()) {
            player.sendMessage(Component.text("  • " + passive, NamedTextColor.GRAY));
        }
    }

    private void cooldownList(Player player) {
        Optional<AnomalyStamp> owned = ownership.get(player.getUniqueId());
        if (owned.isEmpty()) {
            Msg.sendErr(player, "You don't have an anomaly.");
            return;
        }
        AnomalyStamp s = owned.get();
        for (int i = 1; i <= 2; i++) {
            long left = cooldowns.remainingMillis(s.serial(), i);
            Component state = left == 0
                    ? Component.text("READY", NamedTextColor.GREEN)
                    : Component.text(Msg.duration(left), NamedTextColor.RED);
            player.sendMessage(Msg.info("").append(
                    Component.text(s.type().abilityName(i) + ": ", s.type().color())).append(state));
        }
    }

    private void withdraw(Player player) {
        if (!ownership.has(player.getUniqueId())) {
            Msg.sendErr(player, "You don't have an anomaly to withdraw.");
            return;
        }
        if (combat.isTagged(player)) {
            Msg.sendErr(player, "You can't withdraw while in combat (" + Msg.duration(combat.remainingMillis(player)) + ").");
            return;
        }
        Optional<AnomalyStamp> released = ownership.release(player.getUniqueId());
        if (released.isEmpty()) return;

        // Same type, variant AND serial: regular/exclusive is preserved and cooldowns stay attached.
        ItemStack item = items.create(released.get());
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
        return List.of();
    }
}
