package com.lazystorage.routing;

import java.util.Locale;

/** How a storage takes part in routing (SPEC.md 5.1). */
public enum StorageRole {
    /** Takes only what its filters allow. */
    FILTERED,
    /** Catch-all for items no filtered storage asks for. This is the default, so a fresh network stores anything anywhere. */
    GENERAL,
    /** Takes items that do have a filtered storage, once all of those are full. */
    OVERFLOW,
    /** Never receives routed items and is filled by hand. You can still take its contents out. */
    MANUAL;

    public StorageRole next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public static StorageRole byId(int id) {
        return id >= 0 && id < values().length ? values()[id] : GENERAL;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
