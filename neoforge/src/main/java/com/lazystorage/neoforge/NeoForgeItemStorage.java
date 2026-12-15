package com.lazystorage.neoforge;

import com.lazystorage.storage.NetworkStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.function.Consumer;

/** Any NeoForge item handler (vanilla containers, modded chests, drawers...) as a network storage. */
public record NeoForgeItemStorage(ResourceHandler<ItemResource> handler, BlockPos pos) implements NetworkStorage {

    @Override
    public void forEachStack(Consumer<ItemStack> visitor) {
        for (int index = 0; index < handler.size(); index++) {
            ItemResource resource = handler.getResource(index);
            int amount = handler.getAmountAsInt(index);
            if (!resource.isEmpty() && amount > 0) {
                visitor.accept(resource.toStack(amount));
            }
        }
    }

    @Override
    public ItemStack extract(ItemStack prototype, int amount) {
        int wanted = Math.min(amount, prototype.getMaxStackSize());
        if (prototype.isEmpty() || wanted <= 0) {
            return ItemStack.EMPTY;
        }
        ItemResource resource = ItemResource.of(prototype);
        int taken = 0;
        try (Transaction transaction = Transaction.openRoot()) {
            // From the last slot back, as before the transfer API.
            for (int index = handler.size() - 1; index >= 0 && taken < wanted; index--) {
                if (resource.equals(handler.getResource(index))) {
                    taken += handler.extract(index, resource, wanted - taken, transaction);
                }
            }
            transaction.commit();
        }
        return taken == 0 ? ItemStack.EMPTY : prototype.copyWithCount(taken);
    }

    @Override
    public int simulateInsert(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        try (Transaction transaction = Transaction.openRoot()) {
            return ResourceHandlerUtil.insertStacking(handler, ItemResource.of(stack), stack.getCount(), transaction);
        } // not committed: nothing moves
    }

    @Override
    public ItemStack insert(ItemStack stack) {
        if (stack.isEmpty()) {
            return stack;
        }
        int inserted;
        try (Transaction transaction = Transaction.openRoot()) {
            inserted = ResourceHandlerUtil.insertStacking(handler, ItemResource.of(stack), stack.getCount(), transaction);
            transaction.commit();
        }
        return inserted == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - inserted);
    }
}
