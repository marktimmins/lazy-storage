package com.lazystorage.routing;

import com.lazystorage.chest.OldSaves;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * One filter rule on a storage (SPEC.md 5.1), written as a string:
 * <ul>
 *     <li>{@code minecraft:diamond}: an item (enchantments, damage, names and other components are ignored)</li>
 *     <li>{@code =minecraft:diamond_sword}: exactly the item it was made from, components and all (decision 60)</li>
 *     <li>{@code #c:ores}: an item tag</li>
 *     <li>{@code @create}: every item from a mod</li>
 *     <li>{@code %lazystorage:ores}: a category (SPEC.md 5.3)</li>
 *     <li>{@code *slab*}: a text pattern (decision 76) on the item id, {@code *} meaning any characters</li>
 * </ul>
 * {@code icon} is the item the entry was made from. It is shown in the GUI, and it is what clicking the entry
 * cycles around (the item, exactly that stack, its tags, its mod, its categories). Typed-in entries have no icon.
 * {@code source} is the stack it was made from when that stack had components (enchantments, damage, a name...),
 * otherwise empty; exact entries match against it.
 */
public record FilterEntry(String filter, Optional<Item> icon, ItemStack source) {

    public enum Kind {
        /**
         * Specificity order (SPEC.md 5.2), used after priority: an exact stack beats an item, an item beats a tag or
         * a text pattern, those beat a mod, a mod beats a category.
         */
        CATEGORY(1), MOD(2), TEXT(3), TAG(3), ITEM(4), EXACT(5);

        public final int specificity;

        Kind(int specificity) {
            this.specificity = specificity;
        }
    }

    public static final Codec<FilterEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("filter").forGetter(FilterEntry::filter),
            OldSaves.ITEM_BY_NAME.lenientOptionalFieldOf("icon").forGetter(FilterEntry::icon),
            OldSaves.LENIENT_STACK.optionalFieldOf("stack").forGetter(e -> e.source.isEmpty() ? Optional.empty() : Optional.of(e.source))
    ).apply(i, (filter, icon, stack) -> new FilterEntry(upgradeFilter(filter), icon, stack.orElse(ItemStack.EMPTY))));

    /** An item or exact filter naming an item renamed since it was saved gets the new name (decision 94). */
    static String upgradeFilter(String filter) {
        if (filter.startsWith("=")) {
            return "=" + OldSaves.fixItemId(filter.substring(1));
        }
        boolean item = !filter.isEmpty() && "#@%".indexOf(filter.charAt(0)) < 0 && filter.indexOf('*') < 0;
        return item ? OldSaves.fixItemId(filter) : filter;
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, FilterEntry> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, FilterEntry::filter,
            ByteBufCodecs.optional(ByteBufCodecs.registry(Registries.ITEM)), FilterEntry::icon,
            ItemStack.OPTIONAL_STREAM_CODEC, FilterEntry::source,
            FilterEntry::new);

    /** Largest stack (saved NBT size) an exact filter keeps; bigger ones only offer the plain item filter. */
    public static final int MAX_SOURCE_BYTES = 1024;

    public FilterEntry {
        source = source.isEmpty() ? ItemStack.EMPTY : source.copyWithCount(1);
    }

    public FilterEntry(String filter, Optional<Item> icon) {
        this(filter, icon, ItemStack.EMPTY);
    }

    /** Value equality (ItemStack itself has none). */
    @Override
    public boolean equals(Object o) {
        return o instanceof FilterEntry other && filter.equals(other.filter) && icon.equals(other.icon)
                && ItemStack.matches(source, other.source);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * filter.hashCode() + icon.hashCode()) + (source.isEmpty() ? 0 : ItemStack.hashItemAndComponents(source));
    }

    public Kind kind() {
        if (filter.startsWith("#")) {
            return Kind.TAG;
        }
        if (filter.startsWith("@")) {
            return Kind.MOD;
        }
        if (filter.startsWith("%")) {
            return Kind.CATEGORY;
        }
        if (filter.startsWith("=")) {
            return Kind.EXACT;
        }
        if (filter.indexOf('*') >= 0) {
            return Kind.TEXT;
        }
        return Kind.ITEM;
    }

    /** The filter without its prefix: an item id, tag id, mod id or category id. */
    public String value() {
        return kind() == Kind.ITEM || kind() == Kind.TEXT ? filter : filter.substring(1);
    }

    public boolean matches(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return switch (kind()) {
            case ITEM -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(filter);
            case EXACT -> !source.isEmpty() && ItemStack.isSameItemSameComponents(stack, source);
            case TAG -> {
                TagKey<Item> tag = tagKey();
                yield tag != null && stack.is(tag);
            }
            case MOD -> BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals(value());
            case TEXT -> matchesText(filter, BuiltInRegistries.ITEM.getKey(stack.getItem()));
            case CATEGORY -> {
                Identifier id = Identifier.tryParse(value());
                Category category = id == null ? null : Categories.get(id);
                yield category != null && category.matches(stack);
            }
        };
    }

    /** Compiled text patterns, shared (routing checks them for every item it places). */
    private static final Map<String, Pattern> PATTERNS = new ConcurrentHashMap<>();
    private static final int MAX_CACHED_PATTERNS = 1024;
    /** First item each text pattern matches, for drawing it (the registry doesn't change once the game runs). */
    private static final Map<String, Item> TEXT_ICONS = new ConcurrentHashMap<>();

    /**
     * A text pattern matches an item id when it matches the whole id ({@code create:*}) or just its path
     * ({@code *slab*}, {@code oak_*}). {@code *} stands for any characters; everything else is literal.
     */
    static boolean matchesText(String pattern, Identifier id) {
        if (PATTERNS.size() > MAX_CACHED_PATTERNS) {
            PATTERNS.clear(); // only real filters get compiled again; this bounds what a modified client can pile up
        }
        Pattern compiled = PATTERNS.computeIfAbsent(pattern, p -> {
            StringBuilder regex = new StringBuilder();
            for (String part : p.split("\\*", -1)) {
                if (!regex.isEmpty()) {
                    regex.append(".*");
                }
                regex.append(Pattern.quote(part));
            }
            return Pattern.compile(regex.toString());
        });
        return compiled.matcher(id.getPath()).matches() || compiled.matcher(id.toString()).matches();
    }

    @Nullable
    public TagKey<Item> tagKey() {
        Identifier id = kind() == Kind.TAG ? Identifier.tryParse(value()) : null;
        return id == null ? null : TagKey.create(Registries.ITEM, id);
    }

    /** What to draw for this entry. The GUI draws categories from the synced category list instead. */
    public ItemStack displayStack() {
        if (kind() == Kind.EXACT) {
            return source.isEmpty() ? new ItemStack(Items.BARRIER) : source.copy();
        }
        if (icon.isPresent()) {
            return new ItemStack(icon.get());
        }
        switch (kind()) {
            case ITEM -> {
                Identifier id = Identifier.tryParse(filter);
                Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(id);
                return item == Items.AIR ? new ItemStack(Items.BARRIER) : new ItemStack(item);
            }
            case TAG -> {
                TagKey<Item> tag = tagKey();
                if (tag != null) {
                    var members = BuiltInRegistries.ITEM.get(tag);
                    if (members.isPresent() && members.get().size() > 0) {
                        return new ItemStack(members.get().get(0));
                    }
                }
                return new ItemStack(Items.NAME_TAG);
            }
            case TEXT -> {
                if (TEXT_ICONS.size() > MAX_CACHED_PATTERNS) {
                    TEXT_ICONS.clear();
                }
                Item first = TEXT_ICONS.computeIfAbsent(filter, f -> {
                    for (Item item : BuiltInRegistries.ITEM) {
                        if (item != Items.AIR && matchesText(f, BuiltInRegistries.ITEM.getKey(item))) {
                            return item;
                        }
                    }
                    return Items.NAME_TAG;
                });
                return new ItemStack(first);
            }
            case MOD -> {
                for (Item item : BuiltInRegistries.ITEM) {
                    if (BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(value())) {
                        return new ItemStack(item);
                    }
                }
                return new ItemStack(Items.BOOK);
            }
            default -> {
                return new ItemStack(Items.BOOKSHELF);
            }
        }
    }

    // ---- making entries ---------------------------------------------------------------------------------------

    public static FilterEntry ofItem(Item item) {
        return new FilterEntry(BuiltInRegistries.ITEM.getKey(item).toString(), Optional.of(item));
    }

    /**
     * An item filter made from a stack. If the stack has components (enchantments, damage, a name...), the entry
     * remembers it, so clicking the entry offers "exactly this" as well.
     */
    public static FilterEntry ofStack(ItemStack stack, HolderLookup.Provider registries) {
        if (stack.getComponentsPatch().isEmpty() || !fitsAsSource(stack, registries)) {
            return ofItem(stack.getItem());
        }
        return new FilterEntry(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), Optional.of(stack.getItem()), stack);
    }

    /**
     * Whether a stack is small enough to keep as an exact filter's source (decision 65). Rules are saved on the
     * block and its item and sent to everyone viewing them, so a shulker box full of books mustn't ride along.
     */
    public static boolean fitsAsSource(ItemStack stack, HolderLookup.Provider registries) {
        return ItemStack.CODEC.encodeStart(registries.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), stack)
                .result().map(tag -> tag.sizeInBytes() <= MAX_SOURCE_BYTES).orElse(false);
    }

    /** Exactly this stack: same item and components. */
    public static FilterEntry exact(ItemStack stack) {
        return new FilterEntry("=" + BuiltInRegistries.ITEM.getKey(stack.getItem()), Optional.of(stack.getItem()), stack);
    }

    /**
     * Parses what a player typed: {@code #tag}, {@code @mod}, {@code %category}, a text pattern with {@code *}
     * ({@code *slab*}) or an item id ({@code diamond} means {@code minecraft:diamond}). Returns null if it isn't valid.
     */
    @Nullable
    public static FilterEntry parse(String text) {
        String s = text.trim().toLowerCase(Locale.ROOT);
        if (s.length() < 2) {
            return null;
        }
        char prefix = s.charAt(0);
        if (prefix == '@') {
            return s.substring(1).matches("[a-z0-9_.-]+") ? new FilterEntry(s, Optional.empty()) : null;
        }
        if (prefix == '#' || prefix == '%') {
            Identifier id = Identifier.tryParse(s.substring(1));
            return id == null ? null : new FilterEntry(prefix + id.toString(), Optional.empty());
        }
        if (s.indexOf('*') >= 0) {
            // A text pattern needs something besides stars (a lone * is what a General storage is for).
            return s.matches("[a-z0-9_.:/*-]+") && !s.replace("*", "").isEmpty() && s.length() <= 64
                    ? new FilterEntry(s, Optional.empty()) : null;
        }
        Identifier id = Identifier.tryParse(s);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
            return null;
        }
        return ofItem(BuiltInRegistries.ITEM.getValue(id));
    }

    /**
     * Cycles an entry made from an item: the item, then each of its tags, then its mod, then each category it's
     * in, then back to the item. Returns null if the entry has no icon item to cycle around.
     */
    @Nullable
    public FilterEntry cycle() {
        if (icon.isEmpty()) {
            return null;
        }
        List<String> options = cycleOptions(icon.get(), !source.isEmpty());
        int index = options.indexOf(filter);
        return new FilterEntry(options.get((index + 1) % options.size()), icon, source);
    }

    /**
     * Every filter an entry made from an item can switch to, in cycle order (item, exact, tags, mod, categories).
     * Empty without an icon item. Categories are only loaded on the server, so work this out there.
     */
    public List<String> options() {
        return icon.isEmpty() ? List.of() : cycleOptions(icon.get(), !source.isEmpty());
    }

    /** This entry switched to {@code option}, or null if that isn't one of its {@link #options()}. */
    @Nullable
    public FilterEntry withOption(String option) {
        return options().contains(option) ? new FilterEntry(option, icon, source) : null;
    }

    static List<String> cycleOptions(Item item, boolean exact) {
        ItemStack stack = new ItemStack(item);
        List<String> options = new ArrayList<>();
        options.add(BuiltInRegistries.ITEM.getKey(item).toString());
        if (exact) {
            options.add("=" + BuiltInRegistries.ITEM.getKey(item));
        }
        stack.typeHolder().tags().map(t -> "#" + t.location()).sorted().forEach(options::add);
        options.add("@" + BuiltInRegistries.ITEM.getKey(item).getNamespace());
        Categories.all().stream()
                .filter(c -> c.matches(stack))
                .sorted(Comparator.comparing(c -> c.id().toString()))
                .forEach(c -> options.add("%" + c.id()));
        return options;
    }
}
