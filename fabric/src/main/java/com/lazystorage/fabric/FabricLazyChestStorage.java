package com.lazystorage.fabric;

import com.lazystorage.chest.LazyChestBlockEntity;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.item.base.SingleStackStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.CombinedSlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * A Lazy Chest as a Fabric Transfer API storage for pipes and other mods, matching NeoForge's
 * {@code LazyChestItemHandler} (same behaviour on both loaders):
 * <ul>
 *     <li>extracting never hands out more than the item's normal stack size at once, even from a slot holding 16
 *     swords (a counted stack);</li>
 *     <li>a slot takes items up to the chest's own per-item limit, so piped-in swords join a counted stack (Fabric's
 *     stock wrapper would cap unstackables at 1).</li>
 * </ul>
 */
final class FabricLazyChestStorage extends CombinedSlottedStorage<ItemVariant, FabricLazyChestStorage.Slot> {

    FabricLazyChestStorage(LazyChestBlockEntity chest) {
        super(slots(chest));
    }

    private static List<Slot> slots(LazyChestBlockEntity chest) {
        List<Slot> slots = new ArrayList<>(chest.getContainerSize());
        for (int i = 0; i < chest.getContainerSize(); i++) {
            slots.add(new Slot(chest, i));
        }
        return slots;
    }

    static final class Slot extends SingleStackStorage {

        private final LazyChestBlockEntity chest;
        private final int index;

        Slot(LazyChestBlockEntity chest, int index) {
            this.chest = chest;
            this.index = index;
        }

        @Override
        protected ItemStack getStack() {
            return chest.getItem(index);
        }

        @Override
        protected void setStack(ItemStack stack) {
            chest.setItem(index, stack);
        }

        @Override
        protected boolean canInsert(ItemVariant variant) {
            return chest.canPlaceItem(index, variant.toStack());
        }

        @Override
        protected int getCapacity(ItemVariant variant) {
            return chest.getMaxStackSize(variant.toStack());
        }

        @Override
        public long extract(ItemVariant variant, long maxAmount, TransactionContext transaction) {
            // At most one normal stack at a time, so a counted stack is never handed out whole.
            return super.extract(variant, Math.min(maxAmount, variant.toStack().getMaxStackSize()), transaction);
        }

        @Override
        protected void onFinalCommit() {
            chest.setChanged();
        }
    }
}
