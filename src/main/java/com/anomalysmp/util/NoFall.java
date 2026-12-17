package com.anomalysmp.util;

import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Short windows in which a player takes no fall damage (leaps, dashes). */
public final class NoFall {

    private final Map<UUID, Long> until = new HashMap<>();

    public void grant(Player p, long millis) {
        until.put(p.getUniqueId(), System.currentTimeMillis() + millis);
    }

    public boolean active(Player p) {
        Long end = until.get(p.getUniqueId());
        if (end == null) return false;
        if (end < System.currentTimeMillis()) {
            until.remove(p.getUniqueId());
            return false;
        }
        return true;
    }
}
