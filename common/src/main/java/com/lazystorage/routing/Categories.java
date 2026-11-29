package com.lazystorage.routing;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.lazystorage.LazyStorage;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Server-side item categories, loaded from datapacks (SPEC.md 5.3). Each file in
 * {@code data/<namespace>/lazystorage/categories/} is one category:
 * <pre>
 * {
 *   "name": {"translate": "lazystorage.category.ores"},
 *   "icon": "minecraft:iron_ore",
 *   "values": ["#c:ores", "#c:raw_materials", "minecraft:ancient_debris"]
 * }
 * </pre>
 * {@code name} can be any text component. Values can also be computed ({@link Category#SPECIAL}, e.g.
 * {@code "$blasting"}), and an optional {@code "exclude"} list (same kinds of values) removes items again, e.g.
 * {@code "exclude": ["$unstackable"]}. Modpacks can add files, or override ours by using the same path.
 * Unknown tags or items never match anything. Each loader registers {@link Loader} as a server data reload
 * listener.
 */
public final class Categories {

    public static final String DIRECTORY = "lazystorage/categories";

    private record Definition(Optional<Component> name, Item icon, List<String> values, List<String> exclude) {
    }

    private static final Codec<Definition> DEFINITION_CODEC = RecordCodecBuilder.create(i -> i.group(
            ComponentSerialization.CODEC.optionalFieldOf("name").forGetter(Definition::name),
            BuiltInRegistries.ITEM.byNameCodec().optionalFieldOf("icon", Items.BOOKSHELF).forGetter(Definition::icon),
            Codec.STRING.listOf().optionalFieldOf("values", List.of()).forGetter(Definition::values),
            Codec.STRING.listOf().optionalFieldOf("exclude", List.of()).forGetter(Definition::exclude)
    ).apply(i, Definition::new));

    private static volatile Map<ResourceLocation, Category> categories = Map.of();

    private Categories() {
    }

    @Nullable
    public static Category get(ResourceLocation id) {
        return categories.get(id);
    }

    public static Collection<Category> all() {
        return categories.values();
    }

    public static List<Category.Info> infos() {
        List<Category.Info> infos = new ArrayList<>();
        for (Category category : categories.values()) {
            infos.add(category.info());
        }
        return infos;
    }

    /** Replaces the loaded categories. Used by the reload listener. */
    public static void set(Map<ResourceLocation, Category> loaded) {
        categories = new LinkedHashMap<>(loaded);
    }

    static Map<ResourceLocation, Category> parse(Map<ResourceLocation, JsonElement> files) {
        Map<ResourceLocation, Category> loaded = new LinkedHashMap<>();
        files.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(file -> {
            ResourceLocation id = file.getKey();
            DEFINITION_CODEC.parse(JsonOps.INSTANCE, file.getValue())
                    .resultOrPartial(error -> LazyStorage.LOG.warn("Bad Lazy Storage category {}: {}", id, error))
                    .ifPresent(def -> {
                        List<FilterEntry> entries = new ArrayList<>();
                        List<String> special = new ArrayList<>();
                        readValues(id, def.values(), entries, special);
                        List<FilterEntry> excluded = new ArrayList<>();
                        List<String> excludedSpecial = new ArrayList<>();
                        readValues(id, def.exclude(), excluded, excludedSpecial);
                        Component name = def.name().orElse(Component.literal(id.getPath()));
                        loaded.put(id, new Category(id, name, new ItemStack(def.icon()), List.copyOf(entries),
                                List.copyOf(special), List.copyOf(excluded), List.copyOf(excludedSpecial)));
                    });
        });
        return loaded;
    }

    private static void readValues(ResourceLocation id, List<String> values, List<FilterEntry> entries, List<String> special) {
        for (String value : values) {
            if (Category.SPECIAL.contains(value)) {
                special.add(value);
                continue;
            }
            FilterEntry entry = entryFor(value);
            if (entry != null) {
                entries.add(entry);
            } else {
                LazyStorage.LOG.warn("Lazy Storage category {}: ignoring bad value '{}'", id, value);
            }
        }
    }

    /** {@code #tag} or an item id. Items from mods that aren't installed are kept; they simply never match. */
    @Nullable
    private static FilterEntry entryFor(String value) {
        if (value.startsWith("#")) {
            return FilterEntry.parse(value);
        }
        ResourceLocation id = ResourceLocation.tryParse(value);
        return id == null ? null : new FilterEntry(id.toString(), Optional.empty());
    }

    /** Loads the category files on every datapack (re)load. */
    public static class Loader extends SimpleJsonResourceReloadListener {

        public static final ResourceLocation ID = LazyStorage.id("categories");

        public Loader() {
            super(new Gson(), DIRECTORY);
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resourceManager, ProfilerFiller profiler) {
            set(parse(files));
            LazyStorage.LOG.info("Loaded {} Lazy Storage categories", categories.size());
        }
    }
}
