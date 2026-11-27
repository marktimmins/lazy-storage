package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import com.lazystorage.storage.NetworkEntry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Server → client: the full merged contents of the network behind an open controller menu.
 * Sent on open and whenever the contents change. (Delta updates can replace this if very large networks need it.)
 */
public record NetworkContentsPayload(int containerId, int chestCount, List<NetworkEntry> entries) implements CustomPacketPayload {

    public static final Type<NetworkContentsPayload> TYPE = new Type<>(LazyStorage.id("network_contents"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NetworkContentsPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, NetworkContentsPayload::containerId,
            ByteBufCodecs.VAR_INT, NetworkContentsPayload::chestCount,
            NetworkEntry.LIST_STREAM_CODEC, NetworkContentsPayload::entries,
            NetworkContentsPayload::new);

    @Override
    public Type<NetworkContentsPayload> type() {
        return TYPE;
    }
}
