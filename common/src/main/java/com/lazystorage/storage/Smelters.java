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

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Smelter connectors (decision 84): a Storage Connector facing a furnace, blast furnace or smoker (anything built on
 * vanilla's {@link AbstractFurnaceBlockEntity}) isn't a storage; the controller runs it instead, once a second:
 * <ol>
 *     <li><b>Collect</b> ("collect output", on by default): the finished items go into the network by the usual
 *     routing; what doesn't fit stays in the furnace. An empty bucket left in the fuel slot goes too.</li>
 *     <li><b>Feed</b> (role Filtered): items its filters ask for, that this furnace can cook (and, for food, cooks
 *     into food: never food into charcoal, decision 85), in full batches by default (see {@link #feed}), and only
 *     while the network is below the smelter's stock limit, so several furnaces share the work without
 *     overshooting.</li>
 *     <li><b>Fuel</b> ("keep fuel", on by default): one piece, only when the furnace is about to need it (see
 *     {@link #needsFuel}), the first of {@link #FUELS} the network has. No spare sits in the slot, and it never picks
 *     wood by itself.</li>
 * </ol>
 * Role General: collect and fuel only (fill it by hand). Manual: nothing. Items are only taken from storages Sort
 * All may touch (not Manual or locked ones), and every move checks what really moved: a remainder goes back where it
 * came from, then anywhere in the network, and only as a last resort is dropped at the controller.
 */
public final class Smelters {

    /** Ticks between services. */
    public static final int INTERVAL = 20;
    /** Items fed at a time when full batches are off, and the batch when the fuel is unknown (one coal's worth). */
    public static final int BATCH = 8;
    /** Fuels picked for an empty fuel slot, best first, with how many items one piece cooks. */
    static final List<Fuel> FUELS = List.of(new Fuel(Items.COAL, 8), new Fuel(Items.CHARCOAL, 8),
            new Fuel(Items.COAL_BLOCK, 80), new Fuel(Items.BLAZE_ROD, 12), new Fuel(Items.DRIED_KELP_BLOCK, 20));

    private static final int INPUT = 0;
    private static final int FUEL = 1;
    private static final int RESULT = 2;

    /** A fuel and how many items one piece of it cooks (the same in every furnace type). */
    record Fuel(Item item, int cooks) {
    }

    private Smelters() {
    }

    /** Called every tick by the controller; works every {@link #INTERVAL} ticks. */
    public static void tick(StorageControllerBlockEntity controller) {
        Level level = controller.getLevel();
        if (level == null || level.isClientSide() || Math.floorMod(level.getGameTime() + controller.getBlockPos().hashCode(), INTERVAL) != 0) {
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
        List<StorageConnectorBlockEntity> smelters = new java.util.ArrayList<>();
        for (BlockPos pos : controller.linkedPositions()) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof StorageConnectorBlockEntity connector
                    && controller.getBlockPos().equals(connector.controllerPos()) && connector.furnace() != null) {
                smelters.add(connector);
            }
        }
        if (smelters.isEmpty()) {
            return 0;
        }
        // What every smelter of this network will still add to the network (cooking, or done but not collected),
        // so a bank of furnaces with a stock limit doesn't all start on the same shortfall (decision 88).
        // What the network holds, counted once per round before anything is collected (so collected output isn't
        // counted twice with `coming`), and kept up to date as smelters take from it (review fix).
        Map<Item, Long> stock = new HashMap<>();
        for (NetworkEntry entry : controller.cachedContents()) {
            stock.merge(entry.prototype().getItem(), entry.count(), Long::sum);
        }
        Map<Item, Long> coming = new HashMap<>();
        for (StorageConnectorBlockEntity connector : smelters) {
            addComing(coming, connector.furnace());
        }
        StorageNetwork network = controller.network(); // the furnaces aren't in it: smelters aren't storages
        int count = 0;
        for (StorageConnectorBlockEntity connector : smelters) {
            if (connector.rules().role() != StorageRole.MANUAL) {
                service(controller, network, connector.rules(), connector.furnace(), stock, coming);
                count++;
            }
        }
        return count;
    }

    private static void addComing(Map<Item, Long> coming, AbstractFurnaceBlockEntity furnace) {
        ItemStack input = furnace.getItem(INPUT);
        ItemStack result = RecipeIndex.result(RecipeIndex.typeOf(furnace), input);
        if (!result.isEmpty()) {
            coming.merge(result.getItem(), (long) input.getCount() * result.getCount(), Long::sum);
        }
        ItemStack done = furnace.getItem(RESULT);
        if (!done.isEmpty()) {
            coming.merge(done.getItem(), (long) done.getCount(), Long::sum);
        }
    }

    static void service(StorageControllerBlockEntity controller, StorageNetwork network, StorageRules rules,
                        AbstractFurnaceBlockEntity furnace, Map<Item, Long> stock, Map<Item, Long> coming) {
        boolean changed = false;
        if (rules.collectOutput()) {
            changed |= collect(controller, network, furnace, RESULT);
            ItemStack fuel = furnace.getItem(FUEL);
            if (!fuel.isEmpty() && !fuel.has(net.minecraft.core.component.DataComponents.COOKING_FUEL)) {
                changed |= collect(controller, network, furnace, FUEL); // e.g. the bucket a lava bucket leaves
            }
        }
        StorageNetwork sources = SortAllJob.sortable(network);
        if (rules.role() == StorageRole.FILTERED && !rules.filters().isEmpty()) {
            changed |= feed(controller, network, sources, rules, furnace, stock, coming);
        }
        if (rules.keepFuel() && needsFuel(furnace)) {
            changed |= refuel(controller, network, sources, furnace, stock);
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

    /**
     * Gives the furnace something its filters want and it can cook:
     * <ul>
     *     <li><b>Full batches</b> (on by default): only into an empty input, and only exactly as many as whole pieces
     *     of its fuel cook ({@link #batchSize}), once the network holds that many.</li>
     *     <li>Otherwise up to {@link #BATCH} at a time, topped up when it runs low.</li>
     *     <li><b>Stock limit</b>: never while the network, plus what every smelter has coming, already holds the
     *     limit of that item's result.</li>
     * </ul>
     */
    private static boolean feed(StorageControllerBlockEntity controller, StorageNetwork network, StorageNetwork sources,
                                StorageRules rules, AbstractFurnaceBlockEntity furnace, Map<Item, Long> stock,
                                Map<Item, Long> coming) {
        ItemStack input = furnace.getItem(INPUT);
        RecipeType<? extends AbstractCookingRecipe> type = RecipeIndex.typeOf(furnace);
        if (!input.isEmpty()) {
            if (rules.fullBatches() || input.getCount() >= BATCH / 2 || !wants(rules, type, input)) {
                return false; // let it finish (full batches never top up), and never mix items
            }
            return give(controller, network, sources, rules, furnace, type, input.copyWithCount(1), input.getCount(), stock, coming);
        }
        // The first stored item type it should cook (from the controller's shared contents) that can really be given.
        for (NetworkEntry entry : controller.cachedContents()) {
            if (wants(rules, type, entry.prototype())
                    && give(controller, network, sources, rules, furnace, type, entry.prototype(), 0, stock, coming)) {
                return true;
            }
        }
        return false;
    }

    /** Feeds {@code prototype} on top of {@code have} already in the input, if the rules allow. */
    private static boolean give(StorageControllerBlockEntity controller, StorageNetwork network, StorageNetwork sources,
                                StorageRules rules, AbstractFurnaceBlockEntity furnace,
                                RecipeType<? extends AbstractCookingRecipe> type, ItemStack prototype, int have,
                                Map<Item, Long> stock, Map<Item, Long> coming) {
        long stored = storedCount(stock, prototype.getItem());
        if (stored <= 0) {
            return false;
        }
        int want = rules.fullBatches() ? batchSize(stock, furnace, prototype, rules.keepFuel())
                : Math.min(BATCH, prototype.getMaxStackSize()) - have;
        ItemStack result = RecipeIndex.result(type, prototype);
        int perItem = Math.max(1, result.getCount());
        if (rules.stockLimit() > 0) {
            long already = storedCount(stock, result.getItem()) + coming.getOrDefault(result.getItem(), 0L);
            long missing = rules.stockLimit() - already;
            if (missing <= 0) {
                return false; // enough in stock (or on its way)
            }
            if (!rules.fullBatches()) {
                want = (int) Math.min(want, (missing + perItem - 1) / perItem);
            }
        }
        if (want <= 0 || rules.fullBatches() && stored < want) {
            return false; // full batches: wait until the network has a whole batch
        }
        ItemStack output = furnace.getItem(RESULT);
        if (!output.isEmpty() && (!ItemStack.isSameItemSameComponents(output, result)
                || output.getCount() + (long) want * perItem > output.getMaxStackSize())) {
            return false; // no room for what it would make (collect output is off, or the network is full)
        }
        if (rules.fullBatches() && sources.count(prototype) < want) {
            // Counted, but not all takeable (some in Manual or locked storages, or with other components): wait,
            // rather than take part and have to put it somewhere else (review fix).
            return false;
        }
        ItemStack taken = sources.extract(prototype, want);
        if (taken.isEmpty()) {
            return false;
        }
        if (rules.fullBatches() && taken.getCount() < want) {
            putAway(controller, network, taken); // fewer than counted (some sit in Manual or locked storages)
            return false;
        }
        coming.merge(result.getItem(), (long) taken.getCount() * perItem, Long::sum);
        stock.merge(prototype.getItem(), (long) -taken.getCount(), Long::sum);
        put(controller, network, furnace, INPUT, taken);
        return true;
    }

    private static boolean wants(StorageRules rules, RecipeType<? extends AbstractCookingRecipe> type, ItemStack stack) {
        return rules.specificity(stack) >= 0 && RecipeIndex.worthCooking(type, stack);
    }

    /**
     * How many items whole pieces of fuel cook (decision 88): one piece of the fuel in the slot, or of the fuel it
     * would be given next; capped at a stack. 8 for coal, so a single ore never burns a whole piece.
     */
    static int batchSize(Map<Item, Long> stock, AbstractFurnaceBlockEntity furnace, ItemStack prototype, boolean keepFuel) {
        ItemStack fuel = furnace.getItem(FUEL);
        int cooks = BATCH;
        if (!fuel.isEmpty() && fuel.has(net.minecraft.core.component.DataComponents.COOKING_FUEL)) {
            cooks = cooksPerPiece(fuel.getItem());
        } else if (keepFuel) { // otherwise it won't be given any: assume coal
            for (Fuel candidate : FUELS) {
                if (storedCount(stock, candidate.item()) > 0) {
                    cooks = candidate.cooks();
                    break;
                }
            }
        }
        return Math.max(1, Math.min(cooks, Math.min(prototype.getMaxStackSize(), furnace.getMaxStackSize())));
    }

    private static int cooksPerPiece(Item item) {
        for (Fuel fuel : FUELS) {
            if (fuel.item() == item) {
                return fuel.cooks();
            }
        }
        return item == Items.LAVA_BUCKET ? 100 : BATCH;
    }

    /**
     * Whether the furnace needs a piece of fuel now (decision 90): its fuel slot is empty, it has something it can
     * cook with room for the result, and what's left of the current burn won't finish that input and runs out before
     * the next service. Loading just then means no spare piece is left behind when the cooking is done, and no gap
     * in the burn (the furnace lights the new piece the tick the old one ends).
     */
    static boolean needsFuel(AbstractFurnaceBlockEntity furnace) {
        ItemStack input = furnace.getItem(INPUT);
        if (!furnace.getItem(FUEL).isEmpty() || input.isEmpty()) {
            return false;
        }
        ItemStack result = RecipeIndex.result(RecipeIndex.typeOf(furnace), input);
        if (result.isEmpty() || !fits(furnace.getItem(RESULT), result)) {
            return false;
        }
        int burnLeft = furnace.litTimeRemaining;
        if (burnLeft > INTERVAL) {
            return false; // checked again next service, still in time
        }
        int perItem = furnace.cookingTotalTime > 0 ? furnace.cookingTotalTime : 200;
        long cookLeft = (long) input.getCount() * perItem - furnace.cookingTimer;
        // The furnace counts its burn down before it cooks, so a burn of N ticks only cooks N - 1 more.
        return cookLeft >= burnLeft;
    }

    /** Whether {@code result} fits in the output slot on top of what's there. */
    private static boolean fits(ItemStack output, ItemStack result) {
        return output.isEmpty() || ItemStack.isSameItemSameComponents(output, result)
                && output.getCount() + result.getCount() <= output.getMaxStackSize();
    }

    /**
     * Loads one piece of fuel into the empty slot (decisions 88, 90): the first of {@link #FUELS} the network has,
     * never wood. Only one, so scarce fuel spreads over the furnaces that need it. Fuel the player put in is left as
     * it is.
     */
    private static boolean refuel(StorageControllerBlockEntity controller, StorageNetwork network, StorageNetwork sources,
                                  AbstractFurnaceBlockEntity furnace, Map<Item, Long> stock) {
        if (!furnace.getItem(FUEL).isEmpty()) {
            return false;
        }
        for (Fuel candidate : FUELS) {
            if (storedCount(stock, candidate.item()) <= 0) {
                continue; // from the controller's shared contents: no scan of every storage
            }
            ItemStack taken = sources.extract(new ItemStack(candidate.item()), 1);
            if (!taken.isEmpty()) {
                stock.merge(candidate.item(), -1L, Long::sum);
                put(controller, network, furnace, FUEL, taken);
                return true;
            }
        }
        return false;
    }

    /** How many of {@code item} the network holds (any components), from this round's counts. */
    private static long storedCount(Map<Item, Long> stock, Item item) {
        return stock.getOrDefault(item, 0L);
    }

    /** Puts {@code stack} back into the network; what doesn't fit is dropped at the controller. Never deletes. */
    private static void putAway(StorageControllerBlockEntity controller, StorageNetwork network, ItemStack stack) {
        ItemStack rest = network.insert(stack);
        Level level = controller.getLevel();
        if (!rest.isEmpty() && level != null) {
            BlockPos pos = controller.getBlockPos();
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, rest);
        }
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
            putAway(controller, network, stack);
        }
    }
}
