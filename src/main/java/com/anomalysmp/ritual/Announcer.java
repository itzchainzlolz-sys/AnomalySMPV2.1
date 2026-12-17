package com.anomalysmp.ritual;

import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.forge.Forge;
import com.anomalysmp.util.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.time.Duration;

/**
 * The ONLY server-wide announcements: ritual started, ritual completed, exclusive anomaly claimed.
 * Nothing else (withdrawals, drops, pickups, thefts, failed consumes, claimed-already) is ever broadcast.
 */
public final class Announcer {

    private static final Title.Times TIMES = Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofSeconds(1));

    public void ritualStarted(String playerName, AnomalyType type, Forge f, long durationMillis) {
        Component line = Component.text(playerName, NamedTextColor.WHITE, TextDecoration.BOLD)
                .append(Component.text(" has begun forging the ", NamedTextColor.GRAY))
                .append(Component.text(type.displayName() + " Anomaly", type.color(), TextDecoration.BOLD))
                .append(Component.text("!", NamedTextColor.GRAY));
        Component where = Component.text("Forge #" + f.id() + " at ", NamedTextColor.GRAY)
                .append(Component.text("X: " + f.x() + "  Y: " + f.y() + "  Z: " + f.z(), NamedTextColor.YELLOW, TextDecoration.BOLD));
        Component time = Component.text("Ready in ", NamedTextColor.GRAY)
                .append(Component.text(Msg.duration(durationMillis), NamedTextColor.GREEN, TextDecoration.BOLD));
        Bukkit.broadcast(Component.empty());
        Bukkit.broadcast(Component.text("✦ RITUAL STARTED ✦", NamedTextColor.DARK_PURPLE, TextDecoration.BOLD));
        Bukkit.broadcast(line);
        Bukkit.broadcast(where);
        Bukkit.broadcast(time);
        Bukkit.broadcast(Component.empty());
        Title title = Title.title(
                Component.text("RITUAL STARTED", NamedTextColor.DARK_PURPLE, TextDecoration.BOLD),
                Component.text(type.displayName() + "  ·  " + f.x() + " " + f.y() + " " + f.z(), type.color()), TIMES);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showTitle(title);
            p.playSound(p.getLocation(), "entity.wither.spawn", SoundCategory.MASTER, 0.5f, 0.7f);
        }
    }

    public void ritualCompleted(AnomalyType type, Forge f) {
        Bukkit.broadcast(Component.empty());
        Bukkit.broadcast(Component.text("✦ RITUAL COMPLETE ✦", NamedTextColor.GOLD, TextDecoration.BOLD));
        Bukkit.broadcast(Component.text("The ", NamedTextColor.GRAY)
                .append(Component.text(type.displayName() + " Anomaly", type.color(), TextDecoration.BOLD))
                .append(Component.text(" has spawned above the Anomaly Forge at ", NamedTextColor.GRAY))
                .append(Component.text(f.x() + ", " + f.y() + ", " + f.z(), NamedTextColor.YELLOW, TextDecoration.BOLD))
                .append(Component.text(". Claim it!", NamedTextColor.GRAY)));
        Bukkit.broadcast(Component.empty());
        Title title = Title.title(
                Component.text("ANOMALY SPAWNED", NamedTextColor.GOLD, TextDecoration.BOLD),
                Component.text(type.displayName() + "  ·  " + f.x() + " " + f.y() + " " + f.z(), type.color()), TIMES);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showTitle(title);
            p.playSound(p.getLocation(), "ui.toast.challenge_complete", SoundCategory.MASTER, 0.9f, 1.0f);
            p.playSound(p.getLocation(), "entity.lightning_bolt.thunder", SoundCategory.MASTER, 0.4f, 0.8f);
        }
    }

    public void exclusiveClaimed(String playerName, AnomalyType type) {
        Bukkit.broadcast(Component.empty());
        Bukkit.broadcast(Component.text("★ EXCLUSIVE ANOMALY CLAIMED ★", NamedTextColor.GOLD, TextDecoration.BOLD));
        Bukkit.broadcast(Component.text(playerName, NamedTextColor.WHITE, TextDecoration.BOLD)
                .append(Component.text(" completed the trial and claimed the exclusive ", NamedTextColor.GRAY))
                .append(Component.text(type.displayName() + " Anomaly", type.color(), TextDecoration.BOLD))
                .append(Component.text("!", NamedTextColor.GRAY)));
        Bukkit.broadcast(Component.empty());
        Title title = Title.title(
                Component.text("EXCLUSIVE CLAIMED", NamedTextColor.GOLD, TextDecoration.BOLD),
                Component.text(playerName + "  ·  " + type.displayName(), type.color()), TIMES);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showTitle(title);
            p.playSound(p.getLocation(), "ui.toast.challenge_complete", SoundCategory.MASTER, 1.0f, 0.8f);
        }
    }
}
