package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import com.lazystorage.routing.Category;
import com.lazystorage.routing.StorageRules;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Server → client: the state of an open rules editor ({@link com.lazystorage.routing.StorageRulesMenu}). Sent on open
 * and whenever something changes.
 *
 * @param label       the player-given name, if any
 * @param defaultName what the storage is called without a label
 * @param status      e.g. "Connected to Barrel" or "Linked to a network"
 * @param sortable    whether the storage is a Lazy Chest, which can sort itself (the auto-sort checkbox)
 * @param smelter     whether it's a Smelter connector (decision 84): fuel / collect checkboxes instead of the storage ones
 * @param categories  every loaded category, for the category picker and for drawing category filters
 * @param options     for each filter, what it can switch to ({@link com.lazystorage.routing.FilterEntry#options()}),
 *                    for the options popup
 * @param iconMode    a Lazy Chest's front icon mode ({@link com.lazystorage.chest.FrontIcon.Mode} ordinal), or -1 for
 *                    other storages and editors not opened from the chest (no icon slot, decision 96)
 * @param icon        what the chest's front shows
 * @param chestLook   the chest's colour and tier ({@link com.lazystorage.chest.FrontIcon#look}), to draw the slot like its front
 */
public record RulesStatePayload(int containerId, Optional<Component> label, Component defaultName, Component status,
                                StorageRules rules, boolean sortable, boolean smelter, List<Category.Info> categories,
                                List<List<String>> options, int iconMode, ItemStack icon, int chestLook) implements CustomPacketPayload {

    /** Most options sent per filter (a modded item can have very many tags). */
    public static final int MAX_OPTIONS = 256;

    public static final Type<RulesStatePayload> TYPE = new Type<>(LazyStorage.id("rules_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RulesStatePayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.containerId);
                ComponentSerialization.OPTIONAL_STREAM_CODEC.encode(buf, p.label);
                ComponentSerialization.STREAM_CODEC.encode(buf, p.defaultName);
                ComponentSerialization.STREAM_CODEC.encode(buf, p.status);
                StorageRules.STREAM_CODEC.encode(buf, p.rules);
                buf.writeBoolean(p.sortable);
                buf.writeBoolean(p.smelter);
                Category.Info.LIST_STREAM_CODEC.encode(buf, p.categories);
                buf.writeVarInt(p.options.size());
                for (List<String> list : p.options) {
                    int count = Math.min(list.size(), MAX_OPTIONS);
                    buf.writeVarInt(count);
                    for (int i = 0; i < count; i++) {
                        buf.writeUtf(list.get(i));
                    }
                }
                buf.writeVarInt(p.iconMode + 1);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.icon);
                buf.writeVarInt(p.chestLook);
            },
            buf -> new RulesStatePayload(buf.readVarInt(),
                    ComponentSerialization.OPTIONAL_STREAM_CODEC.decode(buf),
                    ComponentSerialization.STREAM_CODEC.decode(buf),
                    ComponentSerialization.STREAM_CODEC.decode(buf),
                    StorageRules.STREAM_CODEC.decode(buf),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    Category.Info.LIST_STREAM_CODEC.decode(buf),
                    readOptions(buf),
                    buf.readVarInt() - 1,
                    ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                    buf.readVarInt()));

    private static List<List<String>> readOptions(RegistryFriendlyByteBuf buf) {
        int filters = buf.readVarInt();
        List<List<String>> options = new ArrayList<>(Math.min(filters, 64));
        for (int f = 0; f < filters; f++) {
            int count = Math.min(buf.readVarInt(), MAX_OPTIONS);
            List<String> list = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                list.add(buf.readUtf());
            }
            options.add(list);
        }
        return options;
    }

    @Override
    public Type<RulesStatePayload> type() {
        return TYPE;
    }

    /** Equal apart from the categories' icons (item stacks have no equals), which only change on a datapack reload. */
    public boolean sameAs(RulesStatePayload other) {
        return label.equals(other.label) && defaultName.equals(other.defaultName) && status.equals(other.status)
                && rules.equals(other.rules) && sortable == other.sortable && smelter == other.smelter
                && options.equals(other.options)
                && iconMode == other.iconMode && ItemStack.matches(icon, other.icon) && chestLook == other.chestLook
                && categories.size() == other.categories.size()
                && categories.stream().map(Category.Info::id).toList()
                .equals(other.categories.stream().map(Category.Info::id).toList());
    }
}
