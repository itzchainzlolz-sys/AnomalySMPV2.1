package com.anomalysmp.anomaly;

import java.util.List;
import java.util.Locale;

public enum Variant {
    REGULAR("Regular"),
    EXCLUSIVE("Exclusive");

    private final String displayName;

    Variant(String displayName) {
        this.displayName = displayName;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String displayName() {
        return displayName;
    }

    public static Variant fromId(String id) {
        if (id == null) return null;
        for (Variant v : values()) {
            if (v.id().equalsIgnoreCase(id)) return v;
        }
        return null;
    }

    public static List<String> ids() {
        return java.util.Arrays.stream(values()).map(Variant::id).toList();
    }
}
