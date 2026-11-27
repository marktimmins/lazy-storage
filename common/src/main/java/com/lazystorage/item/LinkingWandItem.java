package com.lazystorage.item;

import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.storage.StorageControllerBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;

/**
 * Links chests to a Storage Controller wirelessly (SPEC.md 3.1).
 * <ol>
 *     <li>Right-click a controller: the wand remembers it (and glows).</li>
 *     <li>Right-click Lazy Chests: each click links or unlinks that chest.</li>
 *     <li>Sneak + right-click the air: forget the controller.</li>
 * </ol>
 */
public class LinkingWandItem extends Item {

    public LinkingWandItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        ItemStack wand = context.getItemInHand();
        BlockEntity target = level.getBlockEntity(pos);

        if (target instanceof StorageControllerBlockEntity controller) {
            if (!level.isClientSide) {
                wand.set(ModRegistry.LINKED_CONTROLLER, GlobalPos.of(level.dimension(), pos.immutable()));
                message(player, Component.translatable("lazystorage.wand.selected", controller.network().chests().size(), controller.range()));
                level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.2f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (target instanceof LazyChestBlockEntity chest) {
            if (!level.isClientSide) {
                linkOrUnlink(level, pos, player, wand, chest);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    private static void linkOrUnlink(Level level, BlockPos pos, Player player, ItemStack wand, LazyChestBlockEntity chest) {
        GlobalPos selected = wand.get(ModRegistry.LINKED_CONTROLLER);
        if (selected == null) {
            message(player, Component.translatable("lazystorage.wand.no_controller"));
            return;
        }
        if (!selected.dimension().equals(level.dimension())) {
            message(player, Component.translatable("lazystorage.wand.other_dimension"));
            return;
        }
        if (!level.isLoaded(selected.pos()) || !(level.getBlockEntity(selected.pos()) instanceof StorageControllerBlockEntity controller)) {
            message(player, Component.translatable("lazystorage.wand.controller_missing"));
            return;
        }
        if (controller.isLinked(pos) && selected.pos().equals(chest.controllerPos())) {
            controller.unlink(pos);
            message(player, Component.translatable("lazystorage.wand.unlinked", controller.network().chests().size()));
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 1.0f, 0.8f);
            return;
        }
        if (controller.link(chest) == StorageControllerBlockEntity.LinkResult.OUT_OF_RANGE) {
            message(player, Component.translatable("lazystorage.wand.out_of_range", controller.distanceTo(pos), controller.range()));
            return;
        }
        message(player, Component.translatable("lazystorage.wand.linked", controller.network().chests().size()));
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.6f);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack wand = player.getItemInHand(hand);
        if (player.isShiftKeyDown() && wand.has(ModRegistry.LINKED_CONTROLLER)) {
            if (!level.isClientSide) {
                wand.remove(ModRegistry.LINKED_CONTROLLER);
                message(player, Component.translatable("lazystorage.wand.cleared"));
            }
            return InteractionResultHolder.sidedSuccess(wand, level.isClientSide);
        }
        return InteractionResultHolder.pass(wand);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(ModRegistry.LINKED_CONTROLLER);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        GlobalPos selected = stack.get(ModRegistry.LINKED_CONTROLLER);
        if (selected == null) {
            tooltip.add(Component.translatable("lazystorage.wand.tooltip.unset").withStyle(ChatFormatting.GRAY));
        } else {
            BlockPos p = selected.pos();
            tooltip.add(Component.translatable("lazystorage.wand.tooltip.set", p.getX(), p.getY(), p.getZ()).withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.translatable("lazystorage.wand.tooltip.howto").withStyle(ChatFormatting.GRAY));
        }
    }

    private static void message(Player player, Component text) {
        if (player != null) {
            player.displayClientMessage(text, true);
        }
    }
}
