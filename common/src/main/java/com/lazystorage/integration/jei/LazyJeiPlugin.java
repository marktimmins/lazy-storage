package com.lazystorage.integration.jei;

import com.lazystorage.LazyStorage;
import com.lazystorage.client.ControllerScreen;
import com.lazystorage.client.LazyChestScreen;
import com.lazystorage.client.StorageRulesScreen;
import com.lazystorage.integration.RecipeViewerSupport;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.storage.ControllerMenu;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.runtime.IClickableIngredient;
import mezz.jei.api.runtime.IIngredientManager;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * JEI support (SPEC.md 4.5): "+" on a crafting recipe fills the terminal's grid from the network, R/U work on the
 * terminal's items, and JEI keeps clear of the tabs. NeoForge finds it by its annotation, Fabric through the
 * {@code jei_mod_plugin} entrypoint.
 */
@JeiPlugin
public class LazyJeiPlugin implements IModPlugin {

    @Override
    public ResourceLocation getPluginUid() {
        return LazyStorage.id("jei");
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        registration.addRecipeTransferHandler(new CraftingTransfer(registration.getTransferHelper()), RecipeTypes.CRAFTING);
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        IIngredientManager ingredients = registration.getJeiHelpers().getIngredientManager();
        registration.addGuiContainerHandler(LazyChestScreen.class, new IGuiContainerHandler<LazyChestScreen>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(LazyChestScreen screen) {
                return screen.extraAreas();
            }
        });
        registration.addGuiContainerHandler(StorageRulesScreen.class, new IGuiContainerHandler<StorageRulesScreen>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(StorageRulesScreen screen) {
                return screen.extraAreas();
            }
        });
        registration.addGuiContainerHandler(ControllerScreen.class, new IGuiContainerHandler<ControllerScreen>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(ControllerScreen screen) {
                return screen.extraAreas();
            }

            @Override
            public Optional<IClickableIngredient<?>> getClickableIngredientUnderMouse(ControllerScreen screen, double mouseX, double mouseY) {
                ItemStack stack = screen.networkStackAt(mouseX, mouseY);
                Rect2i area = screen.networkCellAt(mouseX, mouseY);
                if (stack == null || area == null) {
                    return Optional.empty();
                }
                return ingredients.createClickableIngredient(VanillaTypes.ITEM_STACK, stack, area, false).map(i -> i);
            }
        });
    }

    private record CraftingTransfer(IRecipeTransferHandlerHelper helper)
            implements IRecipeTransferHandler<ControllerMenu, RecipeHolder<CraftingRecipe>> {

        @Override
        public Class<? extends ControllerMenu> getContainerClass() {
            return ControllerMenu.class;
        }

        @Override
        public Optional<MenuType<ControllerMenu>> getMenuType() {
            return Optional.of(ModRegistry.CONTROLLER_MENU);
        }

        @Override
        public RecipeType<RecipeHolder<CraftingRecipe>> getRecipeType() {
            return RecipeTypes.CRAFTING;
        }

        @Override
        public @Nullable IRecipeTransferError transferRecipe(ControllerMenu menu, RecipeHolder<CraftingRecipe> recipe,
                                                             IRecipeSlotsView slots, Player player, boolean maxTransfer, boolean doTransfer) {
            RecipeHolder<CraftingRecipe> known = RecipeViewerSupport.craftingRecipe(recipe.id());
            if (known == null) {
                return helper.createUserErrorWithTooltip(Component.translatable("lazystorage.gui.crafting.unknown_recipe"));
            }
            List<IRecipeSlotView> inputs = slots.getSlotViews(RecipeIngredientRole.INPUT);
            List<Integer> missing = RecipeViewerSupport.missing(menu, player.getInventory(),
                    inputs.stream().map(view -> view.getItemStacks().toList()).toList());
            if (!missing.isEmpty()) {
                return helper.createUserErrorForMissingSlots(Component.translatable("lazystorage.gui.crafting.missing"),
                        missing.stream().map(inputs::get).toList());
            }
            if (doTransfer) {
                RecipeViewerSupport.place(menu, known, maxTransfer);
            }
            return null;
        }
    }
}
