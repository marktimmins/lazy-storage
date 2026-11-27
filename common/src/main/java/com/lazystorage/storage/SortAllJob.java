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
 *     <li><b>Safe moves.</b> Each move simulates the insert first and only takes out what the destination accepts.
 *     If the destination still refuses part of it, that part goes back where it came from, then anywhere in the
 *     network, and only as a last resort is dropped at the controller. Items are never deleted or duplicated.</li>
 *     <li><b>Live plan.</b> The order is recomputed from the live contents for every move, so players can keep using
 *     the network while it runs.</li>
 *     <li><b>Spread over ticks.</b> Each tick gets a time budget ({@link #TICK_BUDGET_NANOS}).</li>
 * </ol>
 * Manual storages and locked storages ({@code StorageRules.locked}) are left completely alone: they are neither
 * emptied nor filled, and locked Lazy Chests aren't sorted.
 */
public final class SortAllJob {

    /** Work time per server tick (a tick is 50 ms). */
    public static final long TICK_BUDGET_NANOS = 3_000_000L;

    private enum Phase { MOVE, SORT_CHESTS, DONE }

    @Nullable
    private final UUID starter;
    private final List<ItemStack> itemTypes = new ArrayList<>();
    private final int estimatedChests;
    private int typeIndex;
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
        int total = itemTypes.size() + Math.max(estimatedChests, chestsToSort == null ? 0 : chestsToSort.size());
        if (total == 0 || phase == Phase.DONE) {
            return 100;
        }
        return Math.min(99, (typeIndex + chestIndex) * 100 / total);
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
        do {
            switch (phase) {
                case MOVE -> {
                    if (typeIndex >= itemTypes.size()) {
                        phase = Phase.SORT_CHESTS;
                        chestsToSort = network.chests().stream().map(LazyChestBlockEntity::getBlockPos).toList();
                    } else if (!moveOne(controller, network, itemTypes.get(typeIndex))) {
                        stuck += unwanted(network, itemTypes.get(typeIndex));
                        typeIndex++;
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
        List<NetworkStorage> order = network.insertionOrder(type);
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
        return false;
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
        if (!rest.isEmpty()) {
            rest = network.insert(rest);
        }
        Level level = controller.getLevel();
        if (!rest.isEmpty() && level != null) {
            BlockPos pos = controller.getBlockPos();
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, rest);
        }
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

    private static int amountOf(NetworkStorage storage, ItemStack type) {
        long[] total = {0};
        storage.forEachStack(stack -> {
            if (ItemStack.isSameItemSameComponents(stack, type)) {
                total[0] += stack.getCount();
            }
        });
        return (int) Math.min(total[0], Integer.MAX_VALUE);
    }

    /** Items left in storages that don't want them: they had nowhere better to go. */
    private static long unwanted(StorageNetwork network, ItemStack type) {
        List<NetworkStorage> order = network.insertionOrder(type);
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
