package com.lazystorage.chest;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/**
 * Inserts stacks into a container the way a player expects: top up existing stacks first, then fill empty slots.
 * Respects {@link Container#canPlaceItem} (and so the Lazy Chest's one-item-per-slot-group rule).
 */
public final class ContainerInsert {

    private ContainerInsert() {
    }

    /**
     * @param stack the stack to insert; it is consumed (callers should pass a copy if they need the original)
     * @param limit only slots below this index are used
     * @return what did not fit (possibly empty)
     */
    public static ItemStack insert(Container container, ItemStack stack, int limit) {
        int end = Math.min(limit, container.getContainerSize());
        boolean changed = false;
        // Pass 0 tops up existing stacks, pass 1 fills empty slots in Lazy Chest slot groups that already hold the
        // item, pass 2 fills any empty slot.
        LazyChestBlockEntity chest = container instanceof LazyChestBlockEntity c ? c : null;
        for (int pass = 0; pass < 3 && !stack.isEmpty(); pass++) {
            boolean merging = pass == 0;
            if (pass == 1 && chest == null) {
                continue;
            }
            for (int i = 0; i < end && !stack.isEmpty(); i++) {
                ItemStack existing = container.getItem(i);
                if (merging != !existing.isEmpty() || !container.canPlaceItem(i, stack)
                        || (pass == 1 && !chest.groupHolds(i, stack))) {
                    continue;
                }
                int max = container.getMaxStackSize(stack);
                if (merging) {
                    if (!ItemStack.isSameItemSameComponents(existing, stack) || existing.getCount() >= max) {
                        continue;
                    }
                    int moved = Math.min(stack.getCount(), max - existing.getCount());
                    existing.grow(moved);
                    stack.shrink(moved);
                } else {
                    container.setItem(i, stack.split(Math.min(stack.getCount(), max)));
                }
                changed = true;
            }
        }
        if (changed) {
            container.setChanged();
        }
        return stack;
    }

    /** How many of {@code stack} {@link #insert} would place, without changing the container. */
    public static int simulate(Container container, ItemStack stack, int limit) {
        if (stack.isEmpty()) {
            return 0;
        }
        int end = Math.min(limit, container.getContainerSize());
        int max = container.getMaxStackSize(stack);
        long room = 0;
        for (int i = 0; i < end && room < stack.getCount(); i++) {
            ItemStack existing = container.getItem(i);
            if (!container.canPlaceItem(i, stack)) {
                continue;
            }
            if (existing.isEmpty()) {
                room += max;
            } else if (ItemStack.isSameItemSameComponents(existing, stack)) {
                room += Math.max(0, max - existing.getCount());
            }
        }
        return (int) Math.min(room, stack.getCount());
    }
}
