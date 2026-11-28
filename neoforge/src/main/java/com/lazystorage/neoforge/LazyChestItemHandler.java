package com.lazystorage.neoforge;

import com.lazystorage.chest.LazyChestBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

/**
 * The Lazy Chest's item handler for pipes and other mods. Like vanilla's wrapper, with two changes for counted
 * stacks (SPEC.md 3.4):
 * <ul>
 *     <li>extracting never hands out more than the item's normal stack size, even from a slot holding 16 swords,
 *     and a simulated extract says the same as the real one;</li>
 *     <li>inserting fills a slot up to the chest's per-item limit, so piped-in swords join a counted stack.</li>
 * </ul>
 */
public class LazyChestItemHandler extends InvWrapper {

    private final LazyChestBlockEntity chest;

    public LazyChestItemHandler(LazyChestBlockEntity chest) {
        super(chest);
        this.chest = chest;
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        ItemStack stack = chest.getItem(slot);
        return super.extractItem(slot, stack.isEmpty() ? amount : Math.min(amount, stack.getMaxStackSize()), simulate);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (!chest.canPlaceItem(slot, stack)) {
            return stack;
        }
        ItemStack existing = chest.getItem(slot);
        if (!existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing, stack)) {
            return stack;
        }
        int room = chest.getMaxStackSize(stack) - existing.getCount();
        if (room <= 0) {
            return stack;
        }
        int moved = Math.min(room, stack.getCount());
        if (!simulate) {
            if (existing.isEmpty()) {
                chest.setItem(slot, stack.copyWithCount(moved));
            } else {
                existing.grow(moved);
            }
            chest.setChanged();
        }
        return moved == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - moved);
    }

    @Override
    public int getSlotLimit(int slot) {
        return Math.max(super.getSlotLimit(slot), LazyChestBlockEntity.countedStack());
    }
}
