package com.lazystorage.client;

import com.lazystorage.storage.ControllerMenu;
import java.util.List;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.screens.recipebook.GhostSlots;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.client.gui.screens.recipebook.SearchRecipeBookCategory;
import net.minecraft.network.chat.Component;
import net.minecraft.recipebook.PlaceRecipeHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;

/**
 * The terminal's crafting recipe book: vanilla's crafting book (same tabs and filter), for the terminal's 3x3 grid
 * (menu slot 0 the result, 1-9 the grid). Vanilla's own only takes crafting-table menus.
 */
final class TerminalRecipeBook extends RecipeBookComponent<ControllerMenu> {
    private static final int GRID = 3;
    private static final WidgetSprites FILTER_SPRITES = new WidgetSprites(
            Identifier.withDefaultNamespace("recipe_book/filter_enabled"),
            Identifier.withDefaultNamespace("recipe_book/filter_disabled"),
            Identifier.withDefaultNamespace("recipe_book/filter_enabled_highlighted"),
            Identifier.withDefaultNamespace("recipe_book/filter_disabled_highlighted"));
    private static final List<TabInfo> TABS = List.of(
            new TabInfo(SearchRecipeBookCategory.CRAFTING),
            new TabInfo(Items.IRON_AXE, Items.GOLDEN_SWORD, RecipeBookCategories.CRAFTING_EQUIPMENT),
            new TabInfo(Items.BRICKS, RecipeBookCategories.CRAFTING_BUILDING_BLOCKS),
            new TabInfo(Items.LAVA_BUCKET, Items.APPLE, RecipeBookCategories.CRAFTING_MISC),
            new TabInfo(Items.REDSTONE, RecipeBookCategories.CRAFTING_REDSTONE));

    private int placedX;
    private int placedY;

    TerminalRecipeBook(ControllerMenu menu) {
        super(menu, TABS);
    }

    /**
     * Where the book goes (call before init). Vanilla works the position out from the screen size, centred beside a
     * 176-wide container; the terminal is wider, so it says where instead.
     */
    void placeAt(int x, int y) {
        placedX = x;
        placedY = y;
    }

    @Override
    public void setPosition(int x, int y) {
        super.setPosition(placedX, placedY);
    }

    private List<Slot> grid() {
        return menu.slots.subList(1, 1 + GRID * GRID);
    }

    @Override
    protected boolean isCraftingSlot(Slot slot) {
        int index = menu.slots.indexOf(slot);
        return index >= 0 && index <= GRID * GRID;
    }

    private static boolean fits(RecipeDisplay display) {
        return switch (display) {
            case ShapedCraftingRecipeDisplay shaped -> shaped.width() <= GRID && shaped.height() <= GRID;
            case ShapelessCraftingRecipeDisplay shapeless -> shapeless.ingredients().size() <= GRID * GRID;
            default -> false;
        };
    }

    @Override
    protected void selectMatchingRecipes(RecipeCollection collection, StackedItemContents stackedContents) {
        collection.selectRecipes(stackedContents, TerminalRecipeBook::fits);
    }

    @Override
    protected void fillGhostRecipe(GhostSlots ghostSlots, RecipeDisplay recipe, ContextMap context) {
        ghostSlots.setResult(menu.slots.get(0), context, recipe.result());
        List<Slot> grid = grid();
        if (recipe instanceof ShapedCraftingRecipeDisplay shaped) {
            PlaceRecipeHelper.placeRecipe(GRID, GRID, shaped.width(), shaped.height(), shaped.ingredients(),
                    (ingredient, gridIndex, x, y) -> ghostSlots.setInput(grid.get(gridIndex), context, ingredient));
        } else if (recipe instanceof ShapelessCraftingRecipeDisplay shapeless) {
            for (int i = 0; i < Math.min(shapeless.ingredients().size(), grid.size()); i++) {
                ghostSlots.setInput(grid.get(i), context, shapeless.ingredients().get(i));
            }
        }
    }

    @Override
    protected WidgetSprites getFilterButtonTextures() {
        return FILTER_SPRITES;
    }

    @Override
    protected Component getRecipeFilterName() {
        return Component.translatable("gui.recipebook.toggleRecipes.craftable");
    }
}
