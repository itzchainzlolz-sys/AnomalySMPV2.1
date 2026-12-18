package com.anomalysmp.forge;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.UUID;

public record Forge(int id, UUID worldId, int x, int y, int z) {

    public World world() {
        return Bukkit.getWorld(worldId);
    }

    /** Centre of the forge block's footprint at its base. */
    public Location base() {
        World w = world();
        return w == null ? null : new Location(w, x + 0.5, y, z + 0.5);
    }

    /** Where a finished anomaly hovers. */
    public Location hover() {
        World w = world();
        return w == null ? null : new Location(w, x + 0.5, y + 1.6, z + 0.5);
    }

    public String posKey() {
        return worldId + ":" + x + ":" + y + ":" + z;
    }
}
