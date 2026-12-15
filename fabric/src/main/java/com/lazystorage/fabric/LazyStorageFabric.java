package com.lazystorage.fabric;

import com.lazystorage.LazyStorage;
import com.lazystorage.chest.LazyChestInteractions;
import com.lazystorage.network.ControllerActionPayload;
import com.lazystorage.network.LinkHighlightPayload;
import com.lazystorage.network.NetworkContentsPayload;
import com.lazystorage.network.EditMemberPayload;
import com.lazystorage.network.ReorderMembersPayload;
import com.lazystorage.config.ServerConfig;
import com.lazystorage.network.NetworkGroupsPayload;
import com.lazystorage.network.ServerConfigPayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import com.lazystorage.network.NetworkMembersPayload;
import com.lazystorage.network.RulesActionPayload;
import com.lazystorage.network.RulesStatePayload;
import com.lazystorage.network.RenameChestPayload;
import com.lazystorage.registry.ModRegistry;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import com.lazystorage.routing.Categories;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.core.registries.BuiltInRegistries;

public class LazyStorageFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        LazyStorage.init();
        ModRegistry.registerDataComponents((id, type) -> Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id, type));
        ModRegistry.registerBlocks((id, block) -> Registry.register(BuiltInRegistries.BLOCK, id, block));
        ModRegistry.registerItems((id, item) -> Registry.register(BuiltInRegistries.ITEM, id, item));
        ModRegistry.registerBlockEntities((id, type) -> Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id, type));
        ModRegistry.registerMenus((id, type) -> Registry.register(BuiltInRegistries.MENU, id, type));
        ModRegistry.registerCreativeTabs((id, tab) -> Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id, tab));

        PayloadTypeRegistry.serverboundPlay().register(RenameChestPayload.TYPE, RenameChestPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RenameChestPayload.TYPE, (payload, context) -> RenameChestPayload.handle(payload, context.player()));
        PayloadTypeRegistry.serverboundPlay().register(ControllerActionPayload.TYPE, ControllerActionPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ControllerActionPayload.TYPE, (payload, context) -> ControllerActionPayload.handle(payload, context.player()));
        PayloadTypeRegistry.serverboundPlay().register(RulesActionPayload.TYPE, RulesActionPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RulesActionPayload.TYPE, (payload, context) -> RulesActionPayload.handle(payload, context.player()));
        PayloadTypeRegistry.serverboundPlay().register(ReorderMembersPayload.TYPE, ReorderMembersPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ReorderMembersPayload.TYPE, (payload, context) -> ReorderMembersPayload.handle(payload, context.player()));
        PayloadTypeRegistry.serverboundPlay().register(com.lazystorage.network.PlaceRecipePayload.TYPE, com.lazystorage.network.PlaceRecipePayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(com.lazystorage.network.PlaceRecipePayload.TYPE, (payload, context) -> com.lazystorage.network.PlaceRecipePayload.handle(payload, context.player()));
        PayloadTypeRegistry.serverboundPlay().register(EditMemberPayload.TYPE, EditMemberPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(EditMemberPayload.TYPE, (payload, context) -> EditMemberPayload.handle(payload, context.player()));
        PayloadTypeRegistry.clientboundPlay().register(NetworkContentsPayload.TYPE, NetworkContentsPayload.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(NetworkMembersPayload.TYPE, NetworkMembersPayload.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(NetworkGroupsPayload.TYPE, NetworkGroupsPayload.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ServerConfigPayload.TYPE, ServerConfigPayload.STREAM_CODEC);

        // Server config (decision 59): read when a world or server starts, sent to players when they join.
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            ServerConfig.loadActive();
            com.lazystorage.storage.RecipeIndex.setServer(server);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> com.lazystorage.storage.RecipeIndex.setServer(null));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (ServerPlayNetworking.canSend(handler.player, ServerConfigPayload.TYPE)) {
                ServerPlayNetworking.send(handler.player, new ServerConfigPayload(ServerConfig.active()));
            }
        });
        PayloadTypeRegistry.clientboundPlay().register(RulesStatePayload.TYPE, RulesStatePayload.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(LinkHighlightPayload.TYPE, LinkHighlightPayload.STREAM_CODEC);

        // Item categories from datapacks (SPEC.md 5.3).
        ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(Categories.Loader.ID, new Categories.Loader());

        // Sneak + right-click applies items to Lazy Chests (vanilla never gives the block that click).
        // Late phase: protection mods (claims) listen in the default phase and must get to refuse the click first.
        Identifier late = LazyStorage.id("late");
        UseBlockCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, late);
        UseBlockCallback.EVENT.register(late, LazyChestInteractions::onUseBlock);

        // Expose Lazy Chests to pipes and other mods via the Transfer API (SPEC.md 7.1).
        // Own wrapper, so counted stacks behave as on NeoForge (FabricLazyChestStorage).
        ItemStorage.SIDED.registerForBlockEntity((chest, side) -> new FabricLazyChestStorage(chest), ModRegistry.LAZY_CHEST_BE);
    }
}
