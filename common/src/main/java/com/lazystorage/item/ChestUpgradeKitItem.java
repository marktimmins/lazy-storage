package com.lazystorage.item;

import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.registry.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import java.util.ArrayList;
import java.util.List;

/**
 * Converts a placed vanilla chest into a Lazy Chest in place, keeping its contents (SPEC.md 3.3).
 * <p>
 * A vanilla double chest needs <b>two</b> kits (one per half) and becomes two separate single Lazy Chests, each
 * keeping its half's contents. Lazy Chests never form double chests: pearl upgrades make one chest as big as needed.
 */
public class ChestUpgradeKitItem extends Item {

    public ChestUpgradeKitItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.CHEST)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity)) {
            return InteractionResult.PASS;
        }

        // Collect every half first, then replace them all, so no half ever sees a half-converted neighbour.
        List<BlockPos> halves = new ArrayList<>(List.of(pos));
        if (state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos otherPos = pos.relative(ChestBlock.getConnectedDirection(state));
            if (level.getBlockState(otherPos).is(Blocks.CHEST)) {
                halves.add(otherPos);
            }
        }
        Player player = context.getPlayer();
        ItemStack kits = context.getItemInHand();
        boolean creative = player != null && player.getAbilities().instabuild;
        if (!creative && kits.getCount() < halves.size()) {
            if (player != null) {
                player.sendOverlayMessage(Component.translatable("lazystorage.message.kit_needs_two"));
            }
            return InteractionResult.FAIL;
        }

        List<BlockState> states = new ArrayList<>();
        List<List<ItemStack>> contents = new ArrayList<>();
        for (BlockPos half : halves) {
            BlockState halfState = level.getBlockState(half);
            states.add(halfState);
            List<ItemStack> items = new ArrayList<>();
            if (level.getBlockEntity(half) instanceof ChestBlockEntity chest) {
                takeContents(chest, context, items);
            }
            contents.add(items);
        }

        // UPDATE_KNOWN_SHAPE: the not-yet-converted vanilla half mustn't react to its partner disappearing.
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (int i = 0; i < halves.size(); i++) {
            level.setBlock(halves.get(i), ModRegistry.LAZY_CHEST.defaultBlockState()
                    .setValue(LazyChestBlock.FACING, states.get(i).getValue(ChestBlock.FACING)), flags);
        }
        for (int i = 0; i < halves.size(); i++) {
            BlockPos half = halves.get(i);
            List<ItemStack> items = contents.get(i);
            if (level.getBlockEntity(half) instanceof LazyChestBlockEntity lazyChest) {
                if (player != null) {
                    lazyChest.setPlacerId(player.getUUID());
                }
                for (int slot = 0; slot < items.size(); slot++) {
                    lazyChest.setItem(slot, items.get(slot));
                }
            } else {
                items.forEach(stack -> Block.popResource(level, half, stack)); // never lose items
            }
            level.updateNeighborsAt(half, ModRegistry.LAZY_CHEST);
        }

        level.playSound(null, pos, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.8f, 1.2f);
        kits.consume(halves.size(), player);
        return InteractionResult.CONSUME;
    }

    /** Moves all items out of a vanilla chest (generating loot first, so unopened loot chests aren't wasted). */
    private static void takeContents(ChestBlockEntity chest, UseOnContext context, List<ItemStack> out) {
        chest.unpackLootTable(context.getPlayer());
        for (int i = 0; i < chest.getContainerSize(); i++) {
            ItemStack stack = chest.getItem(i);
            if (!stack.isEmpty()) {
                out.add(stack.copy());
            }
        }
        chest.clearContent();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display,
                                java.util.function.Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.lazystorage.chest_upgrade_kit.tooltip").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
