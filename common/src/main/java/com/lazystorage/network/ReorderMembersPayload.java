package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import com.lazystorage.storage.ControllerMenu;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * Client → server: the Chest Manager's new order for the storages of one role, after a drag (decision 62). The
 * server renumbers their priorities to match. Only works for storages linked to the controller the player has open.
 */
public record ReorderMembersPayload(List<BlockPos> order) implements CustomPacketPayload {

    public static final Type<ReorderMembersPayload> TYPE = new Type<>(LazyStorage.id("reorder_members"));
    public static final StreamCodec<ByteBuf, ReorderMembersPayload> STREAM_CODEC =
            BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(1000)).map(ReorderMembersPayload::new, ReorderMembersPayload::order);

    @Override
    public Type<ReorderMembersPayload> type() {
        return TYPE;
    }

    /** Runs on the server thread. */
    public static void handle(ReorderMembersPayload payload, ServerPlayer player) {
        if (player.containerMenu instanceof ControllerMenu menu && menu.stillValid(player) && !player.isSpectator()
                && menu.spendClientBudget(ControllerMenu.HEAVY_COST)) {
            menu.reorderMembers(payload.order());
        }
    }
}
