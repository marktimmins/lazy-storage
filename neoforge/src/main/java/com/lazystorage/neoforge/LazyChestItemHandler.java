package com.lazystorage.neoforge;

import com.lazystorage.chest.LazyChestBlockEntity;
import net.neoforged.neoforge.transfer.DelegatingResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * The Lazy Chest's item handler for pipes and other mods: NeoForge's wrapper of the chest's container, which already
 * fills a slot up to the chest's per-item limit (so piped-in swords join a counted stack, SPEC.md 3.4), with one
 * change: extracting never takes more than the item's normal stack size from one slot, even from a slot holding 16
 * swords. Matches Fabric's {@code FabricLazyChestStorage}.
 */
public class LazyChestItemHandler extends DelegatingResourceHandler<ItemResource> {

    public LazyChestItemHandler(LazyChestBlockEntity chest) {
        super(() -> VanillaContainerWrapper.of(chest)); // looked up each time: the chest grows with pearls
    }

    @Override
    public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
        return super.extract(index, resource, Math.min(amount, resource.getMaxStackSize()), transaction);
    }

    @Override
    public int extract(ItemResource resource, int amount, TransactionContext transaction) {
        // Slot by slot, so each slot's cap above applies.
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        int extracted = 0;
        for (int index = 0; index < size() && extracted < amount; index++) {
            extracted += extract(index, resource, amount - extracted, transaction);
        }
        return extracted;
    }
}
