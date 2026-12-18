package com.anomalysmp.ownership;

import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.data.DataStore;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/** Single source of truth for "who holds which anomaly". Fires change listeners (used by the HUD later). */
public final class OwnershipManager {

    public enum ConsumeResult { SUCCESS, ALREADY_OWNS, SERIAL_IN_USE }

    private final DataStore store;
    private final List<Consumer<UUID>> listeners = new ArrayList<>();

    public OwnershipManager(DataStore store) {
        this.store = store;
    }

    public void addChangeListener(Consumer<UUID> listener) {
        listeners.add(listener);
    }

    public Optional<AnomalyStamp> get(UUID player) {
        return store.active(player);
    }

    public boolean has(UUID player) {
        return store.active(player).isPresent();
    }

    /**
     * Player-initiated consume. A serial that is already active means the item is a duplicate:
     * that is checked first so duplicates are always rejected.
     */
    public ConsumeResult consume(UUID player, AnomalyStamp stamp) {
        if (store.isSerialActive(stamp.serial())) return ConsumeResult.SERIAL_IN_USE;
        if (store.active(player).isPresent()) return ConsumeResult.ALREADY_OWNS;
        store.setActive(player, stamp);
        store.save();
        fire(player);
        return ConsumeResult.SUCCESS;
    }

    /** Admin set. Replaces any existing anomaly; the replaced anomaly is destroyed with its cooldowns. */
    public Optional<AnomalyStamp> force(UUID player, AnomalyStamp stamp) {
        Optional<AnomalyStamp> previous = store.setActive(player, stamp);
        previous.ifPresent(p -> store.clearCooldowns(p.serial()));
        store.save();
        fire(player);
        return previous;
    }

    /**
     * Removes the active anomaly but KEEPS its cooldowns (serial-keyed), so withdraw / death / hand-off
     * can never be used to reset a cooldown.
     */
    public Optional<AnomalyStamp> release(UUID player) {
        Optional<AnomalyStamp> previous = store.clearActive(player);
        if (previous.isPresent()) {
            store.save();
            fire(player);
        }
        return previous;
    }

    /** Admin remove/reset: destroys the anomaly and its cooldowns. */
    public Optional<AnomalyStamp> destroy(UUID player) {
        Optional<AnomalyStamp> previous = release(player);
        previous.ifPresent(p -> store.clearCooldowns(p.serial()));
        return previous;
    }

    private void fire(UUID player) {
        for (Consumer<UUID> l : listeners) l.accept(player);
    }
}
