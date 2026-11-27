package com.lazystorage.storage;

import com.lazystorage.chest.ContainerInsert;
import com.lazystorage.chest.LazyChestBlockEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A snapshot view over the chests a controller can currently reach (linked, loaded and still pointing at it).
 * Cheap to create; build a fresh one per operation rather than holding on to it.
 * <p>
 * Routing is deliberately simple until filters, roles and priorities arrive (M4): inserts go first to chests that
 * already hold the item, then to any chest with space, in link order.
 */
public final class StorageNetwork {

    private final List<LazyChestBlockEntity> chests;

    StorageNetwork(List<LazyChestBlockEntity> chests) {
        this.chests = chests;
    }

    public List<LazyChestBlockEntity> chests() {
        return chests;
    }

    /** Every stored item type with its total, merging identical stacks across all chests. */
    public List<NetworkEntry> contents() {
        Map<ItemKey, long[]> totals = new LinkedHashMap<>();
        for (LazyChestBlockEntity chest : chests) {
            for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                ItemStack stack = chest.getItem(slot);
                if (!stack.isEmpty()) {
                    totals.computeIfAbsent(new ItemKey(stack), k -> new long[1])[0] += stack.getCount();
                }
            }
        }
        List<NetworkEntry> entries = new ArrayList<>(totals.size());
        totals.forEach((key, total) -> entries.add(new NetworkEntry(key.prototype(), total[0])));
        return entries;
    }

    /** Total stored of the given item type. */
    public long count(ItemStack prototype) {
        long total = 0;
        for (LazyChestBlockEntity chest : chests) {
            for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                ItemStack stack = chest.getItem(slot);
                if (ItemStack.isSameItemSameComponents(stack, prototype)) {
                    total += stack.getCount();
                }
            }
        }
        return total;
    }

    /**
     * Removes up to {@code amount} of the given item type (capped at one max stack) and returns it.
     * Returns an empty stack if none is stored.
     */
    public ItemStack extract(ItemStack prototype, int amount) {
        int wanted = Math.min(amount, prototype.getMaxStackSize());
        ItemStack result = ItemStack.EMPTY;
        for (LazyChestBlockEntity chest : chests) {
            // Take from the end of each chest so sorted chests keep their front tidy.
            for (int slot = chest.getContainerSize() - 1; slot >= 0 && wanted > 0; slot--) {
                ItemStack stack = chest.getItem(slot);
                if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, prototype)) {
                    ItemStack taken = chest.removeItem(slot, Math.min(wanted, stack.getCount()));
                    wanted -= taken.getCount();
                    if (result.isEmpty()) {
                        result = taken;
                    } else {
                        result.grow(taken.getCount());
                    }
                }
            }
            if (wanted <= 0) {
                break;
            }
        }
        return result;
    }

    /**
     * Inserts as much of {@code stack} as fits and returns the remainder. The given stack is consumed;
     * pass a copy if the caller still needs it.
     */
    public ItemStack insert(ItemStack stack) {
        // Pass 1: chests that already hold this item, so like items stay together.
        for (LazyChestBlockEntity chest : chests) {
            if (stack.isEmpty()) {
                return stack;
            }
            if (chest.hasAnyMatching(s -> ItemStack.isSameItemSameComponents(s, stack))) {
                ContainerInsert.insert(chest, stack, chest.getContainerSize());
            }
        }
        // Pass 2: anywhere with space.
        for (LazyChestBlockEntity chest : chests) {
            if (stack.isEmpty()) {
                return stack;
            }
            ContainerInsert.insert(chest, stack, chest.getContainerSize());
        }
        return stack;
    }

    /** Hash key treating stacks with the same item and components as equal (count ignored). */
    private record ItemKey(ItemStack prototype) {

        ItemKey(ItemStack prototype) {
            this.prototype = prototype.copyWithCount(1);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof ItemKey other && ItemStack.isSameItemSameComponents(prototype, other.prototype);
        }

        @Override
        public int hashCode() {
            return ItemStack.hashItemAndComponents(prototype);
        }
    }
}
