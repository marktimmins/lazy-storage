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

    /**
     * The order the role button cycles through. General comes first because it's the default, and Filtered right
     * after it because that's what most players switch to. Not the declaration order: ordinals are sent over the
     * network, so the constants keep their order.
     */
    private static final StorageRole[] CYCLE = {GENERAL, FILTERED, OVERFLOW, MANUAL};

    /** Where the role's storages are listed in the Chest Manager (and in the routing order): Filtered, Overflow, General, Manual. */
    public int managerRank() {
        return switch (this) {
            case FILTERED -> 0;
            case OVERFLOW -> 1;
            case GENERAL -> 2;
            case MANUAL -> 3;
        };
    }

    public StorageRole next() {
        return CYCLE[(cycleIndex() + 1) % CYCLE.length];
    }

    public StorageRole previous() {
        return CYCLE[(cycleIndex() + CYCLE.length - 1) % CYCLE.length];
    }

    private int cycleIndex() {
        for (int i = 0; i < CYCLE.length; i++) {
            if (CYCLE[i] == this) {
                return i;
            }
        }
        return 0;
    }

    public static StorageRole byId(int id) {
        return id >= 0 && id < values().length ? values()[id] : GENERAL;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
