package com.anomalysmp.forge;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Read-only list of every anomaly, opened by /anomaly recipe. */
public final class RecipeBrowserMenu implements InventoryHolder {

    public static final int SIZE = 36;
    /** One slot per anomaly, in enum order (two rows of five). */
    public static final int[] SLOTS = {11, 12, 13, 14, 15, 20, 21, 22, 23, 24};

    /** @return index into AnomalyType.values(), or -1 */
    public static int indexOf(int slot) {
        for (int i = 0; i < SLOTS.length; i++) {
            if (SLOTS[i] == slot) return i;
        }
        return -1;
    }

    private final Inventory inventory;

    public RecipeBrowserMenu(Component title) {
        this.inventory = Bukkit.createInventory(this, SIZE, title);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
