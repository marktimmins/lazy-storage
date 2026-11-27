package com.lazystorage.routing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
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

/**
 * One filter rule on a storage (SPEC.md 5.1), written as a string:
 * <ul>
 *     <li>{@code minecraft:diamond}: an exact item (components are ignored)</li>
 *     <li>{@code #c:ores}: an item tag</li>
 *     <li>{@code @create}: every item from a mod</li>
 *     <li>{@code %lazystorage:ores}: a category (SPEC.md 5.3)</li>
 * </ul>
 * {@code icon} is the item the entry was made from. It is shown in the GUI, and it is what clicking the entry
 * cycles around (the item, its tags, its mod, its categories). Typed-in entries have no icon.
 */
public record FilterEntry(String filter, Optional<Item> icon) {

    public enum Kind {
        /** Specificity order (SPEC.md 5.2): an exact item beats a tag, a tag beats a mod, a mod beats a category. */
        CATEGORY(1), MOD(2), TAG(3), ITEM(4);

        public final int specificity;

        Kind(int specificity) {
            this.specificity = specificity;
        }
    }

    public static final Codec<FilterEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("filter").forGetter(FilterEntry::filter),
            BuiltInRegistries.ITEM.byNameCodec().optionalFieldOf("icon").forGetter(FilterEntry::icon)
    ).apply(i, FilterEntry::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, FilterEntry> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, FilterEntry::filter,
            ByteBufCodecs.optional(ByteBufCodecs.registry(Registries.ITEM)), FilterEntry::icon,
            FilterEntry::new);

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
        return Kind.ITEM;
    }

    /** The filter without its prefix: an item id, tag id, mod id or category id. */
    public String value() {
        return kind() == Kind.ITEM ? filter : filter.substring(1);
    }

    public boolean matches(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return switch (kind()) {
            case ITEM -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(filter);
            case TAG -> {
                TagKey<Item> tag = tagKey();
                yield tag != null && stack.is(tag);
            }
            case MOD -> BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals(value());
            case CATEGORY -> {
                ResourceLocation id = ResourceLocation.tryParse(value());
                Category category = id == null ? null : Categories.get(id);
                yield category != null && category.matches(stack);
            }
        };
    }

    @Nullable
    public TagKey<Item> tagKey() {
        ResourceLocation id = kind() == Kind.TAG ? ResourceLocation.tryParse(value()) : null;
        return id == null ? null : TagKey.create(Registries.ITEM, id);
    }

    /** What to draw for this entry. The GUI draws categories from the synced category list instead. */
    public ItemStack displayStack() {
        if (icon.isPresent()) {
            return new ItemStack(icon.get());
        }
        switch (kind()) {
            case ITEM -> {
                ResourceLocation id = ResourceLocation.tryParse(filter);
                Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
                return item == Items.AIR ? new ItemStack(Items.BARRIER) : new ItemStack(item);
            }
            case TAG -> {
                TagKey<Item> tag = tagKey();
                if (tag != null) {
                    var members = BuiltInRegistries.ITEM.getTag(tag);
                    if (members.isPresent() && members.get().size() > 0) {
                        return new ItemStack(members.get().get(0));
                    }
                }
                return new ItemStack(Items.NAME_TAG);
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
     * Parses what a player typed: {@code #tag}, {@code @mod}, {@code %category} or an item id
     * ({@code diamond} means {@code minecraft:diamond}). Returns null if it isn't valid.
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
            ResourceLocation id = ResourceLocation.tryParse(s.substring(1));
            return id == null ? null : new FilterEntry(prefix + id.toString(), Optional.empty());
        }
        ResourceLocation id = ResourceLocation.tryParse(s);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
            return null;
        }
        return ofItem(BuiltInRegistries.ITEM.get(id));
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
        List<String> options = cycleOptions(icon.get());
        int index = options.indexOf(filter);
        return new FilterEntry(options.get((index + 1) % options.size()), icon);
    }

    static List<String> cycleOptions(Item item) {
        ItemStack stack = new ItemStack(item);
        List<String> options = new ArrayList<>();
        options.add(BuiltInRegistries.ITEM.getKey(item).toString());
        stack.getTags().map(t -> "#" + t.location()).sorted().forEach(options::add);
        options.add("@" + BuiltInRegistries.ITEM.getKey(item).getNamespace());
        Categories.all().stream()
                .filter(c -> c.matches(stack))
                .sorted(Comparator.comparing(c -> c.id().toString()))
                .forEach(c -> options.add("%" + c.id()));
        return options;
    }
}
