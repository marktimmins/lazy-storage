package com.lazystorage.chest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.Locale;

/**
 * Per-chest sort order (SPEC.md section 6.1). Category sorting arrives with categories in M4.
 */
public enum SortRule {
    NAME(Comparator.comparing(SortRule::displayName)),
    MOD(Comparator.<ItemStack, String>comparing(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).getNamespace())
            .thenComparing(SortRule::displayName)),
    COUNT(Comparator.comparingInt(ItemStack::getCount).reversed().thenComparing(SortRule::displayName)),
    TYPE(Comparator.<ItemStack>comparingInt(s -> BuiltInRegistries.ITEM.getId(s.getItem()))
            .thenComparing(SortRule::displayName));

    private final Comparator<ItemStack> comparator;

    SortRule(Comparator<ItemStack> comparator) {
        this.comparator = comparator;
    }

    /** Compares merged stacks; COUNT relies on stacks being merged (counts may exceed max stack size). */
    public Comparator<ItemStack> comparator() {
        return comparator;
    }

    public SortRule next() {
        SortRule[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    public Component label() {
        return Component.translatable("lazystorage.sort_rule." + name().toLowerCase(Locale.ROOT));
    }

    public static SortRule byId(int id) {
        SortRule[] all = values();
        return id >= 0 && id < all.length ? all[id] : NAME;
    }

    private static String displayName(ItemStack stack) {
        return stack.getHoverName().getString().toLowerCase(Locale.ROOT);
    }
}
