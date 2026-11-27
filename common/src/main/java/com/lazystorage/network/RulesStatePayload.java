package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import com.lazystorage.routing.Category;
import com.lazystorage.routing.StorageRules;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;
import java.util.Optional;

/**
 * Server → client: the state of an open rules editor ({@link com.lazystorage.routing.StorageRulesMenu}). Sent on open
 * and whenever something changes.
 *
 * @param label       the player-given name, if any
 * @param defaultName what the storage is called without a label
 * @param status      e.g. "Connected to Barrel" or "Linked to a network"
 * @param categories  every loaded category, for the category picker and for drawing category filters
 */
public record RulesStatePayload(int containerId, Optional<Component> label, Component defaultName, Component status,
                                StorageRules rules, List<Category.Info> categories) implements CustomPacketPayload {

    public static final Type<RulesStatePayload> TYPE = new Type<>(LazyStorage.id("rules_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RulesStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RulesStatePayload::containerId,
            ComponentSerialization.OPTIONAL_STREAM_CODEC, RulesStatePayload::label,
            ComponentSerialization.STREAM_CODEC, RulesStatePayload::defaultName,
            ComponentSerialization.STREAM_CODEC, RulesStatePayload::status,
            StorageRules.STREAM_CODEC, RulesStatePayload::rules,
            Category.Info.LIST_STREAM_CODEC, RulesStatePayload::categories,
            RulesStatePayload::new);

    @Override
    public Type<RulesStatePayload> type() {
        return TYPE;
    }

    /** Equal apart from the categories' icons (item stacks have no equals), which only change on a datapack reload. */
    public boolean sameAs(RulesStatePayload other) {
        return label.equals(other.label) && defaultName.equals(other.defaultName) && status.equals(other.status)
                && rules.equals(other.rules) && categories.size() == other.categories.size()
                && categories.stream().map(Category.Info::id).toList()
                .equals(other.categories.stream().map(Category.Info::id).toList());
    }
}
