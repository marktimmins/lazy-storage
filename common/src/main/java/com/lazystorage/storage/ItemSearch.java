package com.lazystorage.storage;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * The terminal's search words (SPEC.md 4.1, decision 91). Every word must match:
 * <ul>
 *     <li>{@code word}: the item's name, or one of its enchantments (an enchanted book's stored ones too), so
 *     "mending" finds every Mending tool and book</li>
 *     <li>{@code @mod}: the mod id</li>
 *     <li>{@code #tag}: an item tag</li>
 *     <li>{@code $text}: anywhere in the tooltip (descriptions, lore, enchantments, attributes)</li>
 *     <li>{@code -word} (or {@code -@mod}, {@code -#tag}, {@code -$text}): must <i>not</i> match</li>
 * </ul>
 * No client code here, so GameTests can check it; the client passes the tooltip text in
 * ({@code client/TerminalSearch}). Enchantment text is cached per stack (identity), since the terminal re-filters on
 * every keystroke; {@link #clearCache} drops it when new contents arrive, so it never holds more than the stacks
 * on show (no size cap: a cap smaller than a big By Chest view would clear it on every keystroke).
 */
public final class ItemSearch {

    private static final Map<ItemStack, String> ENCHANTMENTS = new IdentityHashMap<>();

    private ItemSearch() {
    }

    /** Splits the (lower-case, trimmed) query into words; an empty query has none. */
    public static String[] terms(String query) {
        return query.isEmpty() ? new String[0] : query.split("\\s+");
    }

    /** @param tooltip the stack's tooltip text in lower case, only asked for by {@code $} words */
    public static boolean matchesAll(ItemStack stack, String[] terms, Function<ItemStack, String> tooltip) {
        for (String term : terms) {
            boolean negate = term.length() > 1 && term.startsWith("-");
            String word = negate ? term.substring(1) : term;
            if (negate && word.length() == 1 && "@#$".indexOf(word.charAt(0)) >= 0) {
                continue; // "-@" while typing "-@mod": no filter yet, rather than excluding everything
            }
            if (matches(stack, word, tooltip) == negate) {
                return false;
            }
        }
        return true;
    }

    public static void clearCache() {
        ENCHANTMENTS.clear();
    }

    private static boolean matches(ItemStack stack, String word, Function<ItemStack, String> tooltip) {
        if (word.startsWith("@")) {
            return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().contains(word.substring(1));
        }
        if (word.startsWith("#")) {
            String tag = word.substring(1);
            return stack.typeHolder().tags().anyMatch(t -> t.location().toString().contains(tag));
        }
        if (word.startsWith("$")) {
            return tooltip.apply(stack).contains(word.substring(1));
        }
        return stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(word)
                || enchantments(stack).contains(word);
    }

    /** Names (in the game's language) and ids of the stack's enchantments, applied or stored, lower case. */
    private static String enchantments(ItemStack stack) {
        String text = ENCHANTMENTS.get(stack);
        if (text == null) {
            StringBuilder names = new StringBuilder();
            for (var entry : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) {
                Holder<Enchantment> enchantment = entry.getKey();
                names.append(enchantment.value().description().getString()).append('\n');
                enchantment.unwrapKey().ifPresent(key -> names.append(key.identifier().getPath()).append('\n'));
            }
            text = names.toString().toLowerCase(Locale.ROOT);
            ENCHANTMENTS.put(stack, text);
        }
        return text;
    }
}
