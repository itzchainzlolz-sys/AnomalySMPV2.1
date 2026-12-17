package com.anomalysmp.ability;

import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.ownership.OwnershipManager;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** One position sample per tick for Chrono holders, so Temporal Rewind can return to where they were. */
public final class RewindTracker {

    public static final int MAX_SAMPLES = 100;

    private final OwnershipManager ownership;
    private final Map<UUID, ArrayDeque<Location>> history = new HashMap<>();

    public RewindTracker(JavaPlugin plugin, OwnershipManager ownership) {
        this.ownership = ownership;
        Bukkit.getScheduler().runTaskTimer(plugin, this::sample, 1L, 1L);
        ownership.addChangeListener(this::clear);
    }

    private void sample() {
        Iterator<Map.Entry<UUID, ArrayDeque<Location>>> it = history.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ArrayDeque<Location>> e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            Optional<AnomalyStamp> st = ownership.get(e.getKey());
            if (p == null || st.isEmpty() || st.get().type() != AnomalyType.CHRONO) it.remove();
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            Optional<AnomalyStamp> st = ownership.get(p.getUniqueId());
            if (st.isEmpty() || st.get().type() != AnomalyType.CHRONO || p.isDead()) continue;
            ArrayDeque<Location> q = history.computeIfAbsent(p.getUniqueId(), k -> new ArrayDeque<>());
            Location last = q.peekLast();
            if (last != null && !last.getWorld().equals(p.getWorld())) {
                q.clear();
            }
            q.addLast(p.getLocation());
            while (q.size() > MAX_SAMPLES) q.removeFirst();
        }
    }

    public void clear(UUID id) {
        history.remove(id);
    }

    /** Samples oldest-first; empty if none. */
    public List<Location> samples(Player p) {
        ArrayDeque<Location> q = history.get(p.getUniqueId());
        return q == null ? List.of() : new ArrayList<>(q);
    }
}
