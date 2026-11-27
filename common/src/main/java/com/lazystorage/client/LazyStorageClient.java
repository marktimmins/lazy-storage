package com.lazystorage.client;

import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.chest.ChestColor;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.BlockItemStateProperties;

/**
 * Client-side pieces shared by both loaders. Loader client entry points register these with their own
 * registration hooks (vanilla's register methods are private).
 */
public final class LazyStorageClient {

    /** Tint index 0 on the chest model is the dyeable body; the front (label face) is untinted. */
    public static final BlockColor LAZY_CHEST_BLOCK_COLOR = (state, level, pos, tintIndex) ->
            tintIndex == 0 && state.hasProperty(LazyChestBlock.COLOR) ? state.getValue(LazyChestBlock.COLOR).tint() : 0xFFFFFFFF;

    public static final ItemColor LAZY_CHEST_ITEM_COLOR = (stack, tintIndex) -> {
        if (tintIndex != 0) {
            return 0xFFFFFFFF;
        }
        ChestColor color = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).get(LazyChestBlock.COLOR);
        return color == null ? 0xFFFFFFFF : color.tint();
    };

    private LazyStorageClient() {
    }
}
