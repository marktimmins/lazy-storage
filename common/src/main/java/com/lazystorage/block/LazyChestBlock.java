package com.lazystorage.block;

import com.lazystorage.chest.ChestColor;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.chest.LazyChestMenu;
import com.lazystorage.platform.Services;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * The upgradeable chest (SPEC.md 3.3). Always a single block: there are no double Lazy Chests, because pearl
 * upgrades already make one chest as big as you like (a vanilla double chest converts into two Lazy Chests).
 * <p>
 * In-world upgrades, all with a plain right-click:
 * <ul>
 *     <li>ender pearl: +9 slots (one row)</li>
 *     <li>any dye (vanilla or {@code c:dyes/*}): recolour; a sponge removes the colour</li>
 *     <li>named name tag: label (shown on the front)</li>
 * </ul>
 * Sneak-right-click with an item skips these (vanilla behaviour), so items can still be used normally nearby.
 */
public class LazyChestBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public static final MapCodec<LazyChestBlock> CODEC = simpleCodec(LazyChestBlock::new);
    public static final EnumProperty<ChestColor> COLOR = EnumProperty.create("color", ChestColor.class);

    public LazyChestBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(COLOR, ChestColor.NONE));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LazyChestBlockEntity(pos, state);
    }

    // ---- interaction ------------------------------------------------------------------------------------------

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof LazyChestBlockEntity chest) {
            Services.PLATFORM.openMenu(serverPlayer,
                    new SimpleMenuProvider((id, inventory, p) -> new LazyChestMenu(id, inventory, chest), chest.getDisplayName()),
                    LazyChestMenu.viewRowsFor(chest));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof LazyChestBlockEntity chest)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        if (stack.is(Items.ENDER_PEARL)) {
            if (!level.isClientSide) {
                if (chest.addPearl()) {
                    stack.consume(1, player);
                    level.playSound(null, pos, SoundEvents.ENDER_EYE_DEATH, SoundSource.BLOCKS, 0.8f, 1.2f);
                    player.displayClientMessage(Component.translatable("lazystorage.message.capacity", chest.visibleSlots()), true);
                } else {
                    player.displayClientMessage(Component.translatable("lazystorage.message.max_capacity", chest.visibleSlots()), true);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        ChestColor dye = ChestColor.fromDye(stack);
        boolean sponge = stack.is(Items.SPONGE);
        if (dye != null || sponge) {
            ChestColor target = sponge ? ChestColor.NONE : dye;
            if (state.getValue(COLOR) == target) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(COLOR, target), Block.UPDATE_ALL);
                if (!sponge) {
                    stack.consume(1, player);
                }
                level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0f, 1.0f);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        if (stack.is(Items.NAME_TAG) && stack.has(DataComponents.CUSTOM_NAME)) {
            if (!level.isClientSide) {
                chest.rename(stack.getHoverName());
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0f, 1.0f);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    // ---- breaking & redstone ----------------------------------------------------------------------------------

    /** Contents spill (SPEC.md 3.3); upgrades, colour and label stay on the dropped item via the loot table. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        Containers.dropContentsOnDestroy(state, newState, level, pos);
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos));
    }
}
