package com.lazystorage.storage;

import net.minecraft.recipebook.PlaceRecipeHelper;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fills and empties the terminal's crafting grid (SPEC.md 4.5). Used by the vanilla recipe book and by the JEI
 * and REI "+" buttons, which all send vanilla's place-recipe packet.
 */
public final class TerminalCrafting {

    private TerminalCrafting() {
    }

    /**
     * Moves everything in the grid into the network, or into the player's inventory if the network is full.
     * Returns false if something fits in neither (it stays in the grid).
     */
    public static boolean returnGrid(CraftingContainer grid, StorageNetwork network, Inventory inventory) {
        boolean emptied = true;
        for (int i = 0; i < grid.getContainerSize(); i++) {
            ItemStack stack = grid.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack rest = network.insert(stack.copy());
            if (!rest.isEmpty()) {
                inventory.add(rest);
            }
            grid.setItem(i, rest);
            emptied &= rest.isEmpty();
        }
        return emptied;
    }

    /**
     * Clears the grid, then lays out {@code recipe} with ingredients from the network first, then the player's
     * inventory. Where an ingredient accepts several items (a tag such as planks), it uses whichever one the
     * network and inventory hold most of. {@code max}: as many crafts as possible, up to a full stack of each
     * ingredient; otherwise one craft. Returns false if it couldn't place a single craft.
     */
    public static boolean fill(CraftingContainer grid, StorageNetwork network, Inventory inventory,
                               RecipeHolder<CraftingRecipe> recipe, boolean max) {
        if (!returnGrid(grid, network, inventory)) {
            return false;
        }

        // Which grid slot gets which ingredient (vanilla's layout code: shaped recipes keep their shape).
        Ingredient[] layout = new Ingredient[grid.getContainerSize()];
        PlacementInfo placement = recipe.value().placementInfo();
        if (placement.isImpossibleToPlace()) {
            return false;
        }
        PlaceRecipeHelper.placeRecipe(grid.getWidth(), grid.getHeight(), recipe.value(), placement.slotsToIngredientIndex(),
                (ingredientIndex, gridIndex, x, y) -> {
                    if (ingredientIndex != PlacementInfo.EMPTY_SLOT && gridIndex >= 0 && gridIndex < layout.length) {
                        layout[gridIndex] = placement.ingredients().get(ingredientIndex);
                    }
                });

        List<Candidate> pool = pool(network, inventory);
        Candidate[] chosen = new Candidate[layout.length];
        Map<Candidate, Integer> perCraft = new IdentityHashMap<>();
        for (int i = 0; i < layout.length; i++) {
            if (layout[i] == null) {
                continue;
            }
            Candidate best = null;
            for (Candidate candidate : pool) {
                if (layout[i].test(candidate.prototype) && (best == null || candidate.total() > best.total())) {
                    best = candidate;
                }
            }
            if (best == null) {
                return false;
            }
            chosen[i] = best;
            perCraft.merge(best, 1, Integer::sum);
        }
        if (perCraft.isEmpty()) {
            return false;
        }

        long crafts = max ? Long.MAX_VALUE : 1;
        for (Map.Entry<Candidate, Integer> entry : perCraft.entrySet()) {
            crafts = Math.min(crafts, entry.getKey().total() / entry.getValue());
            if (max) {
                crafts = Math.min(crafts, entry.getKey().prototype.getMaxStackSize());
            }
        }
        if (crafts <= 0) {
            return false;
        }

        for (int i = 0; i < layout.length; i++) {
            if (chosen[i] == null) {
                continue;
            }
            ItemStack prototype = chosen[i].prototype;
            ItemStack taken = network.extract(prototype, (int) crafts);
            int missing = (int) crafts - taken.getCount();
            if (missing > 0) {
                int fromInventory = takeFromInventory(inventory, prototype, missing);
                taken = prototype.copyWithCount(taken.getCount() + fromInventory);
            }
            grid.setItem(i, taken);
        }
        return true;
    }

    /** Every item type in the network and the player's inventory, with how many of each there are. */
    private static List<Candidate> pool(StorageNetwork network, Inventory inventory) {
        List<Candidate> pool = new ArrayList<>();
        for (NetworkEntry entry : network.contents()) {
            pool.add(new Candidate(entry.prototype().copyWithCount(1), entry.count()));
        }
        for (int i = 0; i < inventory.getNonEquipmentItems().size(); i++) {
            ItemStack stack = inventory.getNonEquipmentItems().get(i);
            if (stack.isEmpty()) {
                continue;
            }
            Candidate match = null;
            for (Candidate candidate : pool) {
                if (ItemStack.isSameItemSameComponents(candidate.prototype, stack)) {
                    match = candidate;
                    break;
                }
            }
            if (match == null) {
                match = new Candidate(stack.copyWithCount(1), 0);
                pool.add(match);
            }
            match.inventory += stack.getCount();
        }
        return pool;
    }

    private static int takeFromInventory(Inventory inventory, ItemStack prototype, int amount) {
        int taken = 0;
        for (int i = 0; i < inventory.getNonEquipmentItems().size() && taken < amount; i++) {
            ItemStack stack = inventory.getNonEquipmentItems().get(i);
            if (ItemStack.isSameItemSameComponents(stack, prototype)) {
                int n = Math.min(amount - taken, stack.getCount());
                stack.shrink(n);
                taken += n;
            }
        }
        if (taken > 0) {
            inventory.setChanged();
        }
        return taken;
    }

    private static final class Candidate {
        final ItemStack prototype;
        final long network;
        long inventory;

        Candidate(ItemStack prototype, long network) {
            this.prototype = prototype;
            this.network = network;
        }

        long total() {
            return network + inventory;
        }
    }
}
