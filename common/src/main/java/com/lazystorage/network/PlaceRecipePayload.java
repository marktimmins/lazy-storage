package com.lazystorage.network;

import com.lazystorage.LazyStorage;
import com.lazystorage.storage.ControllerMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.CraftingRecipe;

/**
 * Client → server: a recipe viewer's "+" button (JEI, REI) asks to lay a crafting recipe out in the open terminal's
 * grid, by recipe id. Since 1.21.2 the client no longer has the recipes themselves, and vanilla's place-recipe packet
 * only names recipe book entries, so viewers send the id. Unknown or non-crafting recipes are ignored.
 */
public record PlaceRecipePayload(Identifier recipe, boolean max) implements CustomPacketPayload {

    public static final Type<PlaceRecipePayload> TYPE = new Type<>(LazyStorage.id("place_recipe"));
    public static final StreamCodec<FriendlyByteBuf, PlaceRecipePayload> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, PlaceRecipePayload::recipe,
            ByteBufCodecs.BOOL, PlaceRecipePayload::max,
            PlaceRecipePayload::new);

    @Override
    public Type<PlaceRecipePayload> type() {
        return TYPE;
    }

    /** Runs on the server thread. */
    public static void handle(PlaceRecipePayload payload, ServerPlayer player) {
        if (!(player.containerMenu instanceof ControllerMenu menu) || !menu.stillValid(player) || player.isSpectator()) {
            return;
        }
        player.level().getServer().getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, payload.recipe()))
                .filter(holder -> holder.value() instanceof CraftingRecipe)
                .filter(holder -> !holder.value().placementInfo().isImpossibleToPlace())
                .ifPresent(holder -> {
                    var action = menu.handlePlacement(payload.max(), player.isCreative(), holder, player.level(),
                            player.getInventory());
                    // Like vanilla's recipe book: what's missing shows as a ghost recipe in the grid.
                    if (action == net.minecraft.world.inventory.RecipeBookMenu.PostPlaceAction.PLACE_GHOST_RECIPE
                            && !holder.value().display().isEmpty()) {
                        player.connection.send(new net.minecraft.network.protocol.game.ClientboundPlaceGhostRecipePacket(
                                menu.containerId, holder.value().display().getFirst()));
                    }
                });
    }
}
