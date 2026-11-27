package com.lazystorage.routing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * A storage's routing settings (SPEC.md 5.1): role, whitelist or blacklist filters, priority, and "only items
 * already here". Lazy Chests and Storage Connectors store them, and they stay on the item when the block is
 * broken (data component {@code lazystorage:storage_rules}).
 */
public record StorageRules(StorageRole role, boolean blacklist, List<FilterEntry> filters, int priority, boolean onlyExisting) {

    /** Not a gameplay limit (the grid grows and scrolls): only a guard against absurd packets and saves. */
    public static final int MAX_FILTERS = 1000;
    public static final int MAX_PRIORITY = 999;

    public static final StorageRules DEFAULT = new StorageRules(StorageRole.GENERAL, false, List.of(), 0, false);

    private static final Codec<StorageRole> ROLE_CODEC = Codec.STRING.xmap(s -> {
        for (StorageRole role : StorageRole.values()) {
            if (role.key().equals(s)) {
                return role;
            }
        }
        return StorageRole.GENERAL;
    }, StorageRole::key);

    public static final Codec<StorageRules> CODEC = RecordCodecBuilder.create(i -> i.group(
            ROLE_CODEC.optionalFieldOf("role", StorageRole.GENERAL).forGetter(StorageRules::role),
            Codec.BOOL.optionalFieldOf("blacklist", false).forGetter(StorageRules::blacklist),
            FilterEntry.CODEC.listOf().optionalFieldOf("filters", List.of()).forGetter(StorageRules::filters),
            Codec.INT.optionalFieldOf("priority", 0).forGetter(StorageRules::priority),
            Codec.BOOL.optionalFieldOf("only_existing", false).forGetter(StorageRules::onlyExisting)
    ).apply(i, StorageRules::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageRules> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(StorageRole::byId, StorageRole::ordinal), StorageRules::role,
            ByteBufCodecs.BOOL, StorageRules::blacklist,
            FilterEntry.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_FILTERS)), StorageRules::filters,
            ByteBufCodecs.VAR_INT, StorageRules::priority,
            ByteBufCodecs.BOOL, StorageRules::onlyExisting,
            StorageRules::new);

    public StorageRules {
        filters = List.copyOf(filters.size() > MAX_FILTERS ? filters.subList(0, MAX_FILTERS) : filters);
        priority = Math.max(-MAX_PRIORITY, Math.min(MAX_PRIORITY, priority));
    }

    public boolean isDefault() {
        return equals(DEFAULT);
    }

    /**
     * How specifically this storage's filters ask for the item. Returns:
     * <ul>
     *     <li>the highest {@link FilterEntry.Kind#specificity} of a matching whitelist entry;</li>
     *     <li>0 for a blacklist that doesn't exclude it ("anything except...");</li>
     *     <li>-1 if the filters don't want the item at all.</li>
     * </ul>
     * Only {@link StorageRole#FILTERED} storages use this.
     */
    public int specificity(ItemStack stack) {
        if (blacklist) {
            for (FilterEntry entry : filters) {
                if (entry.matches(stack)) {
                    return -1;
                }
            }
            return 0;
        }
        int best = -1;
        for (FilterEntry entry : filters) {
            if (entry.kind().specificity > best && entry.matches(stack)) {
                best = entry.kind().specificity;
            }
        }
        return best;
    }

    // ---- edits (each returns a new value) -----------------------------------------------------------------------

    public StorageRules withRole(StorageRole role) {
        return new StorageRules(role, blacklist, filters, priority, onlyExisting);
    }

    public StorageRules withBlacklist(boolean blacklist) {
        return new StorageRules(role, blacklist, filters, priority, onlyExisting);
    }

    public StorageRules withPriority(int priority) {
        return new StorageRules(role, blacklist, filters, priority, onlyExisting);
    }

    public StorageRules withOnlyExisting(boolean onlyExisting) {
        return new StorageRules(role, blacklist, filters, priority, onlyExisting);
    }

    /**
     * Adds a filter. Does nothing if the filter is already there or the list is full. A General storage becomes
     * Filtered, because filters only apply to Filtered storages.
     */
    public StorageRules withFilterAdded(FilterEntry entry) {
        if (filters.size() >= MAX_FILTERS || filters.stream().anyMatch(f -> f.filter().equals(entry.filter()))) {
            return this;
        }
        List<FilterEntry> list = new ArrayList<>(filters);
        list.add(entry);
        return new StorageRules(role == StorageRole.GENERAL ? StorageRole.FILTERED : role, blacklist, list, priority, onlyExisting);
    }

    public StorageRules withFilterReplaced(int index, FilterEntry entry) {
        if (index < 0 || index >= filters.size()
                || filters.stream().anyMatch(f -> f != filters.get(index) && f.filter().equals(entry.filter()))) {
            return this;
        }
        List<FilterEntry> list = new ArrayList<>(filters);
        list.set(index, entry);
        return new StorageRules(role, blacklist, list, priority, onlyExisting);
    }

    public StorageRules withFilterRemoved(int index) {
        if (index < 0 || index >= filters.size()) {
            return this;
        }
        List<FilterEntry> list = new ArrayList<>(filters);
        list.remove(index);
        return new StorageRules(role, blacklist, list, priority, onlyExisting);
    }
}
