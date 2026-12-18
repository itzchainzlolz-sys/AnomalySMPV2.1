package com.anomalysmp.ability;

import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.anomaly.AnomalyType;
import com.anomalysmp.ownership.OwnershipManager;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemBreakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * For Chrono holders only: one position sample per tick, an armor-durability snapshot every few ticks, and a
 * record of armor that broke recently. Temporal Rewind uses these to return to where you were, rewind armor
 * durability and bring back armor that broke.
 *
 * Duplication safety: armor is only ever repaired in place, or restored when the slot is EMPTY and the
 * game reported that exact item breaking (a broken item no longer exists anywhere). Armor you merely took off
 * or swapped is never "restored".
 */
public final class RewindTracker implements Listener {

    public static final int MAX_SAMPLES = 100;
    private static final int ARMOR_EVERY = 4;
    private static final int KEEP_TICKS = 160;
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private record ArmorSnap(long tick, ItemStack[] items) {}

    private record BreakRec(long tick, ItemStack item) {}

    private final OwnershipManager ownership;
    private final Map<UUID, ArrayDeque<Location>> history = new HashMap<>();
    private final Map<UUID, ArrayDeque<ArmorSnap>> armor = new HashMap<>();
    private final Map<UUID, ArrayDeque<BreakRec>> breaks = new HashMap<>();
    private long tick = 0;

    public RewindTracker(JavaPlugin plugin, OwnershipManager ownership) {
        this.ownership = ownership;
        Bukkit.getScheduler().runTaskTimer(plugin, this::sample, 1L, 1L);
        ownership.addChangeListener(this::clear);
    }

    private boolean isChrono(UUID id) {
        Optional<AnomalyStamp> st = ownership.get(id);
        return st.isPresent() && st.get().type() == AnomalyType.CHRONO;
    }

    private void sample() {
        tick++;
        history.keySet().removeIf(id -> Bukkit.getPlayer(id) == null || !isChrono(id));
        armor.keySet().removeIf(id -> Bukkit.getPlayer(id) == null || !isChrono(id));
        breaks.keySet().removeIf(id -> Bukkit.getPlayer(id) == null || !isChrono(id));

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isDead() || !isChrono(p.getUniqueId())) continue;
            UUID id = p.getUniqueId();

            ArrayDeque<Location> q = history.computeIfAbsent(id, k -> new ArrayDeque<>());
            Location last = q.peekLast();
            if (last != null && !last.getWorld().equals(p.getWorld())) q.clear();
            q.addLast(p.getLocation());
            while (q.size() > MAX_SAMPLES) q.removeFirst();

            if (tick % ARMOR_EVERY == 0) {
                ArrayDeque<ArmorSnap> a = armor.computeIfAbsent(id, k -> new ArrayDeque<>());
                PlayerInventory inv = p.getInventory();
                ItemStack[] items = new ItemStack[4];
                for (int i = 0; i < 4; i++) items[i] = copy(slot(inv, ARMOR[i]));
                a.addLast(new ArmorSnap(tick, items));
                while (!a.isEmpty() && a.peekFirst().tick < tick - KEEP_TICKS) a.removeFirst();
            }
            ArrayDeque<BreakRec> b = breaks.get(id);
            if (b != null) {
                while (!b.isEmpty() && b.peekFirst().tick < tick - KEEP_TICKS) b.removeFirst();
            }
        }
    }

    public void clear(UUID id) {
        history.remove(id);
        armor.remove(id);
        breaks.remove(id);
    }

    /** Samples oldest-first; empty if none. */
    public List<Location> samples(Player p) {
        ArrayDeque<Location> q = history.get(p.getUniqueId());
        return q == null ? List.of() : new ArrayList<>(q);
    }

    // ------------------------------------------------------------ armor break tracking

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBreak(PlayerItemBreakEvent e) {
        Player p = e.getPlayer();
        if (!isChrono(p.getUniqueId())) return;
        ItemStack broken = e.getBrokenItem();
        EquipmentSlot es = broken.getType().getEquipmentSlot();
        if (es != EquipmentSlot.HEAD && es != EquipmentSlot.CHEST && es != EquipmentSlot.LEGS && es != EquipmentSlot.FEET) return;
        breaks.computeIfAbsent(p.getUniqueId(), k -> new ArrayDeque<>()).addLast(new BreakRec(tick, broken.clone()));
    }

    // ------------------------------------------------------------ rewind

    /**
     * Rewinds armor to its state about {@code rewindTicks} ago.
     * @return how many armor pieces were repaired or brought back
     */
    public int restoreArmor(Player p, int rewindTicks) {
        UUID id = p.getUniqueId();
        long target = tick - rewindTicks;
        ArrayDeque<ArmorSnap> snaps = armor.get(id);

        ArmorSnap snap = null;
        if (snaps != null) {
            for (ArmorSnap s : snaps) {       // oldest -> newest: keep the newest one at or before the target
                if (s.tick <= target) snap = s;
            }
            if (snap == null && !snaps.isEmpty()) snap = snaps.peekFirst();   // less than 4s of history: use the oldest
        }

        PlayerInventory inv = p.getInventory();
        int restored = 0;
        for (int i = 0; i < 4; i++) {
            EquipmentSlot es = ARMOR[i];
            ItemStack cur = slot(inv, es);
            ItemStack old = snap == null ? null : snap.items[i];

            if (cur != null && !cur.getType().isAir()) {
                // same piece still worn: repair it in place
                if (old != null && old.getType() == cur.getType()) {
                    int oldDmg = damageOf(old);
                    if (oldDmg < damageOf(cur)) {
                        ItemStack fixed = cur.clone();
                        setDamage(fixed, oldDmg);
                        setSlot(inv, es, fixed);
                        restored++;
                    }
                }
            } else {
                // empty slot: only bring something back if that piece genuinely broke after the target time
                BreakRec rec = takeBreak(id, es, target);
                if (rec != null) {
                    ItemStack back = rec.item().clone();
                    int dmg;
                    if (old != null && old.getType() == back.getType()) {
                        dmg = damageOf(old);
                    } else {
                        dmg = oldestDamage(snaps, i, back.getType());
                        if (dmg < 0) dmg = (int) (back.getType().getMaxDurability() * 0.75);
                    }
                    setDamage(back, dmg);
                    setSlot(inv, es, back);
                    restored++;
                }
            }
        }
        return restored;
    }

    private BreakRec takeBreak(UUID id, EquipmentSlot es, long target) {
        ArrayDeque<BreakRec> q = breaks.get(id);
        if (q == null) return null;
        Iterator<BreakRec> it = q.descendingIterator();
        while (it.hasNext()) {
            BreakRec r = it.next();
            if (r.tick() >= target && r.item().getType().getEquipmentSlot() == es) {
                it.remove();
                return r;
            }
        }
        return null;
    }

    private int oldestDamage(ArrayDeque<ArmorSnap> snaps, int idx, org.bukkit.Material type) {
        if (snaps == null) return -1;
        for (ArmorSnap s : snaps) {
            ItemStack it = s.items[idx];
            if (it != null && it.getType() == type) return damageOf(it);
        }
        return -1;
    }

    // ------------------------------------------------------------ helpers

    private static ItemStack slot(PlayerInventory inv, EquipmentSlot es) {
        return switch (es) {
            case HEAD -> inv.getHelmet();
            case CHEST -> inv.getChestplate();
            case LEGS -> inv.getLeggings();
            default -> inv.getBoots();
        };
    }

    private static void setSlot(PlayerInventory inv, EquipmentSlot es, ItemStack item) {
        switch (es) {
            case HEAD -> inv.setHelmet(item);
            case CHEST -> inv.setChestplate(item);
            case LEGS -> inv.setLeggings(item);
            default -> inv.setBoots(item);
        }
    }

    private static ItemStack copy(ItemStack s) {
        return s == null || s.getType().isAir() ? null : s.clone();
    }

    private static int damageOf(ItemStack s) {
        return s.getItemMeta() instanceof Damageable d ? d.getDamage() : 0;
    }

    private static void setDamage(ItemStack s, int damage) {
        ItemMeta meta = s.getItemMeta();
        if (meta instanceof Damageable d) {
            d.setDamage(Math.max(0, damage));
            s.setItemMeta(meta);
        }
    }
}
