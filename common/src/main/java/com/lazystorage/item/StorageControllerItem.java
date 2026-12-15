package com.lazystorage.item;

import com.lazystorage.registry.ModRegistry;
import com.lazystorage.storage.ControllerUpgrades;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import java.util.List;

/** Storage Controller item: shows its link range, which it keeps when broken and re-placed. */
public class StorageControllerItem extends BlockItem {

    public StorageControllerItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display,
                                java.util.function.Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        int tier = stack.getOrDefault(ModRegistry.CONTROLLER_UPGRADES, ControllerUpgrades.DEFAULT).rangeTier();
        tooltip.accept(Component.translatable("lazystorage.tooltip.range", ControllerUpgrades.rangeLabel(tier)).withStyle(ChatFormatting.GRAY));
    }
}
