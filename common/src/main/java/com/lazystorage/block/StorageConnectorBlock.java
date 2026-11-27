package com.lazystorage.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * Attaches a foreign (modded or vanilla) inventory to the network. {@code FACING} points at the
 * inventory it connects to: placing it against a block makes it face that block.
 * Placeholder for M0; the capability/Transfer API bridge arrives in M3.
 */
public class StorageConnectorBlock extends DirectionalBlock {

    public static final MapCodec<StorageConnectorBlock> CODEC = simpleCodec(StorageConnectorBlock::new);

    public StorageConnectorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends DirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace().getOpposite());
    }
}
