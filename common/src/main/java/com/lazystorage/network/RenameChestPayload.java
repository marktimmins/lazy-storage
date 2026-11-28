package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import com.lazystorage.chest.LazyChestMenu;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * Client → server: rename the Lazy Chest the player has open. An empty name clears the label.
 * Acts only on the player's currently open menu, so a client can't rename chests it isn't looking at.
 */
public record RenameChestPayload(String name) implements CustomPacketPayload {

    /** Same limit as the anvil. */
    public static final int MAX_LENGTH = 50;

    public static final Type<RenameChestPayload> TYPE = new Type<>(LazyStorage.id("rename_chest"));
    public static final StreamCodec<ByteBuf, RenameChestPayload> STREAM_CODEC =
            ByteBufCodecs.stringUtf8(MAX_LENGTH * 4).map(RenameChestPayload::new, RenameChestPayload::name);

    @Override
    public Type<RenameChestPayload> type() {
        return TYPE;
    }

    /** Runs on the server thread. */
    public static void handle(RenameChestPayload payload, ServerPlayer player) {
        if (player.containerMenu instanceof LazyChestMenu menu && menu.stillValid(player) && !player.isSpectator()) {
            menu.rename(payload.name());
        }
    }
}
