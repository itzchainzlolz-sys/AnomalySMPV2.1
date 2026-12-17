package com.anomalysmp.util;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Temporary, non-persistent display entities for ability visuals. */
public final class Displays {

    private final JavaPlugin plugin;

    public Displays(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /** Block display whose local origin is the block's corner; translation centres it if desired. */
    public BlockDisplay block(Location loc, Material material, Vector3f scale, Vector3f translation) {
        return loc.getWorld().spawn(loc, BlockDisplay.class, d -> {
            d.setBlock(material.createBlockData());
            d.setPersistent(false);
            d.setViewRange(2.0f);
            d.setTeleportDuration(2);
            d.setTransformation(new Transformation(translation, new Quaternionf(), scale, new Quaternionf()));
        });
    }

    public ItemDisplay item(Location loc, ItemStack stack, ItemDisplay.ItemDisplayTransform mode,
                            Vector3f scale, Quaternionf rotation) {
        return loc.getWorld().spawn(loc, ItemDisplay.class, d -> {
            d.setItemStack(stack);
            d.setItemDisplayTransform(mode);
            d.setPersistent(false);
            d.setViewRange(2.0f);
            d.setTeleportDuration(2);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(), rotation, scale, new Quaternionf()));
        });
    }

    /** Smoothly interpolates a display to a new transformation (starts next tick so the client has the initial state). */
    public void animate(Display d, Transformation target, int ticks) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!d.isValid()) return;
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(ticks);
            d.setTransformation(target);
        }, 1L);
    }

    public void removeLater(Entity e, long ticks) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (e.isValid()) e.remove();
        }, ticks);
    }
}
