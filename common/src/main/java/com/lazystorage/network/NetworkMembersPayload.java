package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import com.lazystorage.storage.MemberInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/** Server → client: every storage linked to the open controller, for the Chest Manager tab. Sent while that tab is open. */
public record NetworkMembersPayload(int containerId, List<MemberInfo> members) implements CustomPacketPayload {

    public static final Type<NetworkMembersPayload> TYPE = new Type<>(LazyStorage.id("network_members"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NetworkMembersPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, NetworkMembersPayload::containerId,
            MemberInfo.LIST_STREAM_CODEC, NetworkMembersPayload::members,
            NetworkMembersPayload::new);

    @Override
    public Type<NetworkMembersPayload> type() {
        return TYPE;
    }
}
