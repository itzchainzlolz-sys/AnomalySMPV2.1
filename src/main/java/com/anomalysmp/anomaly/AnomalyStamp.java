package com.anomalysmp.anomaly;

/**
 * Identity of one physical anomaly: its type, variant and a unique serial.
 * The serial is what ties an item, its owner and its cooldowns together.
 */
public record AnomalyStamp(AnomalyType type, Variant variant, String serial) {
}
