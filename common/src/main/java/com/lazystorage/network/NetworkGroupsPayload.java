package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import com.lazystorage.storage.NetworkEntry;
import com.lazystorage.storage.NetworkGroup;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Server → client: the sections of the terminal's By Category or By Chest view. Sent while one of those tabs is
 * open, whenever they change.
 * <p>
 * Items aren't sent again: each section lists positions in the contents the client already has
 * ({@link NetworkContentsPayload}, always sent first), with that section's count (decision 65). Sending full stacks
 * per section repeated every item once per category or chest and could pass the packet size limit.
 */
public record NetworkGroupsPayload(int containerId, List<Section> sections) implements CustomPacketPayload {

    /** A group on the wire: {@code indices} point into the client's contents list, {@code counts} go with them. */
    public record Section(String key, Component name, ItemStack icon, ItemStack badge, Optional<BlockPos> source,
                          int[] indices, long[] counts) {

        static final StreamCodec<RegistryFriendlyByteBuf, Section> STREAM_CODEC = StreamCodec.of(
                (buf, s) -> {
                    ByteBufCodecs.STRING_UTF8.encode(buf, s.key);
                    ComponentSerialization.STREAM_CODEC.encode(buf, s.name);
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, s.icon);
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, s.badge);
                    ByteBufCodecs.optional(BlockPos.STREAM_CODEC).encode(buf, s.source);
                    buf.writeVarInt(s.indices.length);
                    for (int i = 0; i < s.indices.length; i++) {
                        buf.writeVarInt(s.indices[i]);
                        buf.writeVarLong(s.counts[i]);
                    }
                },
                buf -> {
                    String key = ByteBufCodecs.STRING_UTF8.decode(buf);
                    Component name = ComponentSerialization.STREAM_CODEC.decode(buf);
                    ItemStack icon = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
                    ItemStack badge = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
                    Optional<BlockPos> source = ByteBufCodecs.optional(BlockPos.STREAM_CODEC).decode(buf);
                    int size = buf.readVarInt();
                    if (size < 0 || size > MAX_ENTRIES) {
                        throw new IllegalArgumentException("Section too large: " + size);
                    }
                    int[] indices = new int[size];
                    long[] counts = new long[size];
                    for (int i = 0; i < size; i++) {
                        indices[i] = buf.readVarInt();
                        counts[i] = buf.readVarLong();
                    }
                    return new Section(key, name, icon, badge, source, indices, counts);
                });

        /** Server: a group as positions in {@code index} (item type → position in the contents sent). */
        public static Section of(NetworkGroup group, Map<ItemStack, Integer> index) {
            int[] indices = new int[group.entries().size()];
            long[] counts = new long[indices.length];
            int n = 0;
            for (NetworkEntry entry : group.entries()) {
                Integer at = index.get(entry.prototype());
                if (at != null) {
                    indices[n] = at;
                    counts[n++] = entry.count();
                }
            }
            return new Section(group.key(), group.name(), group.icon(), group.badge(), group.source(),
                    java.util.Arrays.copyOf(indices, n), java.util.Arrays.copyOf(counts, n));
        }

        /** Client: back to a group, looking the items up in the contents it has. Unknown positions are skipped. */
        public NetworkGroup resolve(List<NetworkEntry> contents) {
            List<NetworkEntry> entries = new ArrayList<>(indices.length);
            for (int i = 0; i < indices.length; i++) {
                if (indices[i] >= 0 && indices[i] < contents.size()) {
                    entries.add(new NetworkEntry(contents.get(indices[i]).prototype(), counts[i]));
                }
            }
            return new NetworkGroup(key, name, icon, badge, source, entries);
        }
    }

    /** Most sections and entries a client accepts (guards against a broken or hostile server). */
    private static final int MAX_SECTIONS = 10_000;
    private static final int MAX_ENTRIES = 1_000_000;

    public static final Type<NetworkGroupsPayload> TYPE = new Type<>(LazyStorage.id("network_groups"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NetworkGroupsPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, NetworkGroupsPayload::containerId,
            Section.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_SECTIONS)), NetworkGroupsPayload::sections,
            NetworkGroupsPayload::new);

    @Override
    public Type<NetworkGroupsPayload> type() {
        return TYPE;
    }
}
