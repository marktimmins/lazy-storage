package com.lazystorage.storage;

import com.lazystorage.routing.StorageRole;
import com.lazystorage.routing.StorageRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

import java.util.List;

/**
 * Smelter connectors (decision 84): a Storage Connector facing a furnace, blast furnace or smoker (anything built on
 * vanilla's {@link AbstractFurnaceBlockEntity}) isn't a storage; the controller runs it instead, once a second:
 * <ol>
 *     <li><b>Collect</b> ("collect output", on by default): the finished items go into the network by the usual
 *     routing; what doesn't fit stays in the furnace. An empty bucket left in the fuel slot goes too.</li>
 *     <li><b>Feed</b> (role Filtered): items its filters ask for, that this furnace can cook (and, for food, cooks
 *     into food: never food into charcoal, decision 85), are taken from the
 *     network {@link #BATCH} at a time, so several furnaces with the same filters share a big stack.</li>
 *     <li><b>Fuel</b> ("keep fuel", on by default, only while there's something to cook): tops up whatever fuel is
 *     in the slot; when empty, the first of {@link #FUELS} the network has. It never picks wood by itself.</li>
 * </ol>
 * Role General: collect and fuel only (fill it by hand). Manual: nothing. Items are only taken from storages Sort
 * All may touch (not Manual or locked ones), and every move checks what really moved: a remainder goes back where it
 * came from, then anywhere in the network, and only as a last resort is dropped at the controller.
 */
public final class Smelters {

    /** Ticks between services. */
    public static final int INTERVAL = 20;
    /** Items fed per furnace at a time (one piece of coal's worth). */
    public static final int BATCH = 8;
    /** Fuels picked for an empty fuel slot, best first, with how many to keep. */
    static final List<Fuel> FUELS = List.of(new Fuel(Items.COAL, 8), new Fuel(Items.CHARCOAL, 8),
            new Fuel(Items.COAL_BLOCK, 1), new Fuel(Items.BLAZE_ROD, 6), new Fuel(Items.DRIED_KELP_BLOCK, 4));
    /** How many of a fuel the player chose (one not in {@link #FUELS}) to keep. */
    private static final int OTHER_FUEL_KEEP = 8;

    private static final int INPUT = 0;
    private static final int FUEL = 1;
    private static final int RESULT = 2;

    record Fuel(Item item, int keep) {
    }

    private Smelters() {
    }

    /** Called every tick by the controller; works every {@link #INTERVAL} ticks. */
    public static void tick(StorageControllerBlockEntity controller) {
        Level level = controller.getLevel();
        if (level == null || level.isClientSide || Math.floorMod(level.getGameTime() + controller.getBlockPos().hashCode(), INTERVAL) != 0) {
            return;
        }
        serviceAll(controller);
    }

    /** Services every loaded smelter linked to {@code controller} once. Returns how many there were. */
    public static int serviceAll(StorageControllerBlockEntity controller) {
        Level level = controller.getLevel();
        if (level == null) {
            return 0;
        }
        int count = 0;
        StorageNetwork network = null;
        for (BlockPos pos : controller.linkedPositions()) {
            if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof StorageConnectorBlockEntity connector)
                    || !controller.getBlockPos().equals(connector.controllerPos())) {
                continue;
            }
            AbstractFurnaceBlockEntity furnace = connector.furnace();
            if (furnace == null || connector.rules().role() == StorageRole.MANUAL) {
                continue;
            }
            if (network == null) {
                network = controller.network(); // the furnaces aren't in it: smelters aren't storages
            }
            service(controller, network, connector.rules(), furnace);
            count++;
        }
        return count;
    }

    static void service(StorageControllerBlockEntity controller, StorageNetwork network, StorageRules rules,
                        AbstractFurnaceBlockEntity furnace) {
        boolean changed = false;
        if (rules.collectOutput()) {
            changed |= collect(controller, network, furnace, RESULT);
            ItemStack fuel = furnace.getItem(FUEL);
            if (!fuel.isEmpty() && !AbstractFurnaceBlockEntity.isFuel(fuel)) {
                changed |= collect(controller, network, furnace, FUEL); // e.g. the bucket a lava bucket leaves
            }
        }
        StorageNetwork sources = SortAllJob.sortable(network);
        if (rules.role() == StorageRole.FILTERED && !rules.filters().isEmpty()) {
            changed |= feed(controller, network, sources, rules, furnace);
        }
        ItemStack input = furnace.getItem(INPUT);
        if (rules.keepFuel() && !input.isEmpty() && RecipeIndex.canCook(RecipeIndex.typeOf(furnace), input)) {
            changed |= refuel(controller, network, sources, furnace);
        }
        if (changed) {
            furnace.setChanged();
        }
    }

    /** Moves the slot's contents into the network; what doesn't fit stays. */
    private static boolean collect(StorageControllerBlockEntity controller, StorageNetwork network,
                                   AbstractFurnaceBlockEntity furnace, int slot) {
        ItemStack stack = furnace.getItem(slot);
        if (stack.isEmpty()) {
            return false;
        }
        int before = stack.getCount();
        ItemStack rest = network.insert(stack.copy());
        if (rest.getCount() == before) {
            return false;
        }
        furnace.setItem(slot, rest.isEmpty() ? ItemStack.EMPTY : rest);
        return true;
    }

    /** Tops the input up to {@link #BATCH} with something the filters want and this furnace can cook. */
    private static boolean feed(StorageControllerBlockEntity controller, StorageNetwork network, StorageNetwork sources,
                                StorageRules rules, AbstractFurnaceBlockEntity furnace) {
        ItemStack input = furnace.getItem(INPUT);
        if (input.getCount() >= BATCH / 2) {
            return false;
        }
        RecipeType<? extends AbstractCookingRecipe> type = RecipeIndex.typeOf(furnace);
        if (!input.isEmpty()) {
            // Keep cooking what's in there (if it's still wanted), never mix.
            return wants(rules, type, input) && stored(controller, input.getItem())
                    && take(controller, network, sources, furnace, input.copyWithCount(1), input.getCount());
        }
        // The first stored item type it should cook (from the controller's shared contents) that can really be taken.
        for (NetworkEntry entry : controller.cachedContents()) {
            if (wants(rules, type, entry.prototype()) && take(controller, network, sources, furnace, entry.prototype(), 0)) {
                return true;
            }
        }
        return false;
    }

    private static boolean take(StorageControllerBlockEntity controller, StorageNetwork network, StorageNetwork sources,
                                AbstractFurnaceBlockEntity furnace, ItemStack prototype, int have) {
        int room = Math.min(BATCH, prototype.getMaxStackSize()) - have;
        if (room <= 0) {
            return false;
        }
        ItemStack taken = sources.extract(prototype, room);
        if (taken.isEmpty()) {
            return false;
        }
        put(controller, network, furnace, INPUT, taken);
        return true;
    }

    private static boolean wants(StorageRules rules, RecipeType<? extends AbstractCookingRecipe> type, ItemStack stack) {
        return rules.specificity(stack) >= 0 && RecipeIndex.worthCooking(type, stack);
    }

    /** Keeps the fuel slot stocked. */
    private static boolean refuel(StorageControllerBlockEntity controller, StorageNetwork network, StorageNetwork sources,
                                  AbstractFurnaceBlockEntity furnace) {
        ItemStack fuel = furnace.getItem(FUEL);
        ItemStack prototype;
        int keep;
        if (!fuel.isEmpty()) {
            if (!AbstractFurnaceBlockEntity.isFuel(fuel)) {
                return false; // something that doesn't burn: leave it (collected above when allowed)
            }
            if (!stored(controller, fuel.getItem())) {
                return false; // none left in the network: don't search every storage for it each second
            }
            prototype = fuel.copyWithCount(1);
            keep = keepOf(fuel.getItem());
        } else {
            // The first fuel the network has, from the controller's shared contents (no scan of every storage).
            for (Fuel candidate : FUELS) {
                if (!stored(controller, candidate.item())) {
                    continue;
                }
                ItemStack taken = sources.extract(new ItemStack(candidate.item()), candidate.keep());
                if (!taken.isEmpty()) {
                    put(controller, network, furnace, FUEL, taken);
                    return true;
                }
            }
            return false;
        }
        keep = Math.min(keep, prototype.getMaxStackSize());
        if (fuel.getCount() * 2 > keep) {
            return false; // still more than half full
        }
        ItemStack taken = sources.extract(prototype, keep - fuel.getCount());
        if (taken.isEmpty()) {
            return false;
        }
        put(controller, network, furnace, FUEL, taken);
        return true;
    }

    /** Whether the network holds {@code item}, from the controller's shared contents (at most 10 ticks old). */
    private static boolean stored(StorageControllerBlockEntity controller, Item item) {
        for (NetworkEntry entry : controller.cachedContents()) {
            if (entry.prototype().is(item)) {
                return true;
            }
        }
        return false;
    }

    private static int keepOf(Item item) {
        for (Fuel fuel : FUELS) {
            if (fuel.item() == item) {
                return fuel.keep();
            }
        }
        return OTHER_FUEL_KEEP;
    }

    /** Adds {@code stack} to the furnace slot; anything that doesn't fit goes back into the network (or is dropped). */
    private static void put(StorageControllerBlockEntity controller, StorageNetwork network, AbstractFurnaceBlockEntity furnace,
                            int slot, ItemStack stack) {
        ItemStack current = furnace.getItem(slot);
        if (current.isEmpty()) {
            int fits = Math.min(stack.getCount(), Math.min(stack.getMaxStackSize(), furnace.getMaxStackSize()));
            furnace.setItem(slot, stack.split(fits));
        } else if (ItemStack.isSameItemSameComponents(current, stack)) {
            int fits = Math.max(0, Math.min(stack.getCount(), current.getMaxStackSize() - current.getCount()));
            current.grow(fits);
            stack.shrink(fits);
        }
        if (!stack.isEmpty()) {
            ItemStack rest = network.insert(stack);
            Level level = controller.getLevel();
            if (!rest.isEmpty() && level != null) {
                BlockPos pos = controller.getBlockPos();
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, rest);
            }
        }
    }
}
