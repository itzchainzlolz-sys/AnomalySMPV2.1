package com.anomalysmp.forge;

import com.anomalysmp.AnomalySMP;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

/** The placeable Anomaly Forge item (admins only can place it). */
public final class ForgeItems {

    private final AnomalySMP plugin;
    private final NamespacedKey markerKey;

    public ForgeItems(AnomalySMP plugin) {
        this.plugin = plugin;
        this.markerKey = new NamespacedKey(plugin, "forge_item");
    }

    public ItemStack create() {
        ItemStack item = new ItemStack(Material.BARRIER);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Anomaly Forge", NamedTextColor.DARK_PURPLE, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("Place to create an Anomaly Forge.", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                Component.text("Admins only.", NamedTextColor.RED).decoration(TextDecoration.ITALIC, false)));
        meta.setMaxStackSize(1);
        if (plugin.settings().useCustomModels()) {
            meta.setItemModel(new NamespacedKey("anomalysmp", "forge"));
        }
        meta.getPersistentDataContainer().set(markerKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isForgeItem(ItemStack item) {
        if (item == null || item.getType() != Material.BARRIER || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(markerKey, PersistentDataType.BYTE);
    }
}
