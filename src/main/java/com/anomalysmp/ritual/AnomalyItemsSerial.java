package com.anomalysmp.ritual;

import com.anomalysmp.item.AnomalyItems;

/** Tiny indirection so Ritual code reads clearly. */
final class AnomalyItemsSerial {

    private AnomalyItemsSerial() {}

    static String next() {
        return AnomalyItems.newSerial();
    }
}
