package com.lazystorage.chest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Clicks on a Lazy Chest's front icon slot (decision 56), shared by the chest screen and its rules tab
 * (decision 96). Server side.
 */
public final class FrontIconClicks {

    private FrontIconClicks() {
    }

    /**
     * Left-click with an item pins it (nothing is used up); right-click turns Auto off, or switches back to Auto
     * from Off or a pinned item. Left-click empty-handed opens the item picker on the client, which calls
     * {@link #pick}.
     */
    public static void click(LazyChestBlockEntity chest, boolean right, ItemStack carried) {
        if (right) {
            set(chest, chest.frontIcon().mode() == FrontIcon.Mode.AUTO ? FrontIcon.OFF : FrontIcon.DEFAULT);
        } else if (!carried.isEmpty()) {
            set(chest, FrontIcon.pin(carried));
        }
    }

    /** Pins an item chosen in the item picker, by its registry id (synced between client and server). */
    public static void pick(LazyChestBlockEntity chest, int itemId) {
        Item item = BuiltInRegistries.ITEM.byId(itemId);
        if (item != Items.AIR) {
            set(chest, FrontIcon.pin(new ItemStack(item)));
        }
    }

    public static void set(LazyChestBlockEntity chest, FrontIcon icon) {
        if (!icon.equals(chest.frontIcon())) {
            chest.setFrontIcon(icon);
            chest.playSound(icon.mode() == FrontIcon.Mode.PINNED ? SoundEvents.ITEM_FRAME_ADD_ITEM
                    : SoundEvents.ITEM_FRAME_REMOVE_ITEM, 1.0f);
        }
    }
}
