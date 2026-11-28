package com.lazystorage.routing;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * The one-line rules summary ("Filtered · 3 filters · Priority 5 · Locked") shown in the Chest Manager and in
 * Jade / WTHIT tooltips.
 */
public final class RulesSummary {

    private RulesSummary() {
    }

    public static MutableComponent of(StorageRules rules) {
        return of(rules.role(), rules.blacklist(), rules.filters().size(), rules.priority(), rules.locked());
    }

    public static MutableComponent of(StorageRole role, boolean blacklist, int filters, int priority, boolean locked) {
        MutableComponent text = Component.translatable("lazystorage.role." + role.key());
        if (role == StorageRole.FILTERED) {
            text.append(" · ").append(Component.translatable(blacklist ? "lazystorage.gui.manager.blacklist" : "lazystorage.gui.manager.filters",
                    filters));
        }
        if (priority != 0) {
            text.append(" · ").append(Component.translatable("lazystorage.gui.manager.priority", priority));
        }
        if (locked && role != StorageRole.MANUAL) {
            text.append(" · ").append(Component.translatable("lazystorage.gui.manager.locked"));
        }
        return text;
    }
}
