package com.lazystorage.storage;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Server-side answers to "can this furnace type cook this item?" (decision 84), for Smelter connectors and the
 * recipe-based category values ({@code $smelting}, {@code $blasting}, {@code $smoking}). Answers are cached per
 * item and thrown away when the recipes reload (the server then has a new {@link RecipeManager}).
 * <p>
 * Each loader calls {@link #setServer} when a server starts. Without a server (on a client) nothing is cookable.
 */
public final class RecipeIndex {

    @Nullable
    private static MinecraftServer server;
    @Nullable
    private static RecipeManager cachedFor;
    /** What each item cooks into, per recipe type (empty: no recipe). */
    private static final Map<RecipeType<?>, Map<Item, ItemStack>> CACHE = new HashMap<>();

    private RecipeIndex() {
    }

    public static synchronized void setServer(@Nullable MinecraftServer current) {
        server = current;
        cachedFor = null;
        CACHE.clear();
    }

    /** The recipe type a furnace cooks: blasting for blast furnaces, smoking for smokers, else smelting. */
    public static RecipeType<? extends AbstractCookingRecipe> typeOf(AbstractFurnaceBlockEntity furnace) {
        if (furnace instanceof BlastFurnaceBlockEntity) {
            return RecipeType.BLASTING;
        }
        if (furnace instanceof SmokerBlockEntity) {
            return RecipeType.SMOKING;
        }
        return RecipeType.SMELTING;
    }

    /** True if some recipe of {@code type} takes {@code stack}'s item. */
    public static boolean canCook(RecipeType<? extends AbstractCookingRecipe> type, ItemStack stack) {
        return !result(type, stack).isEmpty();
    }

    /** What a recipe of {@code type} makes from {@code stack}'s item (don't modify it), or empty if none. */
    public static synchronized ItemStack result(RecipeType<? extends AbstractCookingRecipe> type, ItemStack stack) {
        MinecraftServer current = server;
        if (current == null || stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        RecipeManager recipes = current.getRecipeManager();
        if (recipes != cachedFor) {
            CACHE.clear();
            cachedFor = recipes;
        }
        return CACHE.computeIfAbsent(type, t -> new HashMap<>())
                .computeIfAbsent(stack.getItem(), item -> cook(recipes, type, new ItemStack(item), current));
    }

    /**
     * Whether cooking {@code stack} here is worth doing (decision 85): anything that isn't food may be cooked, but food
     * only when it cooks into food. Modpacks add recipes that burn food into charcoal; this keeps it out of those.
     */
    public static boolean worthCooking(RecipeType<? extends AbstractCookingRecipe> type, ItemStack stack) {
        ItemStack result = result(type, stack);
        return !result.isEmpty() && (!isFood(stack) || isFood(result));
    }

    /** Food that cooks into food in a smoker or a furnace (raw meat, fish, potatoes, kelp...). */
    public static boolean cooksIntoFood(ItemStack stack) {
        return isFood(stack) && (isFood(result(RecipeType.SMOKING, stack)) || isFood(result(RecipeType.SMELTING, stack)));
    }

    private static boolean isFood(ItemStack stack) {
        return !stack.isEmpty() && stack.has(net.minecraft.core.component.DataComponents.FOOD);
    }

    private static <T extends AbstractCookingRecipe> ItemStack cook(RecipeManager recipes, RecipeType<T> type, ItemStack stack,
                                                                  MinecraftServer current) {
        return recipes.getRecipeFor(type, new SingleRecipeInput(stack), current.overworld())
                .map(holder -> holder.value().getResultItem(current.registryAccess()).copy())
                .orElse(ItemStack.EMPTY);
    }
}
