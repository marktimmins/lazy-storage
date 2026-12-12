package com.lazystorage.item;

import com.lazystorage.chest.ChestUpgrades;
import com.lazystorage.registry.ModRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import java.util.List;

/** Lazy Chest item: shows capacity in the tooltip so upgraded chests are easy to tell apart. */
public class LazyChestItem extends BlockItem {

    public LazyChestItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display,
                                java.util.function.Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        ChestUpgrades upgrades = stack.getOrDefault(ModRegistry.CHEST_UPGRADES, ChestUpgrades.DEFAULT);
        tooltip.accept(Component.translatable("lazystorage.tooltip.slots", upgrades.visibleSlots(), ChestUpgrades.maxVisibleSlots())
                .withStyle(ChatFormatting.GRAY));
    }
}
