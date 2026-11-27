package com.lazystorage.integration;

import com.lazystorage.storage.ControllerMenu;
import com.lazystorage.storage.NetworkEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared by the JEI, EMI and REI plugins (client only, no recipe-viewer imports). Their "+" buttons send vanilla's
 * place-recipe packet, which {@link ControllerMenu#handlePlacement} answers by filling the grid from the network.
 */
public final class RecipeViewerSupport {

    private RecipeViewerSupport() {
    }

    /** A real crafting recipe the server knows, or null (e.g. a viewer's made-up display recipe). */
    @Nullable
    @SuppressWarnings("unchecked")
    public static RecipeHolder<CraftingRecipe> craftingRecipe(@Nullable ResourceLocation id) {
        Minecraft minecraft = Minecraft.getInstance();
        if (id == null || minecraft.level == null) {
            return null;
        }
        RecipeHolder<?> holder = minecraft.level.getRecipeManager().byKey(id).orElse(null);
        return holder != null && holder.value() instanceof CraftingRecipe ? (RecipeHolder<CraftingRecipe>) holder : null;
    }

    /** Asks the server to lay out {@code recipe}: one craft, or as many as possible with {@code max}. */
    public static void place(ControllerMenu menu, RecipeHolder<CraftingRecipe> recipe, boolean max) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gameMode != null) {
            minecraft.gameMode.handlePlaceRecipe(menu.containerId, recipe, max);
        }
    }

    /** What the player can craft with: the network (as the client last saw it), the inventory and the grid. */
    public static List<ItemStack> available(ControllerMenu menu, Inventory inventory) {
        List<ItemStack> pool = new ArrayList<>();
        for (NetworkEntry entry : menu.clientContents()) {
            add(pool, entry.prototype(), entry.count());
        }
        for (ItemStack stack : inventory.items) {
            add(pool, stack, stack.getCount());
        }
        for (int i = 0; i < menu.craftSlots().getContainerSize(); i++) {
            ItemStack stack = menu.craftSlots().getItem(i);
            add(pool, stack, stack.getCount());
        }
        return pool;
    }

    private static void add(List<ItemStack> pool, ItemStack stack, long count) {
        if (stack.isEmpty() || count <= 0) {
            return;
        }
        long cap = Integer.MAX_VALUE / 2;
        for (ItemStack existing : pool) {
            if (ItemStack.isSameItemSameComponents(existing, stack)) {
                existing.setCount((int) Math.min(existing.getCount() + count, cap));
                return;
            }
        }
        pool.add(stack.copyWithCount((int) Math.min(count, cap)));
    }

    /**
     * Indices of the recipe slots (each a list of accepted items; an empty list is an empty slot) that nothing the
     * player has can fill, counting one item per slot.
     */
    public static List<Integer> missing(ControllerMenu menu, Inventory inventory, List<List<ItemStack>> slots) {
        List<ItemStack> pool = available(menu, inventory);
        List<Integer> missing = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            List<ItemStack> accepted = slots.get(i);
            if (accepted.isEmpty()) {
                continue;
            }
            ItemStack match = null;
            for (ItemStack option : accepted) {
                for (ItemStack stack : pool) {
                    if (stack.getCount() > 0 && ItemStack.isSameItemSameComponents(stack, option)) {
                        match = stack;
                        break;
                    }
                }
                if (match != null) {
                    break;
                }
            }
            if (match == null) {
                missing.add(i);
            } else {
                match.shrink(1);
            }
        }
        return missing;
    }
}
