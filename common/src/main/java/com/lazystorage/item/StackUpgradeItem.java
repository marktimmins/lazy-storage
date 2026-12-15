package com.lazystorage.item;

import com.lazystorage.chest.LazyChestBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;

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

    /** 1 = iron ... 4 = netherite (see {@link com.lazystorage.config.ServerConfig#multiplier}). */
    public int tier() {
        return tier;
    }

    public int multiplier() {
        return com.lazystorage.config.ServerConfig.multiplier(tier);
    }

    /**
     * Reached when the upgrade is used on anything but a Lazy Chest (sneak-clicks on a chest are handled first, in
     * {@link com.lazystorage.chest.LazyChestInteractions}): say where it goes.
     */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!context.getLevel().isClientSide() && context.getPlayer() != null) {
            context.getPlayer().sendOverlayMessage(Component.translatable("lazystorage.message.stack_upgrade_target"));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display,
                                java.util.function.Consumer<Component> tooltip, TooltipFlag flag) {
        int m = multiplier();
        tooltip.accept(Component.translatable("item.lazystorage.stack_upgrade.tooltip", m, 64 * m,
                LazyChestBlockEntity.countedStack() * m).withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("item.lazystorage.stack_upgrade.howto").withStyle(ChatFormatting.GRAY));
    }
}
