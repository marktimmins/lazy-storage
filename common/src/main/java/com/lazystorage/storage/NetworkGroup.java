package com.lazystorage.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;

/**
 * One section of the terminal's By Category or By Chest view (SPEC.md 4.4): a header and the items under it.
 *
 * @param key     stable id, used by the client to remember which sections are collapsed
 * @param icon    shown at the left of the header (a category's icon, or the chest as an item)
 * @param badge   shown at the right of the header (a Lazy Chest's front icon), may be empty
 * @param source  By Chest only: the storage these items are in, so clicks take from (and store into) just that one
 */
public record NetworkGroup(String key, Component name, ItemStack icon, ItemStack badge, Optional<BlockPos> source,
                           List<NetworkEntry> entries) {

    /** Total number of items in this section. */
    public long total() {
        long total = 0;
        for (NetworkEntry entry : entries) {
            total += entry.count();
        }
        return total;
    }

    /** Equality that compares item stacks by content (used to skip sending unchanged groups). */
    public static boolean same(List<NetworkGroup> a, List<NetworkGroup> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            NetworkGroup x = a.get(i);
            NetworkGroup y = b.get(i);
            if (!x.key.equals(y.key) || !x.name.equals(y.name) || !ItemStack.matches(x.icon, y.icon)
                    || !ItemStack.matches(x.badge, y.badge) || !x.source.equals(y.source)
                    || !NetworkEntry.sameContents(x.entries, y.entries)) {
                return false;
            }
        }
        return true;
    }
}
