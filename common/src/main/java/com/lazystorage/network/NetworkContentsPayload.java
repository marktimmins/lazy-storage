package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import com.lazystorage.storage.NetworkEntry;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * Server → client: the merged contents of the network behind an open controller menu. Sent on open and whenever
 * the contents change, in one or more parts (decision 65): vanilla drops the connection for a custom packet over
 * 1 MiB, and a network of many item types with lots of data (books, filled shulker boxes) can pass that. The client
 * collects the parts from {@code first} to {@code last} and then shows them.
 */
public record NetworkContentsPayload(int containerId, int chestCount, List<NetworkEntry> entries, boolean first,
                                     boolean last) implements CustomPacketPayload {

    /** Encoded size a part aims to stay under, well below vanilla's 1 MiB limit. */
    private static final int PART_BYTES = 512 * 1024;
    private static final int MAX_ENTRIES = 100_000;

    public static final Type<NetworkContentsPayload> TYPE = new Type<>(LazyStorage.id("network_contents"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NetworkContentsPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, NetworkContentsPayload::containerId,
            ByteBufCodecs.VAR_INT, NetworkContentsPayload::chestCount,
            NetworkEntry.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_ENTRIES)), NetworkContentsPayload::entries,
            ByteBufCodecs.BOOL, NetworkContentsPayload::first,
            ByteBufCodecs.BOOL, NetworkContentsPayload::last,
            NetworkContentsPayload::new);

    /** Splits {@code entries} into parts that each stay under {@link #PART_BYTES} when encoded. Always at least one. */
    public static List<NetworkContentsPayload> parts(int containerId, int chestCount, List<NetworkEntry> entries,
                                                     RegistryAccess registries) {
        List<List<NetworkEntry>> chunks = new ArrayList<>();
        List<NetworkEntry> chunk = new ArrayList<>();
        int bytes = 0;
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
        try {
            for (NetworkEntry entry : entries) {
                buf.clear();
                NetworkEntry.STREAM_CODEC.encode(buf, entry);
                int size = buf.writerIndex();
                if (!chunk.isEmpty() && (bytes + size > PART_BYTES || chunk.size() >= MAX_ENTRIES)) {
                    chunks.add(chunk);
                    chunk = new ArrayList<>();
                    bytes = 0;
                }
                chunk.add(entry);
                bytes += size;
            }
        } finally {
            buf.release();
        }
        chunks.add(chunk);
        List<NetworkContentsPayload> parts = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            parts.add(new NetworkContentsPayload(containerId, chestCount, chunks.get(i), i == 0, i == chunks.size() - 1));
        }
        return parts;
    }

    @Override
    public Type<NetworkContentsPayload> type() {
        return TYPE;
    }
}
