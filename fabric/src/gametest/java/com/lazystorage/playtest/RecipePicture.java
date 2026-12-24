package com.lazystorage.playtest;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.recipebook.PlaceRecipeHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.item.crafting.display.SmithingRecipeDisplay;

import java.util.ArrayList;
import java.util.List;

/** Draws one recipe on a plain panel, from the game's own recipe data, so the wiki can't show an outdated recipe. */
final class RecipePicture extends Screen {

    private static final Identifier CRAFTING_TABLE = Identifier.withDefaultNamespace("textures/gui/container/crafting_table.png");
    private static final int SLOT = 18;
    private static final int BORDER = 7;
    private static final int ARROW_WIDTH = 22;
    private static final int ARROW_HEIGHT = 15;
    private static final int ARROW_GAP = 9;
    private static final int RESULT = 26;

    private final int columns;
    private final int rows;
    /** What goes in each slot, row by row. */
    private final List<ItemStack> inputs = new ArrayList<>();
    private final ItemStack result;

    RecipePicture(RecipeDisplay recipe) {
        super(Component.empty());
        ContextMap context = SlotDisplayContext.fromLevel(Minecraft.getInstance().level);
        switch (recipe) {
            case ShapedCraftingRecipeDisplay shaped -> {
                columns = 3;
                rows = 3;
                for (int i = 0; i < 9; i++) {
                    inputs.add(ItemStack.EMPTY);
                }
                PlaceRecipeHelper.placeRecipe(3, 3, shaped.width(), shaped.height(), shaped.ingredients(),
                        (ingredient, index, x, y) -> inputs.set(index, ingredient.resolveForFirstStack(context)));
            }
            case SmithingRecipeDisplay smithing -> {
                columns = 3;
                rows = 1;
                inputs.add(smithing.template().resolveForFirstStack(context));
                inputs.add(smithing.base().resolveForFirstStack(context));
                inputs.add(smithing.addition().resolveForFirstStack(context));
            }
            default -> throw new AssertionError("Can't draw a " + recipe.getClass().getSimpleName() + " yet: add it to RecipePicture");
        }
        result = recipe.result().resolveForFirstStack(context);
    }

    int panelWidth() {
        return BORDER + columns * SLOT + ARROW_GAP + ARROW_WIDTH + ARROW_GAP + RESULT + BORDER;
    }

    int panelHeight() {
        return BORDER + Math.max(rows * SLOT, RESULT) + BORDER;
    }

    int left() {
        return (width - panelWidth()) / 2;
    }

    int top() {
        return (height - panelHeight()) / 2;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int right = left() + panelWidth();
        int bottom = top() + panelHeight();
        graphics.fill(left(), top(), right, bottom, 0xFF555555);
        graphics.fill(left(), top(), right - 1, bottom - 1, 0xFFFFFFFF);
        graphics.fill(left() + 1, top() + 1, right - 1, bottom - 1, 0xFFC6C6C6);
        int middle = top() + panelHeight() / 2;
        int gridTop = middle - rows * SLOT / 2;
        for (int i = 0; i < inputs.size(); i++) {
            int x = left() + BORDER + i % columns * SLOT;
            int y = gridTop + i / columns * SLOT;
            slot(graphics, x, y, SLOT);
            graphics.item(inputs.get(i), x + 1, y + 1);
        }
        int arrow = left() + BORDER + columns * SLOT + ARROW_GAP;
        graphics.blit(GuiPipeline.TEXTURED, CRAFTING_TABLE, arrow, middle - ARROW_HEIGHT / 2, 90.0F, 35.0F, ARROW_WIDTH, ARROW_HEIGHT, 256, 256);
        int out = arrow + ARROW_WIDTH + ARROW_GAP;
        slot(graphics, out, middle - RESULT / 2, RESULT);
        graphics.item(result, out + 5, middle - RESULT / 2 + 5);
        graphics.itemDecorations(font, result, out + 5, middle - RESULT / 2 + 5);
    }

    /** A vanilla-style slot. */
    private static void slot(GuiGraphicsExtractor graphics, int x, int y, int size) {
        graphics.fill(x, y, x + size, y + size, 0xFF373737);
        graphics.fill(x + 1, y + 1, x + size, y + size, 0xFFFFFFFF);
        graphics.fill(x + 1, y + 1, x + size - 1, y + size - 1, 0xFF8B8B8B);
    }
}
