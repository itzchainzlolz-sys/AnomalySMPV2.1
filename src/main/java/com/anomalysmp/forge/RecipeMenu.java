package com.anomalysmp.forge;

import com.anomalysmp.anomaly.AnomalyType;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Read-only view of one recipe. Nothing in here can ever be taken. */
public final class RecipeMenu implements InventoryHolder {

    public static final int SIZE = 27;
    public static final int[] GRID = {2, 3, 4, 11, 12, 13, 20, 21, 22};
    public static final int ARROW = 14;
    public static final int RESULT = 15;
    public static final int BACK = 26;

    private final int forgeId;
    private final AnomalyType type;
    private final Inventory inventory;

    public RecipeMenu(int forgeId, AnomalyType type, Component title) {
        this.forgeId = forgeId;
        this.type = type;
        this.inventory = Bukkit.createInventory(this, SIZE, title);
    }

    public int forgeId() {
        return forgeId;
    }

    public AnomalyType type() {
        return type;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
