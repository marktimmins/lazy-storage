package com.lazystorage.chest;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Display-only copies of item stacks (decision 65). Front icons are synced in every chest's update tag, so a stack
 * with heavy data (a shulker box full of books) would bloat chunk packets until players can't load the chunk.
 * An icon keeps only the item and the few components that change how it looks.
 */
public final class IconStacks {

    /** Components that change an item's look and stay small. */
    private static final List<DataComponentType<?>> LOOKS = List.of(
            DataComponents.DYED_COLOR,
            DataComponents.POTION_CONTENTS,
            DataComponents.CUSTOM_MODEL_DATA,
            DataComponents.BASE_COLOR);

    private IconStacks() {
    }

    /** A count-1 copy with just the item, its look-changing components, and its enchantment glint. */
    public static ItemStack forDisplay(ItemStack stack) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack icon = new ItemStack(stack.getItem());
        for (DataComponentType<?> type : LOOKS) {
            copy(stack, icon, type);
        }
        if (stack.hasFoil() && !icon.hasFoil()) {
            icon.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        return icon;
    }

    private static <T> void copy(ItemStack from, ItemStack to, DataComponentType<T> type) {
        T value = from.get(type);
        if (value != null) {
            to.set(type, value);
        }
    }
}
