package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import com.lazystorage.config.ServerConfig;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server → client, on join: the server's {@link ServerConfig} values, for tooltips and menus. */
public record ServerConfigPayload(ServerConfig.Values values) implements CustomPacketPayload {

    public static final Type<ServerConfigPayload> TYPE = new Type<>(LazyStorage.id("server_config"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerConfigPayload> STREAM_CODEC =
            ServerConfig.STREAM_CODEC.<RegistryFriendlyByteBuf>cast().map(ServerConfigPayload::new, ServerConfigPayload::values);

    @Override
    public Type<ServerConfigPayload> type() {
        return TYPE;
    }
}
