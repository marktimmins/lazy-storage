package com.lazystorage.fabric;

import com.lazystorage.storage.NetworkStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

import java.util.function.Consumer;

/** Any Fabric Transfer API item storage (vanilla containers, modded chests, drawers...) as a network storage. */
public record FabricItemStorage(Storage<ItemVariant> storage, BlockPos pos) implements NetworkStorage {

    @Override
    public void forEachStack(Consumer<ItemStack> visitor) {
        for (StorageView<ItemVariant> view : storage) {
            if (!view.isResourceBlank() && view.getAmount() > 0) {
                visitor.accept(view.getResource().toStack((int) Math.min(view.getAmount(), Integer.MAX_VALUE)));
            }
        }
    }

    @Override
    public ItemStack extract(ItemStack prototype, int amount) {
        try (Transaction transaction = Transaction.openOuter()) {
            long extracted = storage.extract(ItemVariant.of(prototype), Math.min(amount, prototype.getMaxStackSize()), transaction);
            transaction.commit();
            return extracted <= 0 ? ItemStack.EMPTY : prototype.copyWithCount((int) extracted);
        }
    }

    @Override
    public int simulateInsert(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        try (Transaction transaction = Transaction.openOuter()) {
            return (int) storage.insert(ItemVariant.of(stack), stack.getCount(), transaction); // never committed
        }
    }

    @Override
    public ItemStack insert(ItemStack stack) {
        if (stack.isEmpty()) {
            return stack;
        }
        try (Transaction transaction = Transaction.openOuter()) {
            long inserted = storage.insert(ItemVariant.of(stack), stack.getCount(), transaction);
            transaction.commit();
            stack.shrink((int) inserted);
            return stack;
        }
    }
}
