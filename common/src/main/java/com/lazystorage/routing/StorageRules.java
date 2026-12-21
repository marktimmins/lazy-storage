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
 * already here", "locked" (left alone by Sort All), "auto-sort" (a Lazy Chest re-sorts itself whenever its
 * contents change; ignored by other storages) and "auto name" (named after its first filter, see {@link AutoName}).
 * Smelter connectors (decision 84) also use "keep fuel" (one piece of fuel from the network when the furnace needs it, decision 90) and "collect output"
 * (smelted items go back into the network), both on by default; "full batches" (only feed as many as whole pieces
 * of fuel cook, decision 88; on by default) and "stock limit" (stop cooking an item once the network holds that many
 * of its result; 0 = no limit). They mean nothing for other storages. Lazy Chests and Storage Connectors store them, and they stay on the item when the block is
 * broken (data component {@code lazystorage:storage_rules}).
 */
public record StorageRules(StorageRole role, boolean blacklist, List<FilterEntry> filters, int priority, boolean onlyExisting,
                           boolean locked, boolean autoSort, boolean autoName, boolean keepFuel, boolean collectOutput,
                           boolean fullBatches, int stockLimit) {

    /** Not a gameplay limit (the grid grows and scrolls): only a guard against absurd packets and saves. */
    public static final int MAX_FILTERS = 1000;
    /** Filters that may keep a source stack (for exact matching); further ones are added as plain item filters. */
    public static final int MAX_SOURCED_FILTERS = 64;
    public static final int MAX_PRIORITY = 999;
    /** The stock limit's steps in the rules editor (0 = no limit). */
    public static final int[] STOCK_STEPS = {0, 16, 32, 64, 128, 256, 512, 1024, 2048, 4096, 8192};
    public static final int MAX_STOCK_LIMIT = 8192;

    public static final StorageRules DEFAULT = new StorageRules(StorageRole.GENERAL, false, List.of(), 0, false, false, false, true, true, true, true, 0);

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
            Codec.BOOL.optionalFieldOf("only_existing", false).forGetter(StorageRules::onlyExisting),
            Codec.BOOL.optionalFieldOf("locked", false).forGetter(StorageRules::locked),
            Codec.BOOL.optionalFieldOf("auto_sort", false).forGetter(StorageRules::autoSort),
            // Always written, and missing means off: storages saved with edited rules before auto name became the
            // default keep it off. (Storages whose rules were never edited saved no rules at all, so they load as the
            // new default, with it on; that only shows once they get filters.)
            Codec.BOOL.fieldOf("auto_name").orElse(false).forGetter(StorageRules::autoName),
            Codec.BOOL.optionalFieldOf("keep_fuel", true).forGetter(StorageRules::keepFuel),
            Codec.BOOL.optionalFieldOf("collect_output", true).forGetter(StorageRules::collectOutput),
            Codec.BOOL.optionalFieldOf("full_batches", true).forGetter(StorageRules::fullBatches),
            Codec.INT.optionalFieldOf("stock_limit", 0).forGetter(StorageRules::stockLimit)
    ).apply(i, StorageRules::new));

    private static final int FLAG_BLACKLIST = 1;
    private static final int FLAG_ONLY_EXISTING = 2;
    private static final int FLAG_LOCKED = 4;
    private static final int FLAG_AUTO_SORT = 8;
    private static final int FLAG_AUTO_NAME = 16;
    private static final int FLAG_KEEP_FUEL = 32;
    private static final int FLAG_COLLECT_OUTPUT = 64;
    private static final int FLAG_FULL_BATCHES = 128;
    private static final StreamCodec<RegistryFriendlyByteBuf, List<FilterEntry>> FILTERS_STREAM_CODEC =
            FilterEntry.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_FILTERS));

    /** Written by hand: the booleans travel as one flags byte. */
    public static final StreamCodec<RegistryFriendlyByteBuf, StorageRules> STREAM_CODEC = StreamCodec.of(
            (buf, rules) -> {
                buf.writeVarInt(rules.role.ordinal());
                buf.writeVarInt((rules.blacklist ? FLAG_BLACKLIST : 0) | (rules.onlyExisting ? FLAG_ONLY_EXISTING : 0)
                        | (rules.locked ? FLAG_LOCKED : 0) | (rules.autoSort ? FLAG_AUTO_SORT : 0)
                        | (rules.autoName ? FLAG_AUTO_NAME : 0) | (rules.keepFuel ? FLAG_KEEP_FUEL : 0)
                        | (rules.collectOutput ? FLAG_COLLECT_OUTPUT : 0) | (rules.fullBatches ? FLAG_FULL_BATCHES : 0));
                FILTERS_STREAM_CODEC.encode(buf, rules.filters);
                buf.writeVarInt(rules.priority);
                buf.writeVarInt(rules.stockLimit);
            },
            buf -> {
                StorageRole role = StorageRole.byId(buf.readVarInt());
                int flags = buf.readVarInt();
                List<FilterEntry> filters = FILTERS_STREAM_CODEC.decode(buf);
                int priority = buf.readVarInt();
                int stockLimit = buf.readVarInt();
                return new StorageRules(role, (flags & FLAG_BLACKLIST) != 0, filters, priority,
                        (flags & FLAG_ONLY_EXISTING) != 0, (flags & FLAG_LOCKED) != 0, (flags & FLAG_AUTO_SORT) != 0,
                        (flags & FLAG_AUTO_NAME) != 0, (flags & FLAG_KEEP_FUEL) != 0, (flags & FLAG_COLLECT_OUTPUT) != 0,
                        (flags & FLAG_FULL_BATCHES) != 0, stockLimit);
            });

    public StorageRules {
        filters = List.copyOf(filters.size() > MAX_FILTERS ? filters.subList(0, MAX_FILTERS) : filters);
        priority = Math.max(-MAX_PRIORITY, Math.min(MAX_PRIORITY, priority));
        stockLimit = Math.max(0, Math.min(MAX_STOCK_LIMIT, stockLimit));
    }

    /** Without the smelter settings (both on). */
    public StorageRules(StorageRole role, boolean blacklist, List<FilterEntry> filters, int priority, boolean onlyExisting,
                        boolean locked, boolean autoSort, boolean autoName) {
        this(role, blacklist, filters, priority, onlyExisting, locked, autoSort, autoName, true, true, true, 0);
    }

    public StorageRules withFullBatches(boolean fullBatches) {
        return new StorageRules(role, blacklist, filters, priority, onlyExisting, locked, autoSort, autoName, keepFuel, collectOutput, fullBatches, stockLimit);
    }

    public StorageRules withStockLimit(int stockLimit) {
        return new StorageRules(role, blacklist, filters, priority, onlyExisting, locked, autoSort, autoName, keepFuel, collectOutput, fullBatches, stockLimit);
    }

    /** The next stock-limit step up ({@code direction} > 0) or down from the current limit. */
    public StorageRules withStockStep(int direction) {
        int next = stockLimit;
        if (direction > 0) {
            for (int step : STOCK_STEPS) {
                if (step > stockLimit) {
                    next = step;
                    break;
                }
            }
        } else {
            for (int i = STOCK_STEPS.length - 1; i >= 0; i--) {
                if (STOCK_STEPS[i] < stockLimit) {
                    next = STOCK_STEPS[i];
                    break;
                }
            }
        }
        return withStockLimit(next);
    }

    public StorageRules withKeepFuel(boolean keepFuel) {
        return new StorageRules(role, blacklist, filters, priority, onlyExisting, locked, autoSort, autoName, keepFuel, collectOutput, fullBatches, stockLimit);
    }

    public StorageRules withCollectOutput(boolean collectOutput) {
        return new StorageRules(role, blacklist, filters, priority, onlyExisting, locked, autoSort, autoName, keepFuel, collectOutput, fullBatches, stockLimit);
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
        return new StorageRules(role, blacklist, filters, priority, onlyExisting, locked, autoSort, autoName, keepFuel, collectOutput, fullBatches, stockLimit);
    }

    public StorageRules withBlacklist(boolean blacklist) {
        return new StorageRules(role, blacklist, filters, priority, onlyExisting, locked, autoSort, autoName, keepFuel, collectOutput, fullBatches, stockLimit);
    }

    public StorageRules withPriority(int priority) {
        return new StorageRules(role, blacklist, filters, priority, onlyExisting, locked, autoSort, autoName, keepFuel, collectOutput, fullBatches, stockLimit);
    }

    public StorageRules withLocked(boolean locked) {
        return new StorageRules(role, blacklist, filters, priority, onlyExisting, locked, autoSort, autoName, keepFuel, collectOutput, fullBatches, stockLimit);
    }

    public StorageRules withAutoSort(boolean autoSort) {
        return new StorageRules(role, blacklist, filters, priority, onlyExisting, locked, autoSort, autoName, keepFuel, collectOutput, fullBatches, stockLimit);
    }

    public StorageRules withAutoName(boolean autoName) {
        return new StorageRules(role, blacklist, filters, priority, onlyExisting, locked, autoSort, autoName, keepFuel, collectOutput, fullBatches, stockLimit);
    }

    public StorageRules withOnlyExisting(boolean onlyExisting) {
        return new StorageRules(role, blacklist, filters, priority, onlyExisting, locked, autoSort, autoName, keepFuel, collectOutput, fullBatches, stockLimit);
    }

    /**
     * Adds a filter. Does nothing if the filter is already there or the list is full. A General storage becomes
     * Filtered, because filters only apply to Filtered storages.
     */
    public StorageRules withFilterAdded(FilterEntry entry) {
        if (!entry.source().isEmpty() && filters.stream().filter(f -> !f.source().isEmpty()).count() >= MAX_SOURCED_FILTERS) {
            if (entry.kind() == FilterEntry.Kind.EXACT || entry.icon().isEmpty()) {
                return this;
            }
            entry = FilterEntry.ofItem(entry.icon().get()); // keep the filter, without its (size-capped) source
        }
        FilterEntry added = entry;
        if (filters.size() >= MAX_FILTERS || filters.stream().anyMatch(f -> f.filter().equals(added.filter()))) {
            return this;
        }
        List<FilterEntry> list = new ArrayList<>(filters);
        list.add(entry);
        return new StorageRules(role == StorageRole.GENERAL ? StorageRole.FILTERED : role, blacklist, list, priority, onlyExisting, locked, autoSort, autoName, keepFuel, collectOutput, fullBatches, stockLimit);
    }

    /** The same rules with no filter source stacks: enough for summaries such as the Chest Manager's rows. */
    public StorageRules withoutSources() {
        if (filters.stream().allMatch(f -> f.source().isEmpty())) {
            return this;
        }
        List<FilterEntry> list = filters.stream().map(f -> new FilterEntry(f.filter(), f.icon())).toList();
        return new StorageRules(role, blacklist, list, priority, onlyExisting, locked, autoSort, autoName, keepFuel, collectOutput, fullBatches, stockLimit);
    }

    public StorageRules withFilterReplaced(int index, FilterEntry entry) {
        if (index < 0 || index >= filters.size()
                || filters.stream().anyMatch(f -> f != filters.get(index) && f.filter().equals(entry.filter()))) {
            return this;
        }
        List<FilterEntry> list = new ArrayList<>(filters);
        list.set(index, entry);
        return new StorageRules(role, blacklist, list, priority, onlyExisting, locked, autoSort, autoName, keepFuel, collectOutput, fullBatches, stockLimit);
    }

    public StorageRules withFilterRemoved(int index) {
        if (index < 0 || index >= filters.size()) {
            return this;
        }
        List<FilterEntry> list = new ArrayList<>(filters);
        list.remove(index);
        return new StorageRules(role, blacklist, list, priority, onlyExisting, locked, autoSort, autoName, keepFuel, collectOutput, fullBatches, stockLimit);
    }
}
