package com.anomalysmp.cooldown;

import com.anomalysmp.Settings;
import com.anomalysmp.anomaly.AnomalyStamp;
import com.anomalysmp.data.DataStore;

/**
 * Independent cooldown per ability (1 and 2). There is deliberately no anomaly-wide cooldown.
 * Cooldowns are stored per anomaly serial, so they survive death, relog, restart and withdraw,
 * and cannot be reset by swapping anomalies between players.
 */
public final class CooldownManager {

    private final DataStore store;
    private final Settings settings;

    public CooldownManager(DataStore store, Settings settings) {
        this.store = store;
        this.settings = settings;
    }

    public long remainingMillis(String serial, int ability) {
        return Math.max(0L, store.cooldownEnd(serial, ability) - System.currentTimeMillis());
    }

    public boolean isReady(String serial, int ability) {
        return remainingMillis(serial, ability) == 0L;
    }

    /** Starts the configured cooldown for this ability only. */
    public void start(AnomalyStamp stamp, int ability) {
        long seconds = baseSeconds(stamp, ability);
        store.setCooldownEnd(stamp.serial(), ability, System.currentTimeMillis() + seconds * 1000L);
    }

    public long baseSeconds(AnomalyStamp stamp, int ability) {
        return settings.cooldownSeconds(stamp.type(), ability, stamp.variant());
    }

    /** Admin override. 0 clears the cooldown. */
    public void setRemaining(String serial, int ability, long seconds) {
        store.setCooldownEnd(serial, ability, System.currentTimeMillis() + seconds * 1000L);
    }
}
