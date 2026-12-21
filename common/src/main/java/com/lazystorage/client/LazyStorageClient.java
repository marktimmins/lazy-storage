package com.lazystorage.client;

import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.chest.ChestColor;
import com.lazystorage.chest.ChestUpgrades;
import com.lazystorage.registry.ModRegistry;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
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

    /** Chest model tint index 0: the dyeable planks layer, by the block's colour. */
    public static final BlockTintSource CHEST_COLOR_TINT = new BlockTintSource() {
        @Override
        public int color(BlockState state) {
            return state.hasProperty(LazyChestBlock.COLOR) ? state.getValue(LazyChestBlock.COLOR).tint() : 0xFFFFFFFF;
        }

        @Override
        public Set<Property<?>> relevantProperties() {
            return Set.of(LazyChestBlock.COLOR);
        }
    };

    /** Chest model tint index 1: the corner brackets, by stack tier. The frame overlay is untinted. */
    public static final BlockTintSource CORNER_TINT = new BlockTintSource() {
        @Override
        public int color(BlockState state) {
            return state.hasProperty(LazyChestBlock.TIER) ? cornerTint(state.getValue(LazyChestBlock.TIER)) : 0xFFFFFFFF;
        }

        @Override
        public Set<Property<?>> relevantProperties() {
            return Set.of(LazyChestBlock.TIER);
        }
    };

    /** The block's tint layers, in tint-index order. */
    public static final List<BlockTintSource> LAZY_CHEST_TINTS = List.of(CHEST_COLOR_TINT, CORNER_TINT);

    /** Item tint {@code lazystorage:chest_color} (used by {@code items/lazy_chest.json}): the colour in its block state. */
    public record ChestColorTint() implements ItemTintSource {
        public static final MapCodec<ChestColorTint> MAP_CODEC = MapCodec.unit(new ChestColorTint());

        @Override
        public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
            ChestColor color = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).get(LazyChestBlock.COLOR);
            return color == null ? 0xFFFFFFFF : color.tint();
        }

        @Override
        public MapCodec<ChestColorTint> type() {
            return MAP_CODEC;
        }
    }

    /** Item tint {@code lazystorage:corner_tier}: the corner colour for the item's stack upgrade tier. */
    public record CornerTint() implements ItemTintSource {
        public static final MapCodec<CornerTint> MAP_CODEC = MapCodec.unit(new CornerTint());

        @Override
        public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
            return cornerTint(stack.getOrDefault(ModRegistry.CHEST_UPGRADES, ChestUpgrades.DEFAULT).stackTier());
        }

        @Override
        public MapCodec<CornerTint> type() {
            return MAP_CODEC;
        }
    }

    private LazyStorageClient() {
    }
}
