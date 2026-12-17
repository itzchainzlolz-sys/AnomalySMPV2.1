package com.anomalysmp.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.CommandSender;

public final class Msg {

    private static final Component PREFIX = Component.empty()
            .append(Component.text("Anomaly", NamedTextColor.DARK_PURPLE, TextDecoration.BOLD))
            .append(Component.text(" » ", NamedTextColor.DARK_GRAY));

    private Msg() {}

    public static Component info(String text) {
        return PREFIX.append(Component.text(text, NamedTextColor.GRAY));
    }

    public static Component ok(String text) {
        return PREFIX.append(Component.text(text, NamedTextColor.GREEN));
    }

    public static Component err(String text) {
        return PREFIX.append(Component.text(text, NamedTextColor.RED));
    }

    public static void sendInfo(CommandSender s, String text) { s.sendMessage(info(text)); }

    public static void sendOk(CommandSender s, String text) { s.sendMessage(ok(text)); }

    public static void sendErr(CommandSender s, String text) { s.sendMessage(err(text)); }

    /** 75000 -> "1m 15s", 4200 -> "5s" (rounded up). */
    public static String duration(long millis) {
        long total = (Math.max(0, millis) + 999) / 1000;
        if (total >= 60) {
            return (total / 60) + "m " + String.format("%02d", total % 60) + "s";
        }
        return total + "s";
    }
}
