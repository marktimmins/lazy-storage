package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import com.lazystorage.storage.ControllerMenu;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * Client → server: open the rules editor for a storage, from the Chest Manager. Only works for storages linked to
 * the controller the player has open.
 */
public record EditMemberPayload(BlockPos pos) implements CustomPacketPayload {

    public static final Type<EditMemberPayload> TYPE = new Type<>(LazyStorage.id("edit_member"));
    public static final StreamCodec<ByteBuf, EditMemberPayload> STREAM_CODEC =
            BlockPos.STREAM_CODEC.map(EditMemberPayload::new, EditMemberPayload::pos);

    @Override
    public Type<EditMemberPayload> type() {
        return TYPE;
    }

    /** Runs on the server thread. */
    public static void handle(EditMemberPayload payload, ServerPlayer player) {
        if (player.containerMenu instanceof ControllerMenu menu && menu.stillValid(player)) {
            menu.editMember(player, payload.pos());
        }
    }
}
