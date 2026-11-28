package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import com.lazystorage.storage.NetworkGroup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Server → client: the sections of the terminal's By Category or By Chest view. Sent while one of those tabs is
 * open, whenever they change.
 */
public record NetworkGroupsPayload(int containerId, List<NetworkGroup> groups) implements CustomPacketPayload {

    public static final Type<NetworkGroupsPayload> TYPE = new Type<>(LazyStorage.id("network_groups"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NetworkGroupsPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, NetworkGroupsPayload::containerId,
            NetworkGroup.LIST_STREAM_CODEC, NetworkGroupsPayload::groups,
            NetworkGroupsPayload::new);

    @Override
    public Type<NetworkGroupsPayload> type() {
        return TYPE;
    }
}
