package com.lazystorage.integration.rei;

import com.lazystorage.client.ControllerScreen;
import com.lazystorage.client.LazyChestScreen;
import com.lazystorage.client.StorageRulesScreen;
import com.lazystorage.integration.RecipeViewerSupport;
import com.lazystorage.storage.ControllerMenu;
import dev.architectury.event.CompoundEventResult;
import me.shedaniel.math.Rectangle;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.screen.ExclusionZones;
import me.shedaniel.rei.api.client.registry.screen.ScreenRegistry;
import me.shedaniel.rei.api.client.registry.transfer.TransferHandler;
import me.shedaniel.rei.api.client.registry.transfer.TransferHandlerRegistry;
import me.shedaniel.rei.api.common.category.CategoryIdentifier;
import me.shedaniel.rei.api.common.display.Display;
import me.shedaniel.rei.api.common.entry.EntryIngredient;
import me.shedaniel.rei.api.common.entry.type.VanillaEntryTypes;
import me.shedaniel.rei.api.common.util.EntryStacks;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.List;

/**
 * REI support (SPEC.md 4.5): "+" on a crafting recipe fills the terminal's grid from the network, R/U work on the
 * terminal's items, and REI keeps clear of the tabs. Lives in {@code common/src/rei} and is compiled by each loader
 * against its REI build (REI's common API isn't in Mojang mappings). Fabric loads it through the
 * {@code rei_client} entrypoint, NeoForge through an annotated subclass.
 */
public class LazyReiPlugin implements REIClientPlugin {

    private static final CategoryIdentifier<?> CRAFTING = CategoryIdentifier.of("minecraft", "plugins/crafting");

    @Override
    public void registerTransferHandlers(TransferHandlerRegistry registry) {
        registry.register(context -> {
            if (!(context.getMenu() instanceof ControllerMenu menu) || context.getMinecraft().player == null) {
                return TransferHandler.Result.createNotApplicable();
            }
            Display display = context.getDisplay();
            if (!display.getCategoryIdentifier().equals(CRAFTING)) {
                return TransferHandler.Result.createNotApplicable();
            }
            RecipeHolder<CraftingRecipe> recipe = RecipeViewerSupport.craftingRecipe(display.getDisplayLocation().orElse(null));
            if (recipe == null) {
                return TransferHandler.Result.createNotApplicable();
            }
            List<List<ItemStack>> slots = display.getInputEntries().stream().map(LazyReiPlugin::items).toList();
            if (!RecipeViewerSupport.missing(menu, context.getMinecraft().player.getInventory(), slots).isEmpty()) {
                return TransferHandler.Result.createFailed(Component.translatable("lazystorage.gui.crafting.missing"));
            }
            if (!context.isActuallyCrafting()) {
                return TransferHandler.Result.createSuccessful();
            }
            context.getMinecraft().setScreen(context.getContainerScreen());
            RecipeViewerSupport.place(menu, recipe, context.isStackedCrafting());
            return TransferHandler.Result.createSuccessful().blocksFurtherHandling();
        });
    }

    private static List<ItemStack> items(EntryIngredient ingredient) {
        return ingredient.stream()
                .filter(entry -> entry.getType() == VanillaEntryTypes.ITEM)
                .map(entry -> (ItemStack) entry.castValue())
                .toList();
    }

    @Override
    public void registerScreens(ScreenRegistry registry) {
        registry.registerFocusedStack((screen, mouse) -> {
            if (screen instanceof ControllerScreen terminal) {
                ItemStack stack = terminal.networkStackAt(mouse.x, mouse.y);
                if (stack != null) {
                    return CompoundEventResult.interruptTrue(EntryStacks.of(stack));
                }
            }
            return CompoundEventResult.pass();
        });
    }

    @Override
    public void registerExclusionZones(ExclusionZones zones) {
        zones.register(ControllerScreen.class, screen -> screen.extraAreas().stream()
                .map(r -> new Rectangle(r.getX(), r.getY(), r.getWidth(), r.getHeight()))
                .toList());
        zones.register(LazyChestScreen.class, screen -> screen.extraAreas().stream()
                .map(r -> new Rectangle(r.getX(), r.getY(), r.getWidth(), r.getHeight()))
                .toList());
        zones.register(StorageRulesScreen.class, screen -> screen.extraAreas().stream()
                .map(r -> new Rectangle(r.getX(), r.getY(), r.getWidth(), r.getHeight()))
                .toList());
    }
}
