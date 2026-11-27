package com.lazystorage.item;

import com.lazystorage.chest.ChestUpgrades;
import com.lazystorage.chest.LazyChestBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * A stack upgrade for a Lazy Chest (SPEC.md 3.3 / 3.4): Iron x2, Gold x4, Diamond x8, Netherite x16. Applied with
 * sneak + right-click ({@link com.lazystorage.chest.LazyChestInteractions}). A higher tier replaces a lower one,
 * which is used up (each tier is crafted from the one before).
 */
public class StackUpgradeItem extends Item {

    private final int tier;

    public StackUpgradeItem(int tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    /** 1 = iron ... 4 = netherite (see {@link ChestUpgrades#STACK_MULTIPLIERS}). */
    public int tier() {
        return tier;
    }

    public int multiplier() {
        return ChestUpgrades.STACK_MULTIPLIERS[tier];
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int m = multiplier();
        tooltip.add(Component.translatable("item.lazystorage.stack_upgrade.tooltip", m, 64 * m,
                LazyChestBlockEntity.COUNTED_STACK * m).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.lazystorage.stack_upgrade.howto").withStyle(ChatFormatting.GRAY));
    }
}
