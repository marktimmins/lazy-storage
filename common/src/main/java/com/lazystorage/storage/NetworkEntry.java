package com.lazystorage.storage;

import it.unimi.dsi.fastutil.Hash;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * One line of the controller's merged view: an item type (item + components, count 1) and the total stored
 * across every linked chest.
 */
public record NetworkEntry(ItemStack prototype, long count) {

    /** Hashes and compares stacks by item and components, ignoring the count (for maps keyed by item type). */
    public static final Hash.Strategy<ItemStack> ITEM_TYPE = new Hash.Strategy<>() {
        @Override
        public int hashCode(ItemStack stack) {
            return stack == null ? 0 : ItemStack.hashItemAndComponents(stack);
        }

        @Override
        public boolean equals(ItemStack a, ItemStack b) {
            return a == b || a != null && b != null && ItemStack.isSameItemSameComponents(a, b);
        }
    };

    public static final StreamCodec<RegistryFriendlyByteBuf, NetworkEntry> STREAM_CODEC = StreamCodec.composite(
            ItemStack.STREAM_CODEC, NetworkEntry::prototype,
            ByteBufCodecs.VAR_LONG, NetworkEntry::count,
            NetworkEntry::new);

    public static final StreamCodec<RegistryFriendlyByteBuf, List<NetworkEntry>> LIST_STREAM_CODEC =
            STREAM_CODEC.apply(ByteBufCodecs.list());

    /** Same item types with the same counts, in the same order (used to skip sending unchanged contents). */
    public static boolean sameContents(List<NetworkEntry> a, List<NetworkEntry> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            NetworkEntry x = a.get(i);
            NetworkEntry y = b.get(i);
            if (x.count != y.count || !ItemStack.isSameItemSameComponents(x.prototype, y.prototype)) {
                return false;
            }
        }
        return true;
    }
}
