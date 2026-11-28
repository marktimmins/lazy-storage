package com.lazystorage.block;

import com.lazystorage.chest.ChestColor;
import com.lazystorage.chest.ChestUpgrades;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.chest.LazyChestMenu;
import com.lazystorage.item.LinkingWandItem;
import com.lazystorage.platform.Services;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import com.lazystorage.storage.NetworkLinking;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * The upgradeable chest (SPEC.md 3.3). Always a single block: there are no double Lazy Chests, because pearl
 * upgrades already make one chest as big as you like (a vanilla double chest converts into two Lazy Chests).
 * <p>
 * Items (ender pearls, dyes, sponge, name tags) are applied with sneak + right-click; see
 * {@link com.lazystorage.chest.LazyChestInteractions}.
 */
public class LazyChestBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public static final MapCodec<LazyChestBlock> CODEC = simpleCodec(LazyChestBlock::new);
    public static final EnumProperty<ChestColor> COLOR = EnumProperty.create("color", ChestColor.class);
    /** The stack upgrade tier (0 = none ... 4 = netherite), mirrored from the block entity so the corners can be tinted. */
    public static final IntegerProperty TIER = IntegerProperty.create("tier", 0, com.lazystorage.config.ServerConfig.STACK_TIERS - 1);

    public LazyChestBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(COLOR, ChestColor.NONE).setValue(TIER, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, COLOR, TIER);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        int tier = context.getItemInHand().getOrDefault(ModRegistry.CHEST_UPGRADES, ChestUpgrades.DEFAULT).stackTier();
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(TIER, Math.clamp(tier, 0, com.lazystorage.config.ServerConfig.STACK_TIERS - 1));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LazyChestBlockEntity(pos, state);
    }

    /** Auto-links to a touching controller or linked network member (see {@link NetworkLinking}). */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        NetworkLinking.autoLink(level, pos, placer);
    }

    // ---- interaction ------------------------------------------------------------------------------------------

    /** Auto-sort and the auto front icon: scheduled by {@link LazyChestBlockEntity#setChanged}. */
    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof LazyChestBlockEntity chest) {
            chest.recheckOpen();
            chest.autoSortTick();
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof LazyChestBlockEntity chest) {
            chest.syncTierState(); // chests upgraded before the corners were tinted
            Services.PLATFORM.openMenu(serverPlayer,
                    new SimpleMenuProvider((id, inventory, p) -> new LazyChestMenu(id, inventory, chest), chest.getDisplayName()),
                    LazyChestMenu.viewRowsFor(chest));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * A plain right-click with any item opens the chest; items are applied with sneak + right-click instead
     * ({@link com.lazystorage.chest.LazyChestInteractions}). The Linking Wand is the exception: it acts on a plain
     * click too, since it's a tool that is never used up.
     */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        return stack.getItem() instanceof LinkingWandItem
                ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    // ---- breaking & redstone ----------------------------------------------------------------------------------

    /** Contents spill (SPEC.md 3.3); upgrades, colour and label stay on the dropped item via the loot table. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof LazyChestBlockEntity chest) {
            chest.spillContents(); // counted stacks drop as single items
            level.updateNeighbourForOutputSignal(pos, state.getBlock());
        }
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
