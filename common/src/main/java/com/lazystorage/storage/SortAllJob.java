package com.lazystorage.storage;

import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.routing.StorageRole;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import it.unimi.dsi.fastutil.objects.Object2LongOpenCustomHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Sort All (SPEC.md 6.3): reorganises a whole network so every item sits in the best storage the routing rules
 * (5.2) allow, then sorts each Lazy Chest locally (6.1).
 * <p>
 * How it works:
 * <ol>
 *     <li><b>Item types.</b> The job snapshots which item types are stored and handles them one at a time.</li>
 *     <li><b>Moves.</b> For the current item type it works out the insertion order, finds the storage holding it in
 *     the worst place (a storage that doesn't want it at all, then the lowest-ranked one) and moves one stack to a
 *     better-ranked storage with room. Repeats until nothing can move up. So filtered chests pull their items out of
 *     Overflow and General storages, and items a storage no longer wants find a new home.</li>
 *     <li><b>Swaps.</b> If every better storage is full, but one holds an item that would be at least as well off
 *     in the source, the two swap places (two full chests each holding the other's items).</li>
 *     <li><b>Passes.</b> Item types that couldn't move get another pass, as long as the previous pass moved
 *     something (up to {@link #MAX_PASSES}): moves later in a pass can free the room an earlier type needed.</li>
 *     <li><b>Safe moves.</b> Each move simulates the insert first and only takes out what the destination accepts.
 *     If the destination still refuses part of it, that part goes back where it came from, then anywhere in the
 *     network, and only as a last resort is dropped at the controller. Items are never deleted or duplicated.</li>
 *     <li><b>Live plan.</b> The order is recomputed from the live contents for every move, so players can keep using
 *     the network while it runs.</li>
 *     <li><b>Spread over ticks.</b> Each tick gets a time budget (server config, 3 ms by default).</li>
 *     <li><b>Counts.</b> How much of each item every storage holds is counted once and kept up to date as the job
 *     moves items: only the two storages a move touched are counted again (decision 82). Counts only guide the
 *     choices; every move still checks the real inventory, so a count that went stale (a player used a chest
 *     meanwhile) can make a move fail, never lose an item. Counts are taken afresh at the start of every pass.</li>
 * </ol>
 * Manual storages and locked storages ({@code StorageRules.locked}) are left completely alone: they are neither
 * emptied nor filled, and locked Lazy Chests aren't sorted.
 */
public final class SortAllJob {

    private enum Phase { MOVE, SORT_CHESTS, DONE }

    /** Extra passes over item types that couldn't move, while the previous pass still moved something. */
    private static final int MAX_PASSES = 8;
    /** Safety cap on moves of one item type in one pass. */
    private static final int MAX_STEPS_PER_TYPE = 4096;
    /** How many different item types a full storage is searched for one to swap out. */
    private static final int MAX_SWAP_CANDIDATES = 64;

    @Nullable
    private final UUID starter;
    private final List<ItemStack> itemTypes = new ArrayList<>();
    private final int estimatedChests;
    private final int firstPassTypes;
    private int typeIndex;
    private int typesDone;
    private int stepsThisType;
    private int pass;
    private long movedAtPassStart;
    private final List<ItemStack> stuckTypes = new ArrayList<>();
    /** Item counts per storage, by position (see the class comment). Missing entries are counted on demand. */
    private final Map<BlockPos, Object2LongOpenCustomHashMap<ItemStack>> counts = new HashMap<>();
    /**
     * Insertion orders worked out since the counts last changed. They depend on the counts (for tie-breaks) and on the
     * tick's storage objects, so they are forgotten whenever a count changes and at the start of every tick: results
     * are exactly what working them out again would give.
     */
    private final Object2ObjectOpenCustomHashMap<ItemStack, List<NetworkStorage>> orders =
            new Object2ObjectOpenCustomHashMap<>(NetworkEntry.ITEM_TYPE);
    @Nullable
    private List<BlockPos> chestsToSort;
    private int chestIndex;
    private Phase phase = Phase.MOVE;

    // Report
    private long moved;
    private long toOverflow;
    private long stuck;
    private int chestsSorted;
    private final Set<BlockPos> touched = new HashSet<>();

    public SortAllJob(StorageNetwork network, @Nullable UUID starter) {
        this.starter = starter;
        StorageNetwork sortable = sortable(network);
        for (NetworkEntry entry : sortable.contents()) {
            itemTypes.add(entry.prototype().copyWithCount(1));
        }
        this.firstPassTypes = itemTypes.size();
        this.estimatedChests = sortable.chests().size();
    }

    @Nullable
    public UUID starter() {
        return starter;
    }

    public boolean isDone() {
        return phase == Phase.DONE;
    }

    /** 0-100. */
    public int progress() {
        int total = firstPassTypes + Math.max(estimatedChests, chestsToSort == null ? 0 : chestsToSort.size());
        if (total == 0 || phase == Phase.DONE) {
            return 100;
        }
        return Math.min(99, (typesDone + chestIndex) * 100 / total);
    }

    /** The storages Sort All may touch: everything except Manual and locked storages. */
    static StorageNetwork sortable(StorageNetwork network) {
        List<NetworkStorage> storages = new ArrayList<>();
        for (NetworkStorage storage : network.storages()) {
            if (storage.rules().role() != StorageRole.MANUAL && !storage.rules().locked()) {
                storages.add(storage);
            }
        }
        return new StorageNetwork(storages);
    }

    /**
     * Works for up to {@code budgetNanos} (always at least one step). Returns true once the job is finished.
     */
    public boolean tick(StorageControllerBlockEntity controller, long budgetNanos) {
        long start = System.nanoTime();
        StorageNetwork network = sortable(controller.network());
        orders.clear(); // a new tick's network has new storage objects
        do {
            switch (phase) {
                case MOVE -> {
                    if (typeIndex >= itemTypes.size()) {
                        forgetCounts();
                        if (!stuckTypes.isEmpty() && moved > movedAtPassStart && pass < MAX_PASSES) {
                            // Moves in this pass may have freed room that an earlier, stuck type needed: try them again.
                            pass++;
                            movedAtPassStart = moved;
                            forgetCounts(); // count afresh each pass
                            itemTypes.clear();
                            itemTypes.addAll(stuckTypes);
                            stuckTypes.clear();
                            typeIndex = 0;
                        } else {
                            for (ItemStack type : stuckTypes) {
                                stuck += unwanted(network, type);
                            }
                            stuckTypes.clear();
                            phase = Phase.SORT_CHESTS;
                            chestsToSort = network.chests().stream().map(LazyChestBlockEntity::getBlockPos).toList();
                        }
                    } else if (stepsThisType++ >= MAX_STEPS_PER_TYPE
                            || !moveOne(controller, network, itemTypes.get(typeIndex))) {
                        if (unsettled(network, itemTypes.get(typeIndex))) {
                            stuckTypes.add(itemTypes.get(typeIndex));
                        }
                        typeIndex++;
                        stepsThisType = 0;
                        if (pass == 0) {
                            typesDone++;
                        }
                    }
                }
                case SORT_CHESTS -> {
                    if (chestsToSort == null || chestIndex >= chestsToSort.size()) {
                        phase = Phase.DONE;
                    } else {
                        BlockPos pos = chestsToSort.get(chestIndex++);
                        for (LazyChestBlockEntity chest : network.chests()) {
                            if (chest.getBlockPos().equals(pos) && chest.sortContents()) {
                                chestsSorted++;
                            }
                        }
                    }
                }
                case DONE -> {
                    return true;
                }
            }
        } while (System.nanoTime() - start < budgetNanos);
        return phase == Phase.DONE;
    }

    /**
     * Moves one stack of {@code type} one or more places up the insertion order. Returns false when no stack of it
     * can move any more.
     */
    private boolean moveOne(StorageControllerBlockEntity controller, StorageNetwork network, ItemStack type) {
        List<NetworkStorage> order = order(network, type);
        List<Source> sources = new ArrayList<>();
        for (NetworkStorage storage : network.storages()) {
            int amount = amountOf(storage, type);
            if (amount > 0) {
                int rank = order.indexOf(storage);
                sources.add(new Source(storage, rank < 0 ? Integer.MAX_VALUE : rank, amount));
            }
        }
        sources.sort(Comparator.comparingInt(Source::rank).reversed()); // worst place first
        for (Source source : sources) {
            int end = Math.min(source.rank(), order.size());
            for (int i = 0; i < end; i++) {
                NetworkStorage destination = order.get(i);
                if (move(controller, network, source, destination, type)) {
                    return true;
                }
            }
        }
        // Every better storage is full. If one of them holds something that would be at least as well off in the
        // source, swap the two: this breaks the deadlock of two full chests each holding the other's items.
        for (Source source : sources) {
            int end = Math.min(source.rank(), order.size());
            for (int i = 0; i < end; i++) {
                if (swap(controller, network, source, order.get(i), type)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Takes one stack of some other item out of {@code destination} to make room, moves {@code type} in, then puts the
     * other item in the source. Only swaps out an item the source ranks at least as well as the destination, so no
     * item ends up worse off. Anything that doesn't fit goes back, then anywhere in the network, then is dropped.
     */
    private boolean swap(StorageControllerBlockEntity controller, StorageNetwork network, Source source,
                         NetworkStorage destination, ItemStack type) {
        ItemStack other = swapCandidate(network, source.storage(), destination, type);
        if (other == null) {
            return false;
        }
        ItemStack out = destination.extract(other, other.getMaxStackSize());
        if (out.isEmpty()) {
            return false;
        }
        long movedBefore = moved;
        forgetCounts(destination.pos());
        boolean movedIn = move(controller, network, source, destination, type);
        ItemStack rest = out;
        if (movedIn) {
            int count = rest.getCount();
            rest = source.storage().insert(rest);
            moved += count - rest.getCount();
            touched.add(source.storage().pos());
        }
        forgetCounts(source.storage().pos());
        putAway(controller, network, destination.insert(rest));
        return movedIn && moved > movedBefore;
    }

    /** A stack type in {@code destination}, other than {@code type}, that ranks {@code source} at least as well. */
    @Nullable
    private ItemStack swapCandidate(StorageNetwork network, NetworkStorage source, NetworkStorage destination,
                                    ItemStack type) {
        int checked = 0;
        for (ItemStack candidate : countsOf(destination).keySet()) {
            if (checked++ >= MAX_SWAP_CANDIDATES) {
                break;
            }
            if (!ItemStack.isSameItemSameComponents(candidate, type)
                    && rank(network, source, candidate) <= rank(network, destination, candidate)) {
                return candidate.copyWithCount(1);
            }
        }
        return null;
    }

    /** Puts {@code rest} anywhere in the network, dropping at the controller what doesn't fit. Never deletes. */
    private void putAway(StorageControllerBlockEntity controller, StorageNetwork network, ItemStack rest) {
        if (!rest.isEmpty()) {
            forgetCounts(); // it could land anywhere
            rest = network.insert(rest);
        }
        Level level = controller.getLevel();
        if (!rest.isEmpty() && level != null) {
            BlockPos pos = controller.getBlockPos();
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, rest);
        }
    }

    private boolean move(StorageControllerBlockEntity controller, StorageNetwork network, Source source,
                         NetworkStorage destination, ItemStack type) {
        int wanted = Math.min(source.amount(), type.getMaxStackSize());
        int accepted = destination.simulateInsert(type.copyWithCount(wanted));
        if (accepted <= 0) {
            return false;
        }
        ItemStack taken = source.storage().extract(type, Math.min(wanted, accepted));
        if (taken.isEmpty()) {
            return false;
        }
        int count = taken.getCount();
        ItemStack rest = destination.insert(taken);
        int placed = count - rest.getCount();
        if (!rest.isEmpty()) {
            rest = source.storage().insert(rest);
        }
        forgetCounts(source.storage().pos());
        forgetCounts(destination.pos());
        putAway(controller, network, rest);
        if (placed <= 0) {
            return false;
        }
        moved += placed;
        touched.add(source.storage().pos());
        touched.add(destination.pos());
        if (destination.rules().role() == StorageRole.OVERFLOW) {
            toOverflow += placed;
        }
        return true;
    }

    private int amountOf(NetworkStorage storage, ItemStack type) {
        return (int) Math.min(countsOf(storage).getLong(type), Integer.MAX_VALUE);
    }

    /** The storage's counts, counting it now if they're missing (first use, or a move touched it). */
    private Object2LongOpenCustomHashMap<ItemStack> countsOf(NetworkStorage storage) {
        Object2LongOpenCustomHashMap<ItemStack> map = counts.get(storage.pos());
        if (map == null) {
            Object2LongOpenCustomHashMap<ItemStack> fresh = new Object2LongOpenCustomHashMap<>(NetworkEntry.ITEM_TYPE);
            storage.forEachStack(stack -> {
                if (stack.isEmpty()) {
                    return;
                }
                if (fresh.containsKey(stack)) {
                    fresh.addTo(stack, stack.getCount());
                } else {
                    fresh.put(stack.copyWithCount(1), stack.getCount()); // a copy: the visited stack is live
                }
            });
            map = fresh;
            counts.put(storage.pos(), map);
        }
        return map;
    }

    /** The insertion order, with "already holds it" answered from the counts. */
    private List<NetworkStorage> order(StorageNetwork network, ItemStack type) {
        List<NetworkStorage> order = orders.get(type);
        if (order == null) {
            order = network.insertionOrder(type, storage -> countsOf(storage).getLong(type) > 0);
            orders.put(type.copyWithCount(1), order);
        }
        return order;
    }

    private void forgetCounts() {
        counts.clear();
        orders.clear();
    }

    private void forgetCounts(BlockPos pos) {
        counts.remove(pos);
        orders.clear();
    }

    /** True if some of {@code type} sits anywhere but its best-ranked storage (so a later pass might move it). */
    private boolean unsettled(StorageNetwork network, ItemStack type) {
        List<NetworkStorage> order = order(network, type);
        NetworkStorage best = order.isEmpty() ? null : order.get(0);
        for (NetworkStorage storage : network.storages()) {
            if (storage != best && amountOf(storage, type) > 0) {
                return true;
            }
        }
        return false;
    }

    /** Where {@code storage} ranks for {@code type}: its index in the insertion order, or MAX_VALUE if it doesn't want it. */
    private int rank(StorageNetwork network, NetworkStorage storage, ItemStack type) {
        int rank = order(network, type).indexOf(storage);
        return rank < 0 ? Integer.MAX_VALUE : rank;
    }

    /** Items left in storages that don't want them: they had nowhere better to go. */
    private long unwanted(StorageNetwork network, ItemStack type) {
        List<NetworkStorage> order = order(network, type);
        long total = 0;
        for (NetworkStorage storage : network.storages()) {
            if (!order.contains(storage)) {
                total += amountOf(storage, type);
            }
        }
        return total;
    }

    /** "" or ".one", so the report can say "1 chest". */
    private static String plural(int count) {
        return count == 1 ? ".one" : "";
    }

    private record Source(NetworkStorage storage, int rank, int amount) {
    }

    // ---- report -----------------------------------------------------------------------------------------------

    public long moved() {
        return moved;
    }

    public long toOverflow() {
        return toOverflow;
    }

    public long stuck() {
        return stuck;
    }

    /** Lazy Chests whose order changed in the final local sort. */
    public int chestsSorted() {
        return chestsSorted;
    }

    /**
     * "Sort All finished: moved 1,234 items across 18 storages and sorted 5 chests. 210 went to Overflow. 37 had
     * nowhere to go."
     */
    public Component report() {
        NumberFormat format = NumberFormat.getIntegerInstance();
        MutableComponent text;
        if (moved > 0) {
            text = chestsSorted > 0
                    ? Component.translatable("lazystorage.message.sort_all.done_sorted" + plural(chestsSorted), format.format(moved), touched.size(), chestsSorted)
                    : Component.translatable("lazystorage.message.sort_all.done", format.format(moved), touched.size());
        } else {
            text = chestsSorted > 0
                    ? Component.translatable("lazystorage.message.sort_all.sorted_only" + plural(chestsSorted), chestsSorted)
                    : Component.translatable("lazystorage.message.sort_all.nothing");
        }
        if (toOverflow > 0) {
            text.append(" ").append(Component.translatable("lazystorage.message.sort_all.overflow", format.format(toOverflow)));
        }
        if (stuck > 0) {
            text.append(" ").append(Component.translatable("lazystorage.message.sort_all.stuck", format.format(stuck))
                    .withStyle(ChatFormatting.GOLD));
        }
        return text;
    }
}
