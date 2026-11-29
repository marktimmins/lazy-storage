package com.lazystorage.routing;

import com.lazystorage.platform.Services;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * "Name from filters" (decision 57): a Filtered whitelist storage with the option on is named after its first filter
 * ("Diamond", "Ores &amp; Raw", "Diamond +2" with more filters), and a Lazy Chest's Auto front icon shows that filter's
 * item. Works on the server (categories are only loaded there); the results reach clients in block updates and the
 * menus' own payloads.
 */
public final class AutoName {

    private AutoName() {
    }

    /** The filter the name and icon come from, or null when the option is off or doesn't apply. */
    @Nullable
    private static FilterEntry source(StorageRules rules) {
        if (!rules.autoName() || rules.role() != StorageRole.FILTERED || rules.blacklist() || rules.filters().isEmpty()) {
            return null;
        }
        return rules.filters().get(0);
    }

    /** The name, or null when the option is off or doesn't apply (the storage then keeps its usual name). */
    @Nullable
    public static Component name(StorageRules rules) {
        FilterEntry first = source(rules);
        if (first == null) {
            return null;
        }
        Component name = entryName(first);
        int more = rules.filters().size() - 1;
        return more > 0 ? Component.translatable("lazystorage.auto_name.more", name, more) : name;
    }

    /** The first filter's item (empty when the option is off or doesn't apply). */
    public static ItemStack icon(StorageRules rules) {
        FilterEntry first = source(rules);
        if (first == null) {
            return ItemStack.EMPTY;
        }
        if (first.kind() == FilterEntry.Kind.CATEGORY) {
            Category category = category(first);
            if (category != null && !category.icon().isEmpty()) {
                return category.icon().copyWithCount(1);
            }
        }
        return first.displayStack();
    }

    /** "Diamond", "Ores" for {@code #c:ores}, "Create" for {@code @create}, a category's name. */
    public static Component entryName(FilterEntry entry) {
        return switch (entry.kind()) {
            case ITEM, EXACT -> entry.displayStack().getHoverName();
            case TAG -> {
                ResourceLocation id = ResourceLocation.tryParse(entry.value());
                if (id == null) {
                    yield Component.literal(entry.value());
                }
                // Loaders ship translations for the common tags (tag.item.c.ores); fall back to the path.
                String key = "tag.item." + id.getNamespace() + "." + id.getPath().replace('/', '.');
                yield Component.translatableWithFallback(key, pretty(id.getPath()));
            }
            case MOD -> Component.literal(Services.PLATFORM.modName(entry.value()).orElse(pretty(entry.value())));
            case TEXT -> Component.literal(entry.value());
            case CATEGORY -> {
                Category category = category(entry);
                yield category != null ? category.name() : Component.literal(pretty(entry.value()));
            }
        };
    }

    @Nullable
    private static Category category(FilterEntry entry) {
        ResourceLocation id = ResourceLocation.tryParse(entry.value());
        return id == null ? null : Categories.get(id);
    }

    /** "storage_blocks/iron" → "Iron", "lazystorage:ingots_gems" → "Ingots Gems". */
    static String pretty(String path) {
        String last = path.substring(Math.max(path.lastIndexOf('/'), path.lastIndexOf(':')) + 1);
        StringBuilder out = new StringBuilder();
        for (String word : last.split("[_.-]")) {
            if (!word.isEmpty()) {
                if (!out.isEmpty()) {
                    out.append(' ');
                }
                out.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
            }
        }
        return out.isEmpty() ? path : out.toString();
    }
}
