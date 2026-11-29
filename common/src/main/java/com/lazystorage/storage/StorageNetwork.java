package com.lazystorage.storage;

import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.routing.StorageRole;
import com.lazystorage.routing.StorageRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A snapshot view over the storages a controller can currently reach: linked Lazy Chests, plus the inventories
 * that linked Storage Connectors face. Cheap to create; build a fresh one per operation rather than holding on to it.
 * <p>
 * Inserting follows the routing rules of SPEC.md 5.2 (see {@link #insertionOrder}).
 */
public final class StorageNetwork {

    private final List<NetworkStorage> storages;
    /** For each storage, the linked block (Lazy Chest or Connector) it was reached through; empty if unknown. */
    private final List<BlockPos> memberPositions;

    StorageNetwork(List<NetworkStorage> storages) {
        this(storages, List.of());
    }

    StorageNetwork(List<NetworkStorage> storages, List<BlockPos> memberPositions) {
        this.storages = storages;
        this.memberPositions = memberPositions;
    }

    /** The linked block storage {@code index} was reached through (for a Connector, not the inventory it faces). */
    public BlockPos memberPos(int index) {
        return index < memberPositions.size() ? memberPositions.get(index) : storages.get(index).pos();
    }

    /** The storage whose inventory is at {@code pos}, or null. */
    @Nullable
    public NetworkStorage find(BlockPos pos) {
        for (NetworkStorage storage : storages) {
            if (storage.pos().equals(pos)) {
                return storage;
            }
        }
        return null;
    }

    /** A network of just this one storage (By Chest view: take from a specific chest). */
    public static StorageNetwork of(NetworkStorage storage) {
        return new StorageNetwork(List.of(storage));
    }

    /** Every reachable storage, in link order. */
    public List<NetworkStorage> storages() {
        return storages;
    }

    /** Just the Lazy Chests (for chest-specific features such as sorting). */
    public List<LazyChestBlockEntity> chests() {
        List<LazyChestBlockEntity> chests = new ArrayList<>();
        for (NetworkStorage storage : storages) {
            if (storage instanceof LazyChestStorage lazy) {
                chests.add(lazy.chest());
            }
        }
        return chests;
    }

    /** Every stored item type with its total, merging identical stacks across all storages. */
    public List<NetworkEntry> contents() {
        return contentsOf(storages);
    }

    /** Every item type in these storages with its total. */
    public static List<NetworkEntry> contentsOf(List<NetworkStorage> storages) {
        Map<ItemKey, long[]> totals = new LinkedHashMap<>();
        for (NetworkStorage storage : storages) {
            storage.forEachStack(stack -> totals.computeIfAbsent(new ItemKey(stack), k -> new long[1])[0] += stack.getCount());
        }
        List<NetworkEntry> entries = new ArrayList<>(totals.size());
        totals.forEach((key, total) -> entries.add(new NetworkEntry(key.prototype(), total[0])));
        return entries;
    }

    /** Total stored of the given item type. */
    public long count(ItemStack prototype) {
        long[] total = {0};
        for (NetworkStorage storage : storages) {
            storage.forEachStack(stack -> {
                if (ItemStack.isSameItemSameComponents(stack, prototype)) {
                    total[0] += stack.getCount();
                }
            });
        }
        return total[0];
    }

    /**
     * Removes up to {@code amount} of the given item type (capped at one max stack) and returns it.
     * Returns an empty stack if none is stored.
     */
    public ItemStack extract(ItemStack prototype, int amount) {
        int wanted = Math.min(amount, prototype.getMaxStackSize());
        ItemStack result = ItemStack.EMPTY;
        for (NetworkStorage storage : storages) {
            if (wanted <= 0) {
                break;
            }
            ItemStack taken = storage.extract(prototype, wanted);
            if (taken.isEmpty()) {
                continue;
            }
            wanted -= taken.getCount();
            if (result.isEmpty()) {
                result = taken;
            } else {
                result.grow(taken.getCount());
            }
        }
        return result;
    }

    /**
     * Inserts as much of {@code stack} as fits and returns the remainder. The given stack is consumed;
     * pass a copy if the caller still needs it.
     */
    public ItemStack insert(ItemStack stack) {
        ItemStack remaining = stack;
        for (NetworkStorage storage : insertionOrder(stack)) {
            if (remaining.isEmpty()) {
                break;
            }
            remaining = storage.insert(remaining);
        }
        return remaining;
    }

    /**
     * The storages an item may go into, best first (SPEC.md 5.2):
     * <ol>
     *     <li>If any Filtered storage asks for the item ("requested"): those storages, most specific filter first
     *     (exact item, then tag, then mod, then category, then blacklists), then by priority. After them come
     *     Overflow storages, then General ones.</li>
     *     <li>Otherwise ("unrequested"): General storages only.</li>
     * </ol>
     * Manual storages never receive items. A storage set to "only items already here" is skipped unless it
     * already holds the item. Ties are broken by priority, then storages already holding the item, then Lazy Chests
     * before connected inventories, then link order.
     */
    public List<NetworkStorage> insertionOrder(ItemStack stack) {
        return insertionOrder(stack, storage -> storage.contains(stack));
    }

    /**
     * {@link #insertionOrder(ItemStack)} with a caller-supplied "already holds this item" check (Sort All answers it
     * from its own counts instead of scanning every storage).
     */
    public List<NetworkStorage> insertionOrder(ItemStack stack, java.util.function.Predicate<NetworkStorage> holdsItem) {
        List<Candidate> filtered = new ArrayList<>();
        List<Candidate> overflow = new ArrayList<>();
        List<Candidate> general = new ArrayList<>();
        for (int i = 0; i < storages.size(); i++) {
            NetworkStorage storage = storages.get(i);
            StorageRules rules = storage.rules();
            if (rules.role() == StorageRole.MANUAL) {
                continue;
            }
            int specificity = rules.role() == StorageRole.FILTERED ? rules.specificity(stack) : 0;
            if (specificity < 0) {
                continue;
            }
            boolean holds = holdsItem.test(storage);
            if (rules.onlyExisting() && !holds) {
                continue;
            }
            Candidate candidate = new Candidate(storage, specificity, rules.priority(), holds, i);
            switch (rules.role()) {
                case FILTERED -> filtered.add(candidate);
                case OVERFLOW -> overflow.add(candidate);
                default -> general.add(candidate);
            }
        }
        List<NetworkStorage> order = new ArrayList<>();
        if (!filtered.isEmpty()) {
            // Priority first (the order in the Chest Manager), then the most specific filter (decision 77).
            filtered.sort(Comparator.comparingInt(Candidate::priority).reversed()
                    .thenComparing(Comparator.comparingInt(Candidate::specificity).reversed())
                    .thenComparing(Candidate.TIE_BREAK));
            overflow.sort(Candidate.TIE_BREAK);
            filtered.forEach(c -> order.add(c.storage()));
            overflow.forEach(c -> order.add(c.storage()));
        }
        general.sort(Candidate.TIE_BREAK);
        general.forEach(c -> order.add(c.storage()));
        return order;
    }

    private record Candidate(NetworkStorage storage, int specificity, int priority, boolean holds, int linkIndex) {
        static final Comparator<Candidate> TIE_BREAK = Comparator.comparingInt(Candidate::priority).reversed()
                .thenComparing(Candidate::holds, Comparator.reverseOrder())
                .thenComparing(c -> c.storage().isLazyChest(), Comparator.reverseOrder())
                .thenComparingInt(Candidate::linkIndex);
    }

    /** Hash key treating stacks with the same item and components as equal (count ignored). */
    private record ItemKey(ItemStack prototype) {

        ItemKey(ItemStack prototype) {
            this.prototype = prototype.copyWithCount(1);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof ItemKey other && ItemStack.isSameItemSameComponents(prototype, other.prototype);
        }

        @Override
        public int hashCode() {
            return ItemStack.hashItemAndComponents(prototype);
        }
    }
}
