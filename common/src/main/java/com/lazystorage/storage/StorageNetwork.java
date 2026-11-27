package com.lazystorage.storage;

import com.lazystorage.chest.LazyChestBlockEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A snapshot view over the storages a controller can currently reach: linked Lazy Chests, plus the inventories
 * that linked Storage Connectors face. Cheap to create; build a fresh one per operation rather than holding on to it.
 * <p>
 * Routing is deliberately simple until filters, roles and priorities arrive (M4):
 * <ol>
 *     <li>storages that already hold the item (in link order)</li>
 *     <li>then empty space: Lazy Chests first, then connected inventories</li>
 * </ol>
 */
public final class StorageNetwork {

    private final List<NetworkStorage> storages;

    StorageNetwork(List<NetworkStorage> storages) {
        this.storages = storages;
    }

    /** Every reachable storage, in link order. */
    public List<NetworkStorage> storages() {
        return storages;
    }

    /** Just the Lazy Chests (for chest-specific features such as sorting). */
    public List<LazyChestBlockEntity> chests() {
        List<LazyChestBlockEntity> chests = new ArrayList<>();
        for (NetworkStorage storage : storages) {
            if (storage instanceof LazyChestStorage lazy) {
                chests.add(lazy.chest());
            }
        }
        return chests;
    }

    /** Every stored item type with its total, merging identical stacks across all storages. */
    public List<NetworkEntry> contents() {
        Map<ItemKey, long[]> totals = new LinkedHashMap<>();
        for (NetworkStorage storage : storages) {
            storage.forEachStack(stack -> totals.computeIfAbsent(new ItemKey(stack), k -> new long[1])[0] += stack.getCount());
        }
        List<NetworkEntry> entries = new ArrayList<>(totals.size());
        totals.forEach((key, total) -> entries.add(new NetworkEntry(key.prototype(), total[0])));
        return entries;
    }

    /** Total stored of the given item type. */
    public long count(ItemStack prototype) {
        long[] total = {0};
        for (NetworkStorage storage : storages) {
            storage.forEachStack(stack -> {
                if (ItemStack.isSameItemSameComponents(stack, prototype)) {
                    total[0] += stack.getCount();
                }
            });
        }
        return total[0];
    }

    /**
     * Removes up to {@code amount} of the given item type (capped at one max stack) and returns it.
     * Returns an empty stack if none is stored.
     */
    public ItemStack extract(ItemStack prototype, int amount) {
        int wanted = Math.min(amount, prototype.getMaxStackSize());
        ItemStack result = ItemStack.EMPTY;
        for (NetworkStorage storage : storages) {
            if (wanted <= 0) {
                break;
            }
            ItemStack taken = storage.extract(prototype, wanted);
            if (taken.isEmpty()) {
                continue;
            }
            wanted -= taken.getCount();
            if (result.isEmpty()) {
                result = taken;
            } else {
                result.grow(taken.getCount());
            }
        }
        return result;
    }

    /**
     * Inserts as much of {@code stack} as fits and returns the remainder. The given stack is consumed;
     * pass a copy if the caller still needs it.
     */
    public ItemStack insert(ItemStack stack) {
        ItemStack remaining = stack;
        // Pass 1: storages that already hold this item, so like items stay together.
        for (NetworkStorage storage : storages) {
            if (remaining.isEmpty()) {
                return remaining;
            }
            if (storage.contains(remaining)) {
                remaining = storage.insert(remaining);
            }
        }
        // Pass 2: empty space, Lazy Chests before connected inventories.
        for (boolean lazyChests : new boolean[]{true, false}) {
            for (NetworkStorage storage : storages) {
                if (remaining.isEmpty()) {
                    return remaining;
                }
                if (storage.isLazyChest() == lazyChests) {
                    remaining = storage.insert(remaining);
                }
            }
        }
        return remaining;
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
