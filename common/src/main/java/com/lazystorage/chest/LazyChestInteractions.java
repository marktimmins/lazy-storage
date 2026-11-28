package com.lazystorage.chest;

import com.lazystorage.block.LazyChestBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.lazystorage.item.StackUpgradeItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Applying items to a Lazy Chest: <b>sneak + right-click</b> (SPEC.md 3.3).
 * <ul>
 *     <li>ender pearl: +9 slots (one row)</li>
 *     <li>stack upgrade: x2 to x16 per slot (a higher tier replaces a lower one)</li>
 *     <li>any dye (vanilla or {@code c:dyes/*}): recolour; a sponge removes the colour</li>
 *     <li>named name tag: label (shown on the front)</li>
 * </ul>
 * A plain right-click always opens the chest, so these items are never used up by accident.
 * <p>
 * Vanilla never offers a sneak-click to the block when the player holds an item, so each loader calls
 * {@link #onUseBlock} from its "right-click block" event (Fabric {@code UseBlockCallback}, NeoForge
 * {@code PlayerInteractEvent.RightClickBlock}). It runs on both client and server; only the server changes anything.
 */
public final class LazyChestInteractions {

    private LazyChestInteractions() {
    }

    /** @return {@link InteractionResult#PASS} to let vanilla carry on, anything else to stop it. */
    public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!player.isSecondaryUseActive() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hit.getBlockPos();
        if (!(level.getBlockState(pos).getBlock() instanceof LazyChestBlock)) {
            return InteractionResult.PASS;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (!isApplicable(stack, level.getBlockState(pos))) {
            return InteractionResult.PASS;
        }
        // Changing a chest is building: respect adventure mode, spawn protection and the world border. (Claim mods
        // cancel the right-click itself; each loader registers this hook late so they get to run first.)
        if (!player.mayUseItemAt(pos, hit.getDirection(), stack) || !level.mayInteract(player, pos)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof LazyChestBlockEntity chest) {
            apply(player, level, pos, stack, chest);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** A sponge, dry or wet, washes the colour off. */
    private static boolean isSponge(ItemStack stack) {
        return stack.is(Items.SPONGE) || stack.is(Items.WET_SPONGE);
    }

    private static boolean isApplicable(ItemStack stack, BlockState state) {
        if (stack.is(Items.ENDER_PEARL) || stack.getItem() instanceof StackUpgradeItem
                || (stack.is(Items.NAME_TAG) && stack.has(DataComponents.CUSTOM_NAME))) {
            return true;
        }
        ChestColor dye = isSponge(stack) ? ChestColor.NONE : ChestColor.fromDye(stack);
        return dye != null && state.getValue(LazyChestBlock.COLOR) != dye;
    }

    private static void apply(Player player, Level level, BlockPos pos, ItemStack stack, LazyChestBlockEntity chest) {
        if (stack.is(Items.ENDER_PEARL)) {
            if (chest.addPearl()) {
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.ENDER_EYE_DEATH, SoundSource.BLOCKS, 0.8f, 1.2f);
                player.displayClientMessage(Component.translatable("lazystorage.message.capacity", chest.visibleSlots()), true);
            } else {
                player.displayClientMessage(Component.translatable("lazystorage.message.max_capacity", chest.visibleSlots()), true);
            }
            return;
        }
        if (stack.getItem() instanceof StackUpgradeItem upgrade) {
            if (chest.applyStackTier(upgrade.tier())) {
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.8f, 1.2f);
                player.displayClientMessage(Component.translatable("lazystorage.message.stack_upgraded", chest.multiplier()), true);
            } else {
                player.displayClientMessage(Component.translatable("lazystorage.message.stack_upgrade_lower", chest.multiplier()), true);
            }
            return;
        }
        if (stack.is(Items.NAME_TAG)) {
            chest.rename(stack.getHoverName());
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0f, 1.0f);
            return;
        }
        boolean sponge = isSponge(stack);
        ChestColor color = sponge ? ChestColor.NONE : ChestColor.fromDye(stack);
        BlockState state = level.getBlockState(pos);
        level.setBlock(pos, state.setValue(LazyChestBlock.COLOR, color), Block.UPDATE_ALL);
        if (!sponge) {
            stack.consume(1, player);
        }
        level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0f, 1.0f);
    }
}
