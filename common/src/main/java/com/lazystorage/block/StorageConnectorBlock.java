package com.lazystorage.block;

import com.lazystorage.item.LinkingWandItem;
import com.lazystorage.storage.NetworkLinking;
import com.lazystorage.storage.StorageConnectorBlockEntity;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Attaches another block's inventory (a barrel, a modded chest, drawers...) to a storage network. {@code FACING}
 * points at the inventory: place it against the block you want to connect. Link it like a Lazy Chest (wand or
 * auto-link). Right-click it to see what it's connected to.
 */
public class StorageConnectorBlock extends DirectionalBlock implements EntityBlock {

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

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StorageConnectorBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        NetworkLinking.autoLink(level, pos, placer);
    }

    /** The Linking Wand links/unlinks on a plain click; other items fall through to the status message. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        return stack.getItem() instanceof LinkingWandItem
                ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** Shows what the connector is attached to and whether it's linked. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof StorageConnectorBlockEntity connector) {
            Component target = level.getBlockState(connector.targetPos()).getBlock().getName();
            Component status = connector.storage() == null
                    ? Component.translatable("lazystorage.connector.no_inventory", target).withStyle(ChatFormatting.RED)
                    : Component.translatable("lazystorage.connector.connected", target);
            Component link = connector.controllerPos() == null
                    ? Component.translatable("lazystorage.connector.unlinked").withStyle(ChatFormatting.GRAY)
                    : Component.translatable("lazystorage.connector.linked").withStyle(ChatFormatting.AQUA);
            player.displayClientMessage(Component.empty().append(status).append(" · ").append(link), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
