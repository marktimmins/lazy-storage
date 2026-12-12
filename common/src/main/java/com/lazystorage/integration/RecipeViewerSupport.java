package com.lazystorage.integration;

import com.lazystorage.network.PlaceRecipePayload;
import com.lazystorage.platform.Services;
import com.lazystorage.storage.ControllerMenu;
import com.lazystorage.storage.NetworkEntry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared by the JEI and REI plugins (client only, no recipe-viewer imports). Their "+" buttons send
 * {@link PlaceRecipePayload}, which {@link ControllerMenu#handlePlacement} answers by filling the grid from the network.
 */
public final class RecipeViewerSupport {

    private RecipeViewerSupport() {
    }

    /**
     * Asks the server to lay out the crafting recipe {@code id}: one craft, or as many as possible with {@code max}.
     * The server checks the id (a viewer's made-up display recipe is ignored there).
     */
    public static void place(Identifier id, boolean max) {
        Services.PLATFORM.sendToServer(new PlaceRecipePayload(id, max));
    }

    /** What the player can craft with: the network (as the client last saw it), the inventory and the grid. */
    public static List<ItemStack> available(ControllerMenu menu, Inventory inventory) {
        List<ItemStack> pool = new ArrayList<>();
        for (NetworkEntry entry : menu.clientContents()) {
            add(pool, entry.prototype(), entry.count());
        }
        for (ItemStack stack : inventory.getNonEquipmentItems()) {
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
