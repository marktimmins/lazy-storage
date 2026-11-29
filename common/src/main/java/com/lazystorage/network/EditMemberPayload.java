package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import com.lazystorage.storage.ControllerMenu;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * Client → server: an action on one storage from the Chest Manager (open its rules editor, or sort it). Only works
 * for storages linked to the controller the player has open.
 */
public record EditMemberPayload(BlockPos pos, int action) implements CustomPacketPayload {

    public static final int EDIT = 0;
    public static final int SORT = 1;
    /** Smelters tab: switch a smelter on or off (decision 86). */
    public static final int TOGGLE_SMELTER = 2;

    public static final Type<EditMemberPayload> TYPE = new Type<>(LazyStorage.id("edit_member"));
    public static final StreamCodec<ByteBuf, EditMemberPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, EditMemberPayload::pos, ByteBufCodecs.VAR_INT, EditMemberPayload::action, EditMemberPayload::new);

    @Override
    public Type<EditMemberPayload> type() {
        return TYPE;
    }

    /** Runs on the server thread. */
    public static void handle(EditMemberPayload payload, ServerPlayer player) {
        if (player.containerMenu instanceof ControllerMenu menu && menu.stillValid(player) && !player.isSpectator()
                && menu.spendClientBudget(payload.action() == SORT ? ControllerMenu.HEAVY_COST : 1)) {
            if (payload.action() == SORT) {
                menu.sortMember(player, payload.pos());
            } else if (payload.action() == TOGGLE_SMELTER) {
                menu.toggleSmelter(payload.pos());
            } else {
                menu.editMember(player, payload.pos());
            }
        }
    }
}
