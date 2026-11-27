package com.lazystorage.neoforge;

import com.lazystorage.storage.NetworkStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.function.Consumer;

/** Any NeoForge item handler (vanilla containers, modded chests, drawers...) as a network storage. */
public record NeoForgeItemStorage(IItemHandler handler, BlockPos pos) implements NetworkStorage {

    @Override
    public void forEachStack(Consumer<ItemStack> visitor) {
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                visitor.accept(stack);
            }
        }
    }

    @Override
    public ItemStack extract(ItemStack prototype, int amount) {
        int wanted = Math.min(amount, prototype.getMaxStackSize());
        ItemStack result = ItemStack.EMPTY;
        for (int slot = handler.getSlots() - 1; slot >= 0 && wanted > 0; slot--) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.isEmpty() || !ItemStack.isSameItemSameComponents(stack, prototype)) {
                continue;
            }
            ItemStack taken = handler.extractItem(slot, Math.min(wanted, stack.getCount()), false);
            if (taken.isEmpty()) {
                continue;
            }
            wanted -= taken.getCount();
            if (result.isEmpty()) {
                result = taken.copy();
            } else {
                result.grow(taken.getCount());
            }
        }
        return result;
    }

    @Override
    public int simulateInsert(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        return stack.getCount() - ItemHandlerHelper.insertItemStacked(handler, stack.copy(), true).getCount();
    }

    @Override
    public ItemStack insert(ItemStack stack) {
        return stack.isEmpty() ? stack : ItemHandlerHelper.insertItemStacked(handler, stack, false);
    }
}
