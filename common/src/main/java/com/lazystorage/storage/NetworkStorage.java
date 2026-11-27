package com.lazystorage.storage;

import com.lazystorage.routing.StorageRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

import java.util.function.Consumer;

/**
 * One inventory in a storage network: a Lazy Chest ({@link LazyChestStorage}) or any other block's inventory
 * reached through a Storage Connector (each loader wraps its own item API: NeoForge's item handler capability,
 * Fabric's Transfer API).
 * <p>
 * Instances are short-lived views: create, use, discard (see {@link StorageNetwork}).
 */
public interface NetworkStorage {

    /** The block that actually holds the items. Two links to the same inventory are counted once. */
    BlockPos pos();

    /** Routing settings: role, filters, priority (SPEC.md 5.1). */
    default StorageRules rules() {
        return StorageRules.DEFAULT;
    }

    /** Lazy Chests are preferred over connected inventories when opening up empty space for new items. */
    default boolean isLazyChest() {
        return false;
    }

    /** Visits every non-empty stack. The stacks are read-only views: don't modify or keep them. */
    void forEachStack(Consumer<ItemStack> visitor);

    /** True if any stack of this item type (item + components) is stored here. */
    default boolean contains(ItemStack prototype) {
        boolean[] found = {false};
        forEachStack(stack -> found[0] |= ItemStack.isSameItemSameComponents(stack, prototype));
        return found[0];
    }

    /** Removes up to {@code amount} (at most one max stack) of the given item type; empty if none. */
    ItemStack extract(ItemStack prototype, int amount);

    /** Inserts as much as fits and returns the remainder. {@code stack} may be modified. */
    ItemStack insert(ItemStack stack);

    /**
     * How many of {@code stack} {@link #insert} would accept right now, without changing anything. Sort All
     * checks this before taking items out of their current storage (SPEC.md 6.3: simulate, then commit).
     */
    int simulateInsert(ItemStack stack);
}
