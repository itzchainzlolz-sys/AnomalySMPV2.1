package com.anomalysmp.forge;

import com.anomalysmp.AnomalySMP;
import com.anomalysmp.anomaly.AnomalyRecipes;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.anomaly.Variant;
import com.anomalysmp.util.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Builds and drives the Forge GUIs and the recipe viewers. Every click in these menus is cancelled and handled
 * explicitly, so menu items can never be taken and each grid slot can only ever hold a single item.
 */
public final class ForgeMenuManager {

    private final AnomalySMP plugin;

    public ForgeMenuManager(AnomalySMP plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------ opening

    public void open(Player player, Forge forge) {
        boolean chest = "chest".equalsIgnoreCase(plugin.settings().str("forge.gui", "workbench"));
        ForgeMenu menu = new ForgeMenu(forge.id(),
                Component.text("Anomaly Forge", NamedTextColor.DARK_PURPLE, TextDecoration.BOLD),
                chest ? ForgeMenu.Style.CHEST : ForgeMenu.Style.WORKBENCH);
        if (!menu.isWorkbench()) decorate(menu);
        refresh(menu);
        player.openInventory(menu.getInventory());
        player.playSound(player.getLocation(), "block.enchantment_table.use", SoundCategory.BLOCKS, 0.8f, 0.8f);
        if (menu.isWorkbench()) {
            player.sendMessage(Msg.info("Place one item per slot. Recipes: /anomaly recipe"));
        }
    }

    /** /anomaly recipe */
    public void openBrowser(Player player) {
        RecipeBrowserMenu menu = new RecipeBrowserMenu(
                Component.text("Anomaly Recipes", NamedTextColor.DARK_PURPLE, TextDecoration.BOLD));
        Inventory inv = menu.getInventory();
        fill(inv, RecipeBrowserMenu.SIZE);
        for (int i = 0; i < AnomalyType.values().length && i < RecipeBrowserMenu.SLOTS.length; i++) {
            inv.setItem(RecipeBrowserMenu.SLOTS[i], recipeIcon(AnomalyType.values()[i]));
        }
        player.openInventory(inv);
    }

    private void decorate(ForgeMenu menu) {
        Inventory inv = menu.getInventory();
        ItemStack filler = filler();
        for (int i = 0; i < ForgeMenu.CHEST_SIZE; i++) {
            if (menu.gridIndex(i) < 0) inv.setItem(i, filler);
        }
        inv.setItem(4, named(Material.ENCHANTING_TABLE, Component.text("Anomaly Forge", NamedTextColor.LIGHT_PURPLE)
                .decoration(TextDecoration.ITALIC, false),
                gray("Place one item in each slot."), gray("The layout must match a recipe exactly."),
                gray("Click an anomaly below to see its recipe.")));
        inv.setItem(24, named(Material.ARROW, Component.text("→", NamedTextColor.GRAY)));
        for (int i = 0; i < AnomalyType.values().length; i++) {
            inv.setItem(ForgeMenu.CHEST_RECIPE_START + i, recipeIcon(AnomalyType.values()[i]));
        }
    }

    private ItemStack recipeIcon(AnomalyType t) {
        Material[] layout = AnomalyRecipes.layout(t);
        List<Component> lore = new ArrayList<>();
        lore.add(gray("Ingredients (3x3):"));
        for (int row = 0; row < 3; row++) {
            String line = AnomalyRecipes.pretty(layout[row * 3]) + " | "
                    + AnomalyRecipes.pretty(layout[row * 3 + 1]) + " | "
                    + AnomalyRecipes.pretty(layout[row * 3 + 2]);
            lore.add(Component.text(" " + line, NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false));
        }
        lore.add(Component.empty());
        lore.add(Component.text("Click to view the layout.", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
        return plugin.items().createIcon(t, Variant.REGULAR, lore);
    }

    // ------------------------------------------------------------ state

    public ItemStack[] readGrid(ForgeMenu menu) {
        int[] grid = menu.grid();
        ItemStack[] out = new ItemStack[9];
        for (int i = 0; i < 9; i++) out[i] = menu.getInventory().getItem(grid[i]);
        return out;
    }

    public Optional<AnomalyType> match(ForgeMenu menu) {
        Material[] mats = new Material[9];
        ItemStack[] grid = readGrid(menu);
        for (int i = 0; i < 9; i++) {
            ItemStack s = grid[i];
            if (s == null || s.getType().isAir()) {
                mats[i] = Material.AIR;
            } else if (s.getAmount() != 1 || plugin.items().isTagged(s)) {
                return Optional.empty();
            } else if (plugin.settings().flag("forge.require-unmodified-ingredients", false) && !isPlain(s)) {
                return Optional.empty();
            } else {
                mats[i] = s.getType();
            }
        }
        return AnomalyRecipes.match(mats);
    }

    private boolean isPlain(ItemStack s) {
        ItemStack copy = s.clone();
        if (copy.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable d) {
            d.setDamage(0);
            copy.setItemMeta(d);
        }
        return copy.isSimilar(new ItemStack(s.getType()));
    }

    /** What the result / preview slot should show right now (null = nothing). Used by the workbench GUI too. */
    public ItemStack resultFor(ForgeMenu menu) {
        if (plugin.rituals().isActive(menu.forgeId())) {
            long left = plugin.rituals().remainingMillis(menu.forgeId());
            return named(Material.CLOCK, Component.text("Ritual in progress", NamedTextColor.RED).decoration(TextDecoration.ITALIC, false),
                    gray("This Forge is busy: " + Msg.duration(left) + " left."));
        }
        Optional<AnomalyType> match = match(menu);
        if (match.isEmpty()) return null;
        AnomalyType t = match.get();
        List<Component> lore = new ArrayList<>();
        lore.add(gray("Recipe recognised."));
        lore.add(Component.text("Click to begin the " + (plugin.settings().ritualSeconds() / 60) + "-minute ritual.",
                NamedTextColor.GREEN).decoration(TextDecoration.ITALIC, false));
        lore.add(gray("Consumes all nine ingredients. The anomaly appears above the Forge."));
        return plugin.items().createIcon(t, Variant.REGULAR, lore);
    }

    public void refresh(ForgeMenu menu) {
        Inventory inv = menu.getInventory();
        ItemStack result = resultFor(menu);
        if (menu.isWorkbench()) {
            inv.setItem(ForgeMenu.WORKBENCH_RESULT, result);
            return;
        }
        boolean busy = plugin.rituals().isActive(menu.forgeId());
        Optional<AnomalyType> match = busy ? Optional.empty() : match(menu);
        inv.setItem(menu.previewSlot(), match.isPresent() ? result
                : named(Material.LIGHT_GRAY_STAINED_GLASS_PANE,
                        Component.text("No matching recipe", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        if (busy) {
            inv.setItem(menu.buttonSlot(), result);
        } else if (match.isPresent()) {
            inv.setItem(menu.buttonSlot(), named(Material.NETHER_STAR,
                    Component.text("Begin Ritual", NamedTextColor.GREEN, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false),
                    gray("Consumes all nine ingredients."),
                    gray("Starts a " + (plugin.settings().ritualSeconds() / 60) + "-minute ritual."),
                    gray("The anomaly will appear above the Forge for anyone to claim.")));
        } else {
            inv.setItem(menu.buttonSlot(), named(Material.BARRIER,
                    Component.text("Place a valid recipe", NamedTextColor.RED).decoration(TextDecoration.ITALIC, false)));
        }
    }

    /** @param forgeId the Forge to return to on "Back", or -1 to return to the recipe list */
    public void openRecipe(Player player, int forgeId, AnomalyType t) {
        RecipeMenu menu = new RecipeMenu(forgeId, t,
                Component.text("Recipe: " + t.displayName(), t.color(), TextDecoration.BOLD));
        Inventory inv = menu.getInventory();
        fill(inv, RecipeMenu.SIZE);
        Material[] layout = AnomalyRecipes.layout(t);
        for (int i = 0; i < 9; i++) {
            inv.setItem(RecipeMenu.GRID[i], named(layout[i], null, gray("x1")));
        }
        inv.setItem(RecipeMenu.ARROW, named(Material.ARROW, Component.text("→", NamedTextColor.GRAY)));
        inv.setItem(RecipeMenu.RESULT, plugin.items().createIcon(t, Variant.REGULAR,
                List.of(gray("Crafted via a ritual at the Forge."))));
        inv.setItem(RecipeMenu.BACK, named(Material.ARROW,
                Component.text("Back", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false)));
        player.openInventory(inv);
    }

    // ------------------------------------------------------------ click handling

    public void handleClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        Player player = (Player) e.getWhoClicked();

        if (top.getHolder() instanceof RecipeBrowserMenu) {
            e.setCancelled(true);
            if (e.getClickedInventory() == top) {
                int idx = RecipeBrowserMenu.indexOf(e.getSlot());
                if (idx >= 0 && idx < AnomalyType.values().length) {
                    AnomalyType t = AnomalyType.values()[idx];
                    Bukkit.getScheduler().runTask(plugin, () -> openRecipe(player, -1, t));
                }
            }
            return;
        }
        if (top.getHolder() instanceof RecipeMenu rm) {
            e.setCancelled(true);
            if (e.getClickedInventory() == top && e.getSlot() == RecipeMenu.BACK) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (rm.forgeId() < 0) {
                        openBrowser(player);
                    } else {
                        plugin.forges().byId(rm.forgeId()).ifPresent(f -> open(player, f));
                    }
                });
            }
            return;
        }
        if (!(top.getHolder() instanceof ForgeMenu menu)) return;

        // Anything that could pull items out of the menu through a side door is blocked outright.
        if (e.getAction() == InventoryAction.COLLECT_TO_CURSOR || e.getClick() == ClickType.DOUBLE_CLICK) {
            e.setCancelled(true);
            return;
        }
        Inventory clicked = e.getClickedInventory();
        if (clicked == null) return;   // clicking outside the window: vanilla cursor drop is fine

        if (clicked == top) {
            e.setCancelled(true);
            int slot = e.getSlot();
            if (menu.gridIndex(slot) >= 0) {
                gridClick(player, menu, e, slot);
            } else if (slot == menu.buttonSlot()) {
                beginRitual(player, menu);
            } else if (!menu.isWorkbench() && slot >= ForgeMenu.CHEST_RECIPE_START
                    && slot < ForgeMenu.CHEST_RECIPE_START + AnomalyType.values().length) {
                AnomalyType t = AnomalyType.values()[slot - ForgeMenu.CHEST_RECIPE_START];
                Bukkit.getScheduler().runTask(plugin, () -> openRecipe(player, menu.forgeId(), t));
            }
            return;
        }

        // Clicked the player's own inventory while the Forge is open.
        if (e.getClick().isShiftClick()) {
            e.setCancelled(true);
            ItemStack src = e.getCurrentItem();
            if (src == null || src.getType().isAir()) return;
            for (int slot : menu.grid()) {
                ItemStack existing = top.getItem(slot);
                if (existing == null || existing.getType().isAir()) {
                    ItemStack one = src.clone();
                    one.setAmount(1);
                    top.setItem(slot, one);
                    if (src.getAmount() <= 1) {
                        e.setCurrentItem(null);
                    } else {
                        src.setAmount(src.getAmount() - 1);
                        e.setCurrentItem(src);
                    }
                    refresh(menu);
                    break;
                }
            }
            player.updateInventory();
        }
    }

    private void gridClick(Player player, ForgeMenu menu, InventoryClickEvent e, int slot) {
        Inventory top = menu.getInventory();
        ItemStack slotItem = top.getItem(slot);
        if (slotItem != null && slotItem.getType().isAir()) slotItem = null;
        ItemStack cursor = player.getItemOnCursor();
        boolean cursorEmpty = cursor == null || cursor.getType().isAir();
        ClickType click = e.getClick();

        if (click.isShiftClick()) {
            if (slotItem != null) {
                if (player.getInventory().addItem(slotItem).isEmpty()) {
                    top.setItem(slot, null);
                } else {
                    player.sendActionBar(Component.text("Your inventory is full.", NamedTextColor.RED));
                }
            }
        } else if (click == ClickType.LEFT || click == ClickType.RIGHT) {
            if (cursorEmpty) {
                if (slotItem != null) {
                    player.setItemOnCursor(slotItem);
                    top.setItem(slot, null);
                }
            } else if (slotItem == null) {
                ItemStack one = cursor.clone();
                one.setAmount(1);
                top.setItem(slot, one);
                if (cursor.getAmount() <= 1) {
                    player.setItemOnCursor(null);
                } else {
                    cursor.setAmount(cursor.getAmount() - 1);
                    player.setItemOnCursor(cursor);
                }
            } else if (cursor.getAmount() == 1) {
                top.setItem(slot, cursor.clone());
                player.setItemOnCursor(slotItem);
            } else {
                player.sendActionBar(Component.text("Each slot holds exactly one item.", NamedTextColor.RED));
            }
        }
        refresh(menu);
        player.updateInventory();
    }

    public void handleDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof ForgeMenu) && !(top.getHolder() instanceof RecipeMenu)
                && !(top.getHolder() instanceof RecipeBrowserMenu)) return;
        for (int raw : e.getRawSlots()) {
            if (raw < top.getSize()) {
                e.setCancelled(true);
                return;
            }
        }
    }

    public void handleClose(InventoryCloseEvent e) {
        Inventory inv = e.getInventory();
        if (!(inv.getHolder() instanceof ForgeMenu menu)) return;
        if (!(e.getPlayer() instanceof Player player)) return;
        returnGrid(player, menu);
    }

    /** Gives every grid item back to the player (or drops it at their feet). The grid is emptied first: no dupes. */
    public void returnGrid(Player player, ForgeMenu menu) {
        Inventory inv = menu.getInventory();
        List<ItemStack> back = new ArrayList<>();
        for (int slot : menu.grid()) {
            ItemStack s = inv.getItem(slot);
            if (s != null && !s.getType().isAir()) {
                back.add(s);
                inv.setItem(slot, null);
            }
        }
        if (menu.isWorkbench()) inv.setItem(ForgeMenu.WORKBENCH_RESULT, null);
        for (ItemStack s : back) {
            Map<Integer, ItemStack> left = player.getInventory().addItem(s);
            for (ItemStack l : left.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), l);
            }
        }
    }

    private void beginRitual(Player player, ForgeMenu menu) {
        Optional<Forge> forge = plugin.forges().byId(menu.forgeId());
        if (forge.isEmpty()) {
            player.closeInventory();
            return;
        }
        if (plugin.rituals().isActive(menu.forgeId())) {
            player.sendMessage(Msg.err("This Forge already has a ritual in progress."));
            refresh(menu);
            return;
        }
        Optional<AnomalyType> match = match(menu);
        if (match.isEmpty()) {
            if (!menu.isWorkbench()) player.sendMessage(Msg.err("That layout is not a valid recipe."));
            return;
        }
        List<ItemStack> ingredients = new ArrayList<>();
        for (int slot : menu.grid()) {
            ItemStack s = menu.getInventory().getItem(slot);
            ingredients.add(s == null || s.getType().isAir() ? null : s.clone());
            menu.getInventory().setItem(slot, null);   // consumed: the close handler has nothing left to return
        }
        if (menu.isWorkbench()) menu.getInventory().setItem(ForgeMenu.WORKBENCH_RESULT, null);
        boolean started = plugin.rituals().start(forge.get(), match.get(), player.getUniqueId(), player.getName(), ingredients);
        if (!started) {
            for (ItemStack s : ingredients) {
                if (s == null) continue;
                for (ItemStack l : player.getInventory().addItem(s).values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), l);
                }
            }
        }
        Bukkit.getScheduler().runTask(plugin, (Runnable) () -> player.closeInventory());
    }

    // ------------------------------------------------------------ item helpers

    private void fill(Inventory inv, int size) {
        ItemStack f = filler();
        for (int i = 0; i < size; i++) inv.setItem(i, f);
    }

    private ItemStack filler() {
        ItemStack filler = named(Material.GRAY_STAINED_GLASS_PANE, Component.text(" "));
        ItemMeta fm = filler.getItemMeta();
        fm.setHideTooltip(true);
        filler.setItemMeta(fm);
        return filler;
    }

    private static Component gray(String s) {
        return Component.text(s, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
    }

    private static ItemStack named(Material m, Component name, Component... lore) {
        ItemStack item = new ItemStack(m);
        ItemMeta meta = item.getItemMeta();
        if (name != null) meta.displayName(name.decoration(TextDecoration.ITALIC, false));
        if (lore.length > 0) meta.lore(List.of(lore));
        item.setItemMeta(meta);
        return item;
    }
}
