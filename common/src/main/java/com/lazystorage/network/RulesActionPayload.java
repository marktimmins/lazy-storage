package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import com.lazystorage.routing.StorageRulesMenu;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * Client → server: an edit in the open rules editor. {@code action} is one of the {@link StorageRulesMenu} action
 * constants. Acts only on the player's currently open rules menu.
 */
public record RulesActionPayload(int action, int index, String text) implements CustomPacketPayload {

    public static final Type<RulesActionPayload> TYPE = new Type<>(LazyStorage.id("rules_action"));
    public static final StreamCodec<ByteBuf, RulesActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RulesActionPayload::action,
            ByteBufCodecs.VAR_INT, RulesActionPayload::index,
            ByteBufCodecs.stringUtf8(256), RulesActionPayload::text,
            RulesActionPayload::new);

    @Override
    public Type<RulesActionPayload> type() {
        return TYPE;
    }

    /** Runs on the server thread. */
    public static void handle(RulesActionPayload payload, ServerPlayer player) {
        if (player.containerMenu instanceof StorageRulesMenu menu && menu.stillValid(player) && !player.isSpectator()
                && menu.spendClientBudget()) {
            menu.handleAction(payload.action(), payload.index(), payload.text());
        }
    }
}
