package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Server → client: the selected controller and its linked chest positions, sent every half second while the player
 * holds a Linking Wand with a controller selected. The client outlines them (see
 * {@link com.lazystorage.client.LinkHighlights}) and stops when the updates stop.
 */
public record LinkHighlightPayload(BlockPos controller, List<BlockPos> links) implements CustomPacketPayload {

    public static final Type<LinkHighlightPayload> TYPE = new Type<>(LazyStorage.id("link_highlight"));
    public static final StreamCodec<ByteBuf, LinkHighlightPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, LinkHighlightPayload::controller,
            BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list()), LinkHighlightPayload::links,
            LinkHighlightPayload::new);

    @Override
    public Type<LinkHighlightPayload> type() {
        return TYPE;
    }
}
