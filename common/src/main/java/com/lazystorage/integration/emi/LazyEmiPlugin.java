package com.lazystorage.integration.emi;

import com.lazystorage.client.ControllerScreen;
import com.lazystorage.client.LazyChestScreen;
import com.lazystorage.integration.RecipeViewerSupport;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.storage.ControllerMenu;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import dev.emi.emi.api.recipe.handler.EmiRecipeHandler;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.EmiStackInteraction;
import dev.emi.emi.api.widget.Bounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.ArrayList;
import java.util.List;

/**
 * EMI support (SPEC.md 4.5): filling a crafting recipe fills the terminal's grid from the network (EMI counts the
 * network as part of your inventory), R/U work on the terminal's items, and EMI keeps clear of the tabs. NeoForge
 * finds it by its annotation, Fabric through the {@code emi} entrypoint.
 */
@EmiEntrypoint
public class LazyEmiPlugin implements EmiPlugin {

    @Override
    public void register(EmiRegistry registry) {
        registry.addRecipeHandler(ModRegistry.CONTROLLER_MENU, new CraftingHandler());
        registry.addStackProvider(ControllerScreen.class, (screen, x, y) -> {
            ItemStack stack = screen.networkStackAt(x, y);
            // Not "clickable": EMI would then take mouse clicks on the item (left-click opened its recipes instead of
            // taking the item). Its keys (R/U) still work.
            return stack == null ? EmiStackInteraction.EMPTY : new EmiStackInteraction(EmiStack.of(stack), null, false);
        });
        registry.addExclusionArea(ControllerScreen.class, (screen, consumer) ->
                screen.extraAreas().forEach(r -> consumer.accept(new Bounds(r.getX(), r.getY(), r.getWidth(), r.getHeight()))));
        registry.addExclusionArea(LazyChestScreen.class, (screen, consumer) ->
                screen.extraAreas().forEach(r -> consumer.accept(new Bounds(r.getX(), r.getY(), r.getWidth(), r.getHeight()))));
    }

    private static final class CraftingHandler implements EmiRecipeHandler<ControllerMenu> {

        @Override
        public EmiPlayerInventory getInventory(AbstractContainerScreen<ControllerMenu> screen) {
            List<EmiStack> stacks = new ArrayList<>();
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null) {
                for (ItemStack stack : RecipeViewerSupport.available(screen.getMenu(), minecraft.player.getInventory())) {
                    stacks.add(EmiStack.of(stack, stack.getCount()));
                }
            }
            return new EmiPlayerInventory(stacks);
        }

        @Override
        public boolean supportsRecipe(EmiRecipe recipe) {
            return recipe.getCategory() == VanillaEmiRecipeCategories.CRAFTING && recipe.getId() != null;
        }

        @Override
        public boolean canCraft(EmiRecipe recipe, EmiCraftContext<ControllerMenu> context) {
            return RecipeViewerSupport.craftingRecipe(recipe.getId()) != null && context.getInventory().canCraft(recipe);
        }

        @Override
        public boolean craft(EmiRecipe recipe, EmiCraftContext<ControllerMenu> context) {
            RecipeHolder<CraftingRecipe> known = RecipeViewerSupport.craftingRecipe(recipe.getId());
            if (known == null) {
                return false;
            }
            Minecraft.getInstance().setScreen(context.getScreen());
            RecipeViewerSupport.place(context.getScreenHandler(), known, context.getAmount() > 1);
            return true;
        }
    }
}
