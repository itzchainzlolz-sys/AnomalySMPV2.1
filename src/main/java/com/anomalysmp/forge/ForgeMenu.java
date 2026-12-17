package com.anomalysmp.forge;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/**
 * The Forge GUI. WORKBENCH style is a real crafting-table window (3x3 grid + result slot) that only ever
 * crafts anomalies. CHEST style is a 54-slot layout with a preview, a ritual button and the recipe icons.
 */
public final class ForgeMenu implements InventoryHolder {

    public enum Style { WORKBENCH, CHEST }

    public static final int[] CHEST_GRID = {10, 11, 12, 19, 20, 21, 28, 29, 30};
    public static final int[] WORKBENCH_GRID = {1, 2, 3, 4, 5, 6, 7, 8, 9};
    public static final int CHEST_SIZE = 54;
    public static final int CHEST_PREVIEW = 23;
    public static final int CHEST_BUTTON = 25;
    public static final int CHEST_RECIPE_START = 45;   // 45..53 -> the nine anomalies
    public static final int WORKBENCH_RESULT = 0;

    private final int forgeId;
    private final Style style;
    private final Inventory inventory;

    public ForgeMenu(int forgeId, Component title, Style style) {
        this.forgeId = forgeId;
        this.style = style;
        this.inventory = style == Style.WORKBENCH
                ? Bukkit.createInventory(this, InventoryType.WORKBENCH, title)
                : Bukkit.createInventory(this, CHEST_SIZE, title);
    }

    public int forgeId() {
        return forgeId;
    }

    public Style style() {
        return style;
    }

    public boolean isWorkbench() {
        return style == Style.WORKBENCH;
    }

    public int[] grid() {
        return isWorkbench() ? WORKBENCH_GRID : CHEST_GRID;
    }

    /** Slot that shows the recognised anomaly. */
    public int previewSlot() {
        return isWorkbench() ? WORKBENCH_RESULT : CHEST_PREVIEW;
    }

    /** Slot that starts the ritual when clicked (the result slot in workbench style). */
    public int buttonSlot() {
        return isWorkbench() ? WORKBENCH_RESULT : CHEST_BUTTON;
    }

    /** @return index 0..8 within the grid, or -1 */
    public int gridIndex(int slot) {
        int[] g = grid();
        for (int i = 0; i < g.length; i++) {
            if (g[i] == slot) return i;
        }
        return -1;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
