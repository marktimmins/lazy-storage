package com.lazystorage.routing;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

import java.util.List;

/**
 * A named group of items and item tags (SPEC.md 5.3), loaded from datapacks (see {@link Categories}).
 *
 * @param entries  item and tag filters ({@code minecraft:bone}, {@code #c:ores})
 * @param special  computed values ({@link #SPECIAL}), e.g. {@code $blasting}: anything a blast furnace can cook
 * @param excluded items and tags that never match, even when listed or computed
 * @param excludedSpecial computed values that never match, e.g. {@code $unstackable}
 */
public record Category(Identifier id, Component name, Item iconItem, List<FilterEntry> entries, List<String> special,
                       List<FilterEntry> excluded, List<String> excludedSpecial) {

    /**
     * Computed category values (decision 84): {@code $smelting}, {@code $blasting}, {@code $smoking} (has a recipe of
     * that furnace type, worked out on the server from the loaded recipes), {@code $cooks_into_food} (food a smoker or
     * furnace turns into food), {@code $fuel} (burns in a furnace) and
     * {@code $unstackable} (max stack size 1: tools, armour, potions...).
     */
    public static final List<String> SPECIAL = List.of("$smelting", "$blasting", "$smoking", "$cooks_into_food", "$fuel", "$unstackable");

    public Category(Identifier id, Component name, Item iconItem, List<FilterEntry> entries) {
        this(id, name, iconItem, entries, List.of(), List.of(), List.of());
    }

    /**
     * The category's icon. Made on demand: item stacks can't be made while datapacks load (since 26.1 an item's
     * components are bound only after the reload).
     */
    public ItemStack icon() {
        return new ItemStack(iconItem);
    }

    /** What the client needs to show a category. The entries stay on the server. */
    public record Info(Identifier id, Component name, ItemStack icon) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Info> STREAM_CODEC = StreamCodec.composite(
                Identifier.STREAM_CODEC, Info::id,
                ComponentSerialization.STREAM_CODEC, Info::name,
                ItemStack.STREAM_CODEC, Info::icon,
                Info::new);
        public static final StreamCodec<RegistryFriendlyByteBuf, List<Info>> LIST_STREAM_CODEC =
                STREAM_CODEC.apply(ByteBufCodecs.list());
    }

    public boolean matches(ItemStack stack) {
        return listed(stack) && !isExcluded(stack);
    }

    private boolean listed(ItemStack stack) {
        for (FilterEntry entry : entries) {
            if (entry.matches(stack)) {
                return true;
            }
        }
        for (String value : special) {
            if (matchesSpecial(value, stack)) {
                return true;
            }
        }
        return false;
    }

    private boolean isExcluded(ItemStack stack) {
        for (FilterEntry entry : excluded) {
            if (entry.matches(stack)) {
                return true;
            }
        }
        for (String value : excludedSpecial) {
            if (matchesSpecial(value, stack)) {
                return true;
            }
        }
        return false;
    }

    static boolean matchesSpecial(String value, ItemStack stack) {
        return switch (value) {
            case "$smelting" -> com.lazystorage.storage.RecipeIndex.canCook(RecipeType.SMELTING, stack);
            case "$blasting" -> com.lazystorage.storage.RecipeIndex.canCook(RecipeType.BLASTING, stack);
            case "$smoking" -> com.lazystorage.storage.RecipeIndex.canCook(RecipeType.SMOKING, stack);
            case "$cooks_into_food" -> com.lazystorage.storage.RecipeIndex.cooksIntoFood(stack);
            case "$fuel" -> stack.has(net.minecraft.core.component.DataComponents.COOKING_FUEL);
            case "$unstackable" -> stack.getMaxStackSize() == 1;
            default -> false;
        };
    }

    public Info info() {
        return new Info(id, name, icon());
    }
}
