package com.lazystorage.routing;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * One-line rules summaries: "Filtered · Filters: 3 · Locked" for Jade / WTHIT tooltips, and the Chest Manager's
 * "#2 · Filters: 3" (decision 80). Priorities aren't shown as numbers: the Chest Manager's order is the priority.
 */
public final class RulesSummary {

    private RulesSummary() {
    }

    public static MutableComponent of(StorageRules rules) {
        return of(rules.role(), rules.blacklist(), rules.filters().size(), rules.locked());
    }

    public static MutableComponent of(StorageRole role, boolean blacklist, int filters, boolean locked) {
        MutableComponent text = Component.translatable("lazystorage.role." + role.key());
        if (role == StorageRole.FILTERED) {
            text.append(" · ").append(filters(blacklist, filters));
        }
        return withLocked(text, role, locked);
    }

    /**
     * The Chest Manager's line: its place in the order ({@code rank}, 1 = filled first; 0 for none), then "Filters: 3"
     * for a Filtered storage (the role goes without saying) or the role's name.
     */
    public static MutableComponent forManager(StorageRules rules, int rank, boolean smelter) {
        MutableComponent text = Component.empty();
        if (smelter) {
            // Not a storage: no place in the fill order. "Smelter · Filters: 2", "Smelter · Off".
            text.append(Component.translatable("lazystorage.gui.manager.smelter")).append(" · ");
            text.append(rules.role() == StorageRole.FILTERED ? filters(rules.blacklist(), rules.filters().size())
                    : Component.translatable(rules.role() == StorageRole.MANUAL ? "lazystorage.gui.manager.smelter.off"
                    : "lazystorage.gui.manager.smelter.no_input"));
            return text;
        }
        if (rank > 0 && rules.role() != StorageRole.MANUAL) {
            text.append(Component.translatable("lazystorage.gui.manager.rank", rank)).append(" · ");
        }
        text.append(rules.role() == StorageRole.FILTERED ? filters(rules.blacklist(), rules.filters().size())
                : Component.translatable("lazystorage.role." + rules.role().key()));
        return withLocked(text, rules.role(), rules.locked());
    }

    private static Component filters(boolean blacklist, int count) {
        return Component.translatable(blacklist ? "lazystorage.gui.manager.blacklist" : "lazystorage.gui.manager.filters", count);
    }

    private static MutableComponent withLocked(MutableComponent text, StorageRole role, boolean locked) {
        if (locked && role != StorageRole.MANUAL) {
            text.append(" · ").append(Component.translatable("lazystorage.gui.manager.locked"));
        }
        return text;
    }
}
