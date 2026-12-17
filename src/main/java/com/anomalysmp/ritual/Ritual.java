package com.anomalysmp.ritual;

import com.anomalysmp.anomaly.AnomalyType;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.UUID;

/** Runtime state of one ritual. The countdown only advances while the server is running. */
public final class Ritual {

    final int forgeId;
    final UUID crafter;
    final String crafterName;
    final AnomalyType type;
    /** Pre-generated so a crash around completion can never produce a differently-serialled duplicate. */
    final String serial;
    final long totalMillis;
    final List<ItemStack> ingredients;

    long deadlineNano;
    BossBar bar;
    UUID textDisplay;
    boolean completing;

    Ritual(int forgeId, UUID crafter, String crafterName, AnomalyType type, String serial,
           long totalMillis, long remainingMillis, List<ItemStack> ingredients) {
        this.forgeId = forgeId;
        this.crafter = crafter;
        this.crafterName = crafterName;
        this.type = type;
        this.serial = serial;
        this.totalMillis = totalMillis;
        this.ingredients = ingredients;
        this.deadlineNano = System.nanoTime() + remainingMillis * 1_000_000L;
    }

    public int forgeId() {
        return forgeId;
    }

    public AnomalyType type() {
        return type;
    }

    public String crafterName() {
        return crafterName;
    }

    public long remainingMillis() {
        return Math.max(0L, (deadlineNano - System.nanoTime()) / 1_000_000L);
    }
}
