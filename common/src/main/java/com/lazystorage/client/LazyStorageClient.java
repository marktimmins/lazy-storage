package com.lazystorage.client;

import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.chest.ChestColor;
import com.lazystorage.chest.ChestUpgrades;
import com.lazystorage.registry.ModRegistry;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.BlockItemStateProperties;

/**
 * Client-side pieces shared by both loaders. Loader client entry points register these with their own
 * registration hooks (vanilla's register methods are private).
 */
public final class LazyStorageClient {

    /**
     * Corner bracket colour by stack upgrade tier: wood (none), iron, gold, diamond, netherite. The corner texture is
     * greyscale, so these multiply it.
     */
    private static final int[] CORNER_TINTS = {0xFF9A7650, 0xFFFFFFFF, 0xFFF5C935, 0xFF55E6DC, 0xFF5A4F52};

    public static int cornerTint(int tier) {
        return CORNER_TINTS[Math.clamp(tier, 0, CORNER_TINTS.length - 1)];
    }

    /**
     * Chest model tint indices: 0 is the dyeable planks layer, 1 the corner brackets (by stack tier). The frame
     * overlay is untinted.
     */
    public static final BlockColor LAZY_CHEST_BLOCK_COLOR = (state, level, pos, tintIndex) -> {
        if (tintIndex == 0 && state.hasProperty(LazyChestBlock.COLOR)) {
            return state.getValue(LazyChestBlock.COLOR).tint();
        }
        if (tintIndex == 1 && state.hasProperty(LazyChestBlock.TIER)) {
            return cornerTint(state.getValue(LazyChestBlock.TIER));
        }
        return 0xFFFFFFFF;
    };

    public static final ItemColor LAZY_CHEST_ITEM_COLOR = (stack, tintIndex) -> {
        if (tintIndex == 1) {
            return cornerTint(stack.getOrDefault(ModRegistry.CHEST_UPGRADES, ChestUpgrades.DEFAULT).stackTier());
        }
        if (tintIndex != 0) {
            return 0xFFFFFFFF;
        }
        ChestColor color = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).get(LazyChestBlock.COLOR);
        return color == null ? 0xFFFFFFFF : color.tint();
    };

    private LazyStorageClient() {
    }
}
