package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import com.lazystorage.storage.ControllerMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/**
 * Client → server: a click on the controller's item grid. {@code action} is one of the {@link ControllerMenu}
 * action constants; {@code prototype} is the clicked item type (empty when clicking an empty cell); {@code source}
 * is the storage clicked in the By Chest view (empty: the whole network).
 * Acts only on the player's currently open controller menu.
 */
public record ControllerActionPayload(int action, ItemStack prototype, Optional<BlockPos> source) implements CustomPacketPayload {

    public ControllerActionPayload(int action, ItemStack prototype) {
        this(action, prototype, Optional.empty());
    }

    public static final Type<ControllerActionPayload> TYPE = new Type<>(LazyStorage.id("controller_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ControllerActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ControllerActionPayload::action,
            ItemStack.OPTIONAL_STREAM_CODEC, ControllerActionPayload::prototype,
            ByteBufCodecs.optional(BlockPos.STREAM_CODEC), ControllerActionPayload::source,
            ControllerActionPayload::new);

    @Override
    public Type<ControllerActionPayload> type() {
        return TYPE;
    }

    /** Runs on the server thread. */
    public static void handle(ControllerActionPayload payload, ServerPlayer player) {
        if (player.containerMenu instanceof ControllerMenu menu && menu.stillValid(player) && !player.isSpectator()
                && menu.spendClientBudget(ControllerMenu.actionCost(payload.action()))) {
            menu.handleAction(payload.action(), payload.prototype().copyWithCount(1), payload.source().orElse(null));
        }
    }
}
