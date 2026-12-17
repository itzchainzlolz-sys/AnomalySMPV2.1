package com.anomalysmp.forge;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Read-only list of the nine anomalies, opened by /anomaly recipe. Slots 9..17 hold one anomaly each. */
public final class RecipeBrowserMenu implements InventoryHolder {

    public static final int SIZE = 27;
    public static final int FIRST = 9;

    private final Inventory inventory;

    public RecipeBrowserMenu(Component title) {
        this.inventory = Bukkit.createInventory(this, SIZE, title);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
