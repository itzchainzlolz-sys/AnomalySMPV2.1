package com.anomalysmp.command;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.anomaly.Variant;
import com.anomalysmp.forge.Forge;
import com.anomalysmp.ritual.Ritual;
import com.anomalysmp.util.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class AnomalyAdminCommand implements CommandExecutor, TabCompleter {

    private static final String PERM = "anomalysmp.admin";
    private static final List<String> SUBS =
            List.of("give", "set", "remove", "reset", "cooldown", "advancement", "ritual", "reload", "forge", "textures", "voidfall");

    private final AnomalySMP plugin;

    public AnomalyAdminCommand(AnomalySMP plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERM)) {
            Msg.sendErr(sender, "You don't have permission to do that.");
            return true;
        }
        if (args.length == 0) {
            usage(sender);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "give" -> give(sender, args);
            case "set" -> set(sender, args);
            case "remove" -> remove(sender, args, false);
            case "reset" -> remove(sender, args, true);
            case "cooldown" -> cooldown(sender, args);
            case "advancement" -> advancement(sender, args);
            case "ritual" -> ritual(sender, args);
            case "forge" -> forge(sender, args);
            case "textures" -> textures(sender);
            case "voidfall" -> {
                if (args.length != 3 || !args[1].equalsIgnoreCase("give")) {
                    Msg.sendErr(sender, "Usage: /anomalyadmin voidfall give <player>");
                } else {
                    Player target = player(sender, args[2]);
                    if (target != null) {
                        giveItem(target, plugin.voidfall().create());
                        Msg.sendOk(sender, "Gave " + target.getName() + " the Voidfall mace.");
                    }
                }
            }
            case "reload" -> {
                plugin.settings().reload();
                plugin.challenges().loadDefinitions();
                Msg.sendOk(sender, "Configuration reloaded. (HUD refresh interval and resource-pack mode changes "
                        + "apply to new items/forges; restart to re-time the HUD.)");
            }
            default -> usage(sender);
        }
        return true;
    }

    private void usage(CommandSender sender) {
        Msg.sendInfo(sender, "/anomalyadmin give|set <player> <anomaly> <variant>");
        Msg.sendInfo(sender, "/anomalyadmin remove|reset <player>");
        Msg.sendInfo(sender, "/anomalyadmin cooldown <player> <ability> <seconds>");
        Msg.sendInfo(sender, "/anomalyadmin advancement reset <anomaly> | status");
        Msg.sendInfo(sender, "/anomalyadmin ritual start <anomaly> <player> | cancel [forgeId]");
        Msg.sendInfo(sender, "/anomalyadmin forge give <player> | remove | list | teleport <id>");
        Msg.sendInfo(sender, "/anomalyadmin voidfall give <player>   (the custom mace)");
        Msg.sendInfo(sender, "/anomalyadmin textures   (lists every texture / model id)");
        Msg.sendInfo(sender, "/anomalyadmin reload");
    }

    // ------------------------------------------------------------ player anomaly commands

    private void give(CommandSender sender, String[] args) {
        if (args.length != 4) {
            Msg.sendErr(sender, "Usage: /anomalyadmin give <player> <anomaly> <variant>");
            return;
        }
        Player target = player(sender, args[1]);
        AnomalyType type = type(sender, args[2]);
        Variant variant = variant(sender, args[3]);
        if (target == null || type == null || variant == null) return;

        if (variant == Variant.EXCLUSIVE && plugin.challenges().hasExclusive(type)) {
            Msg.sendErr(sender, "The " + type.displayName() + " exclusive already exists (only one may exist). "
                    + "Run /anomalyadmin advancement reset " + type.id() + " first.");
            return;
        }
        AnomalyStamp stamp = plugin.items().newStamp(type, variant);
        if (variant == Variant.EXCLUSIVE) plugin.challenges().registerAdminExclusive(type, stamp.serial(), sender.getName());
        giveItem(target, plugin.items().create(stamp));
        Msg.sendOk(sender, "Gave " + target.getName() + " a " + variant.displayName() + " " + type.displayName() + " anomaly item.");
    }

    private void set(CommandSender sender, String[] args) {
        if (args.length != 4) {
            Msg.sendErr(sender, "Usage: /anomalyadmin set <player> <anomaly> <variant>");
            return;
        }
        Player target = player(sender, args[1]);
        AnomalyType type = type(sender, args[2]);
        Variant variant = variant(sender, args[3]);
        if (target == null || type == null || variant == null) return;

        if (variant == Variant.EXCLUSIVE && plugin.challenges().hasExclusive(type)) {
            Msg.sendErr(sender, "The " + type.displayName() + " exclusive already exists (only one may exist). "
                    + "Run /anomalyadmin advancement reset " + type.id() + " first.");
            return;
        }
        AnomalyStamp stamp = plugin.items().newStamp(type, variant);
        if (variant == Variant.EXCLUSIVE) plugin.challenges().registerAdminExclusive(type, stamp.serial(), sender.getName());
        plugin.ownership().force(target.getUniqueId(), stamp).ifPresent(plugin.challenges()::exclusiveDestroyed);
        Msg.sendOk(sender, target.getName() + " now holds the " + variant.displayName() + " " + type.displayName() + " anomaly.");
    }

    private void remove(CommandSender sender, String[] args, boolean reset) {
        if (args.length != 2) {
            Msg.sendErr(sender, "Usage: /anomalyadmin " + (reset ? "reset" : "remove") + " <player>");
            return;
        }
        Player target = player(sender, args[1]);
        if (target == null) return;

        Optional<AnomalyStamp> removed = plugin.ownership().destroy(target.getUniqueId());
        removed.ifPresent(plugin.challenges()::exclusiveDestroyed);
        if (reset) plugin.combat().clear(target);
        if (removed.isEmpty() && !reset) {
            Msg.sendErr(sender, target.getName() + " has no anomaly.");
            return;
        }
        Msg.sendOk(sender, (reset ? "Reset " : "Removed the anomaly of ") + target.getName() + ".");
    }

    private void cooldown(CommandSender sender, String[] args) {
        if (args.length != 4) {
            Msg.sendErr(sender, "Usage: /anomalyadmin cooldown <player> <ability> <seconds>");
            return;
        }
        Player target = player(sender, args[1]);
        if (target == null) return;
        Optional<AnomalyStamp> owned = plugin.ownership().get(target.getUniqueId());
        if (owned.isEmpty()) {
            Msg.sendErr(sender, target.getName() + " has no anomaly.");
            return;
        }
        AnomalyStamp stamp = owned.get();
        int index = abilityIndex(stamp.type(), args[2]);
        if (index == 0) {
            Msg.sendErr(sender, "Unknown ability. Use 1, 2 or an ability name like "
                    + toKey(stamp.type().abilityName(1)) + ".");
            return;
        }
        long seconds;
        try {
            seconds = Long.parseLong(args[3]);
        } catch (NumberFormatException ex) {
            Msg.sendErr(sender, "Seconds must be a whole number.");
            return;
        }
        if (seconds < 0) {
            Msg.sendErr(sender, "Seconds can't be negative.");
            return;
        }
        plugin.cooldowns().setRemaining(stamp.serial(), index, seconds);
        Msg.sendOk(sender, "Set " + stamp.type().abilityName(index) + " cooldown for " + target.getName() + " to " + seconds + "s.");
    }

    // ------------------------------------------------------------ advancement

    private void advancement(CommandSender sender, String[] args) {
        if (args.length >= 2 && args[1].equalsIgnoreCase("status")) {
            plugin.challenges().status(sender);
            return;
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("reset")) {
            AnomalyType t = type(sender, args[2]);
            if (t == null) return;
            plugin.challenges().reset(t);
            Msg.sendOk(sender, "Reset the " + t.displayName() + " exclusive: claim cleared and all player progress wiped.");
            return;
        }
        Msg.sendErr(sender, "Usage: /anomalyadmin advancement reset <anomaly> | status");
    }

    // ------------------------------------------------------------ ritual

    private void ritual(CommandSender sender, String[] args) {
        if (args.length >= 2 && args[1].equalsIgnoreCase("start")) {
            if (args.length != 4) {
                Msg.sendErr(sender, "Usage: /anomalyadmin ritual start <anomaly> <player>");
                return;
            }
            AnomalyType type = type(sender, args[2]);
            Player target = player(sender, args[3]);
            if (type == null || target == null) return;
            Location ref = sender instanceof Player sp ? sp.getLocation() : target.getLocation();
            Optional<Forge> forge = plugin.forges().nearest(ref, 1.0E7);
            if (forge.isEmpty()) {
                Msg.sendErr(sender, "There is no Forge in that world. Use /anomalyadmin forge give <player>.");
                return;
            }
            if (!plugin.rituals().start(forge.get(), type, target.getUniqueId(), target.getName(), List.of())) {
                Msg.sendErr(sender, "Forge #" + forge.get().id() + " already has a ritual running.");
                return;
            }
            Msg.sendOk(sender, "Started a " + type.displayName() + " ritual at Forge #" + forge.get().id() + " for " + target.getName() + ".");
            return;
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("cancel")) {
            cancelRitual(sender, args);
            return;
        }
        Msg.sendErr(sender, "Usage: /anomalyadmin ritual start <anomaly> <player> | cancel [forgeId]");
    }

    private void cancelRitual(CommandSender sender, String[] args) {
        Integer forgeId = null;
        if (args.length >= 3) {
            try {
                forgeId = Integer.parseInt(args[2]);
            } catch (NumberFormatException ex) {
                Msg.sendErr(sender, "Forge id must be a number.");
                return;
            }
        } else if (sender instanceof Player p) {
            double best = Double.MAX_VALUE;
            for (Ritual r : plugin.rituals().all()) {
                Optional<Forge> f = plugin.forges().byId(r.forgeId());
                if (f.isEmpty() || f.get().world() == null || !f.get().world().equals(p.getWorld())) continue;
                double d = f.get().base().distanceSquared(p.getLocation());
                if (d < best) {
                    best = d;
                    forgeId = r.forgeId();
                }
            }
        }
        if (forgeId == null) {
            List<Ritual> all = plugin.rituals().all();
            if (all.size() == 1) {
                forgeId = all.get(0).forgeId();
            } else if (all.isEmpty()) {
                Msg.sendErr(sender, "There are no active rituals.");
                return;
            } else {
                Msg.sendErr(sender, "Several rituals are active; specify the forge id: /anomalyadmin ritual cancel <forgeId>");
                return;
            }
        }
        if (plugin.rituals().cancel(forgeId)) {
            Msg.sendOk(sender, "Cancelled the ritual at Forge #" + forgeId + ". The ingredients were dropped at the Forge.");
        } else {
            Msg.sendErr(sender, "Forge #" + forgeId + " has no active ritual.");
        }
    }

    // ------------------------------------------------------------ forge

    private void forge(CommandSender sender, String[] args) {
        if (args.length < 2) {
            Msg.sendErr(sender, "Usage: /anomalyadmin forge give <player> | remove | list | teleport <id> | open");
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "give" -> {
                if (args.length != 3) {
                    Msg.sendErr(sender, "Usage: /anomalyadmin forge give <player>");
                    return;
                }
                Player target = player(sender, args[2]);
                if (target == null) return;
                giveItem(target, plugin.forgeItems().create());
                Msg.sendOk(sender, "Gave " + target.getName() + " an Anomaly Forge. Only admins can place it.");
            }
            case "remove" -> forgeRemove(sender);
            case "list" -> forgeList(sender);
            case "open" -> {
                if (!(sender instanceof Player p)) {
                    Msg.sendErr(sender, "Only players can open the Forge window.");
                    return;
                }
                Optional<Forge> f = plugin.forges().nearest(p.getLocation(), 1.0E7);
                if (f.isEmpty()) {
                    Msg.sendErr(sender, "There is no Forge yet. /anomalyadmin forge give <player>");
                } else {
                    plugin.menus().open(p, f.get());
                }
            }
            case "teleport" -> {
                if (!(sender instanceof Player p)) {
                    Msg.sendErr(sender, "Only players can teleport.");
                    return;
                }
                if (args.length != 3) {
                    Msg.sendErr(sender, "Usage: /anomalyadmin forge teleport <id>");
                    return;
                }
                try {
                    Optional<Forge> f = plugin.forges().byId(Integer.parseInt(args[2]));
                    if (f.isEmpty() || f.get().world() == null) {
                        Msg.sendErr(sender, "No loaded Forge with that id.");
                        return;
                    }
                    p.teleport(f.get().base().add(0, 1.05, 0));
                    Msg.sendOk(sender, "Teleported to Forge #" + f.get().id() + ".");
                } catch (NumberFormatException ex) {
                    Msg.sendErr(sender, "Forge id must be a number.");
                }
            }
            default -> Msg.sendErr(sender, "Usage: /anomalyadmin forge give <player> | remove | list | teleport <id> | open");
        }
    }

    private void forgeRemove(CommandSender sender) {
        if (!(sender instanceof Player p)) {
            Msg.sendErr(sender, "Look at (or stand near) the Forge you want to remove; this needs a player.");
            return;
        }
        Optional<Forge> target = Optional.empty();
        RayTraceResult r = p.getWorld().rayTraceBlocks(p.getEyeLocation(), p.getEyeLocation().getDirection(), 8,
                FluidCollisionMode.NEVER, false);
        if (r != null && r.getHitBlock() != null) target = plugin.forges().at(r.getHitBlock());
        if (target.isEmpty()) target = plugin.forges().nearest(p.getLocation(), 8);
        if (target.isEmpty()) {
            Msg.sendErr(sender, "No Forge within 8 blocks. Look at it or stand next to it.");
            return;
        }
        Forge f = target.get();
        if (plugin.rituals().isActive(f.id())) {
            Msg.sendErr(sender, "Forge #" + f.id() + " has a ritual running. Cancel it first: /anomalyadmin ritual cancel " + f.id());
            return;
        }
        plugin.forges().remove(f);
        Msg.sendOk(sender, "Removed Forge #" + f.id() + ".");
    }

    private void forgeList(CommandSender sender) {
        Collection<Forge> all = plugin.forges().all();
        if (all.isEmpty()) {
            Msg.sendInfo(sender, "There are no Forges yet. /anomalyadmin forge give <player>");
            return;
        }
        Msg.sendInfo(sender, all.size() + " Forge(s):");
        for (Forge f : all) {
            String world = f.world() == null ? "(world not loaded)" : f.world().getName();
            String busy = plugin.rituals().isActive(f.id()) ? " [ritual]" : "";
            sender.sendMessage(Component.text("  #" + f.id() + " " + world + " " + f.x() + " " + f.y() + " " + f.z() + busy,
                            NamedTextColor.YELLOW)
                    .clickEvent(ClickEvent.runCommand("/anomalyadmin forge teleport " + f.id())));
        }
    }

    /** Every id a resource pack author needs. */
    private void textures(CommandSender sender) {
        Msg.sendInfo(sender, "Texture ids (edit assets/anomalysmp/textures/item/<name>.png in the resource pack):");
        for (AnomalyType t : AnomalyType.values()) {
            for (Variant v : Variant.values()) {
                String path = com.anomalysmp.Settings.modelPath(t, v);
                sender.sendMessage(Component.text("  " + t.displayName() + " " + v.displayName() + ": ", t.color())
                        .append(Component.text("item_model anomalysmp:" + path + "  |  custom_model_data "
                                + plugin.settings().customModelData(t, v) + "  |  textures/item/" + path + ".png",
                                NamedTextColor.GRAY)));
            }
        }
        Msg.sendInfo(sender, "Voidfall mace: item_model anomalysmp:voidfall  |  custom_model_data "
                + plugin.settings().customModelDataVoidfall() + "  |  textures/item/voidfall.png");
        Msg.sendInfo(sender, "Forge: item_model anomalysmp:forge  |  models/block/forge.json");
    }

    // ------------------------------------------------------------ helpers

    private void giveItem(Player target, ItemStack item) {
        for (ItemStack leftover : target.getInventory().addItem(item).values()) {
            target.getWorld().dropItemNaturally(target.getLocation(), leftover);
        }
    }

    private Player player(CommandSender sender, String name) {
        Player p = Bukkit.getPlayerExact(name);
        if (p == null) Msg.sendErr(sender, "Player '" + name + "' is not online.");
        return p;
    }

    private AnomalyType type(CommandSender sender, String id) {
        AnomalyType t = AnomalyType.fromId(id);
        if (t == null) Msg.sendErr(sender, "Unknown anomaly '" + id + "'. Options: " + String.join(", ", AnomalyType.ids()));
        return t;
    }

    private Variant variant(CommandSender sender, String id) {
        Variant v = Variant.fromId(id);
        if (v == null) Msg.sendErr(sender, "Unknown variant '" + id + "'. Options: " + String.join(", ", Variant.ids()));
        return v;
    }

    /** @return 1, 2, or 0 if not recognised */
    private int abilityIndex(AnomalyType type, String arg) {
        if (arg.equals("1")) return 1;
        if (arg.equals("2")) return 2;
        String a = arg.toLowerCase(Locale.ROOT);
        for (int i = 1; i <= 2; i++) {
            if (toKey(type.abilityName(i)).equals(a)) return i;
        }
        return 0;
    }

    private static String toKey(String abilityName) {
        return abilityName.toLowerCase(Locale.ROOT).replace(' ', '_');
    }

    // ------------------------------------------------------------ tab completion

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(PERM)) return List.of();
        if (args.length == 1) return filter(SUBS, args[0]);

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "give", "set" -> {
                if (args.length == 2) return filter(onlineNames(), args[1]);
                if (args.length == 3) return filter(AnomalyType.ids(), args[2]);
                if (args.length == 4) return filter(Variant.ids(), args[3]);
            }
            case "remove", "reset" -> {
                if (args.length == 2) return filter(onlineNames(), args[1]);
            }
            case "cooldown" -> {
                if (args.length == 2) return filter(onlineNames(), args[1]);
                if (args.length == 3) {
                    List<String> options = new ArrayList<>(List.of("1", "2"));
                    Player target = Bukkit.getPlayerExact(args[1]);
                    if (target != null) {
                        plugin.ownership().get(target.getUniqueId()).ifPresent(s -> {
                            options.add(toKey(s.type().abilityName(1)));
                            options.add(toKey(s.type().abilityName(2)));
                        });
                    }
                    return filter(options, args[2]);
                }
                if (args.length == 4) return filter(List.of("0", "30", "60", "120"), args[3]);
            }
            case "advancement" -> {
                if (args.length == 2) return filter(List.of("reset", "status"), args[1]);
                if (args.length == 3 && args[1].equalsIgnoreCase("reset")) return filter(AnomalyType.ids(), args[2]);
            }
            case "ritual" -> {
                if (args.length == 2) return filter(List.of("start", "cancel"), args[1]);
                if (args.length == 3 && args[1].equalsIgnoreCase("start")) return filter(AnomalyType.ids(), args[2]);
                if (args.length == 4 && args[1].equalsIgnoreCase("start")) return filter(onlineNames(), args[3]);
                if (args.length == 3 && args[1].equalsIgnoreCase("cancel")) {
                    return filter(plugin.rituals().all().stream().map(r -> String.valueOf(r.forgeId())).toList(), args[2]);
                }
            }
            case "voidfall" -> {
                if (args.length == 2) return filter(List.of("give"), args[1]);
                if (args.length == 3) return filter(onlineNames(), args[2]);
            }
            case "forge" -> {
                if (args.length == 2) return filter(List.of("give", "remove", "list", "teleport", "open"), args[1]);
                if (args.length == 3 && args[1].equalsIgnoreCase("give")) return filter(onlineNames(), args[2]);
                if (args.length == 3 && args[1].equalsIgnoreCase("teleport")) {
                    return filter(plugin.forges().all().stream().map(f -> String.valueOf(f.id())).toList(), args[2]);
                }
            }
            default -> { }
        }
        return List.of();
    }

    private static List<String> onlineNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
    }

    private static List<String> filter(Collection<String> options, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(p)).toList();
    }
}
