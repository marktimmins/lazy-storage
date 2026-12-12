package com.lazystorage.item;

import com.lazystorage.storage.ControllerUpgrades;
import com.lazystorage.storage.StorageControllerBlockEntity;
import net.minecraft.ChatFormatting;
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

import java.util.List;

/**
 * Extends a Storage Controller's link range (SPEC.md 3.1): 64 → 128 → 256 → whole dimension.
 * Applied with sneak + right-click on the controller, like every other upgrade (a plain right-click opens the
 * terminal, and vanilla hands a sneak-click with an item straight to {@link #useOn}).
 */
public class RangeUpgradeItem extends Item {

    public RangeUpgradeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (!(level.getBlockEntity(context.getClickedPos()) instanceof StorageControllerBlockEntity controller)) {
            if (!level.isClientSide()) {
                message(context.getPlayer(), Component.translatable("lazystorage.message.range_upgrade_target"));
            }
            return InteractionResult.SUCCESS;
        }
        if (!level.isClientSide()) {
            Player player = context.getPlayer();
            if (controller.upgradeRange()) {
                context.getItemInHand().consume(1, player);
                level.playSound(null, context.getClickedPos(), SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.6f, 1.4f);
                message(player, Component.translatable("lazystorage.message.range_upgraded", controller.rangeLabel()));
            } else {
                message(player, Component.translatable("lazystorage.message.range_max", controller.rangeLabel()));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display,
                                java.util.function.Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.lazystorage.range_upgrade.tooltip",
                ControllerUpgrades.rangeLabel(0), ControllerUpgrades.rangeLabel(1), ControllerUpgrades.rangeLabel(2),
                ControllerUpgrades.rangeLabel(3))
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("item.lazystorage.range_upgrade.howto").withStyle(ChatFormatting.GRAY));
    }

    private static void message(Player player, Component text) {
        if (player != null) {
            player.sendOverlayMessage(text);
        }
    }
}
