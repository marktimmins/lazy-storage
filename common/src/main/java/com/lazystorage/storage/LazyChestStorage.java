package com.lazystorage.storage;

import com.lazystorage.chest.ContainerInsert;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.routing.StorageRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

import java.util.function.Consumer;

/** A Lazy Chest as a network storage. */
public record LazyChestStorage(LazyChestBlockEntity chest) implements NetworkStorage {

    @Override
    public BlockPos pos() {
        return chest.getBlockPos();
    }

    @Override
    public StorageRules rules() {
        return chest.rules();
    }

    @Override
    public boolean isLazyChest() {
        return true;
    }

    @Override
    public void forEachStack(Consumer<ItemStack> visitor) {
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            ItemStack stack = chest.getItem(slot);
            if (!stack.isEmpty()) {
                visitor.accept(stack);
            }
        }
    }

    @Override
    public boolean contains(ItemStack prototype) {
        return chest.hasAnyMatching(s -> ItemStack.isSameItemSameComponents(s, prototype));
    }

    @Override
    public ItemStack extract(ItemStack prototype, int amount) {
        int wanted = Math.min(amount, prototype.getMaxStackSize());
        ItemStack result = ItemStack.EMPTY;
        // Take from the end so a sorted chest keeps its front tidy.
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
        return result;
    }

    @Override
    public int simulateInsert(ItemStack stack) {
        return ContainerInsert.simulate(chest, stack, chest.getContainerSize());
    }

    @Override
    public ItemStack insert(ItemStack stack) {
        return ContainerInsert.insert(chest, stack, chest.getContainerSize());
    }
}
