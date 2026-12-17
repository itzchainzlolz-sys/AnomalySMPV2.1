package com.anomalysmp.forge;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** The main Forge GUI: a 3x3 crafting grid, a recipe preview, a ritual button and the nine recipe icons. */
public final class ForgeMenu implements InventoryHolder {

    public static final int SIZE = 54;
    public static final int[] GRID = {10, 11, 12, 19, 20, 21, 28, 29, 30};
    public static final int PREVIEW = 23;
    public static final int BUTTON = 25;
    public static final int RECIPE_START = 45;   // 45..53 -> the nine anomalies

    private final int forgeId;
    private final Inventory inventory;

    public ForgeMenu(int forgeId, Component title) {
        this.forgeId = forgeId;
        this.inventory = Bukkit.createInventory(this, SIZE, title);
    }

    public int forgeId() {
        return forgeId;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    /** @return index 0..8 within the grid, or -1 */
    public static int gridIndex(int slot) {
        for (int i = 0; i < GRID.length; i++) {
            if (GRID[i] == slot) return i;
        }
        return -1;
    }
}
