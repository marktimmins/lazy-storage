package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import com.lazystorage.storage.ControllerMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Client → server: a click on the controller's item grid. {@code action} is one of the {@link ControllerMenu}
 * action constants; {@code prototype} is the clicked item type (empty when clicking an empty cell).
 * Acts only on the player's currently open controller menu.
 */
public record ControllerActionPayload(int action, ItemStack prototype) implements CustomPacketPayload {

    public static final Type<ControllerActionPayload> TYPE = new Type<>(LazyStorage.id("controller_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ControllerActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ControllerActionPayload::action,
            ItemStack.OPTIONAL_STREAM_CODEC, ControllerActionPayload::prototype,
            ControllerActionPayload::new);

    @Override
    public Type<ControllerActionPayload> type() {
        return TYPE;
    }

    /** Runs on the server thread. */
    public static void handle(ControllerActionPayload payload, ServerPlayer player) {
        if (player.containerMenu instanceof ControllerMenu menu && menu.stillValid(player)) {
            menu.handleAction(payload.action(), payload.prototype().copyWithCount(1));
        }
    }
}
