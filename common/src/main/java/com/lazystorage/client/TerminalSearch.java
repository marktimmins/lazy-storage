package com.lazystorage.client;

import com.lazystorage.storage.ItemSearch;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;

/** {@link ItemSearch} on the client: supplies tooltip text for {@code $} words, cached per stack like the rest. */
final class TerminalSearch {

    private static final int CACHE_LIMIT = 8192;
    private static final Map<ItemStack, String> TOOLTIPS = new IdentityHashMap<>();

    private TerminalSearch() {
    }

    static String[] terms(String query) {
        return ItemSearch.terms(query);
    }

    static boolean matchesAll(ItemStack stack, String[] terms) {
        return ItemSearch.matchesAll(stack, terms, TerminalSearch::tooltip);
    }

    /** Forgets cached text (new contents arrived). */
    static void clearCache() {
        TOOLTIPS.clear();
        ItemSearch.clearCache();
    }

    /** The stack's tooltip as the player sees it (no advanced info), lower case. */
    private static String tooltip(ItemStack stack) {
        String text = TOOLTIPS.get(stack);
        if (text == null) {
            Minecraft minecraft = Minecraft.getInstance();
            StringBuilder lines = new StringBuilder();
            for (Component line : stack.getTooltipLines(Item.TooltipContext.of(minecraft.level), minecraft.player,
                    TooltipFlag.Default.NORMAL)) {
                lines.append(line.getString()).append('\n');
            }
            text = lines.toString().toLowerCase(Locale.ROOT);
            if (TOOLTIPS.size() >= CACHE_LIMIT) {
                TOOLTIPS.clear();
            }
            TOOLTIPS.put(stack, text);
        }
        return text;
    }
}
