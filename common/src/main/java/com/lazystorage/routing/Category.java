package com.lazystorage.routing;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * A named group of items and item tags (SPEC.md 5.3), loaded from datapacks (see {@link Categories}).
 *
 * @param entries item and tag filters ({@code minecraft:bone}, {@code #c:ores})
 */
public record Category(ResourceLocation id, Component name, ItemStack icon, List<FilterEntry> entries) {

    /** What the client needs to show a category. The entries stay on the server. */
    public record Info(ResourceLocation id, Component name, ItemStack icon) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Info> STREAM_CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Info::id,
                ComponentSerialization.STREAM_CODEC, Info::name,
                ItemStack.STREAM_CODEC, Info::icon,
                Info::new);
        public static final StreamCodec<RegistryFriendlyByteBuf, List<Info>> LIST_STREAM_CODEC =
                STREAM_CODEC.apply(ByteBufCodecs.list());
    }

    public boolean matches(ItemStack stack) {
        for (FilterEntry entry : entries) {
            if (entry.matches(stack)) {
                return true;
            }
        }
        return false;
    }

    public Info info() {
        return new Info(id, name, icon);
    }
}
