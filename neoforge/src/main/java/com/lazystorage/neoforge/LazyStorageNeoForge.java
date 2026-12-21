package com.lazystorage.neoforge;

import com.lazystorage.LazyStorage;
import com.lazystorage.chest.LazyChestInteractions;
import com.lazystorage.client.ClientPayloadHandlers;
import com.lazystorage.network.ControllerActionPayload;
import com.lazystorage.network.LinkHighlightPayload;
import com.lazystorage.network.NetworkContentsPayload;
import com.lazystorage.network.EditMemberPayload;
import com.lazystorage.network.ReorderMembersPayload;
import com.lazystorage.config.ServerConfig;
import com.lazystorage.network.NetworkGroupsPayload;
import com.lazystorage.network.ServerConfigPayload;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import com.lazystorage.network.NetworkMembersPayload;
import com.lazystorage.network.RulesActionPayload;
import com.lazystorage.network.RulesStatePayload;
import com.lazystorage.network.RenameChestPayload;
import com.lazystorage.registry.ModRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import com.lazystorage.routing.Categories;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(LazyStorage.MOD_ID)
public class LazyStorageNeoForge {

    public LazyStorageNeoForge(IEventBus modBus) {
        LazyStorage.init();
        modBus.addListener(LazyStorageNeoForge::onRegister);
        modBus.addListener(LazyStorageNeoForge::onRegisterCapabilities);
        modBus.addListener(LazyStorageNeoForge::onRegisterPayloads);
        NeoForgeGameTests.register(modBus);
        // Low priority: protection mods (claims) get to cancel the click first.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, LazyStorageNeoForge::onRightClickBlock);
        // Item categories from datapacks (SPEC.md 5.3).
        NeoForge.EVENT_BUS.addListener((AddServerReloadListenersEvent event) ->
                event.addListener(LazyStorage.id("categories"), new Categories.Loader()));
        // Server config (decision 59): read when a world or server starts, sent to players when they join.
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> {
            ServerConfig.loadActive();
            com.lazystorage.storage.RecipeIndex.setServer(event.getServer());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent event) ->
                com.lazystorage.storage.RecipeIndex.setServer(null));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            // (GameTest mock players have no channels.)
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player
                    && player.connection.hasChannel(ServerConfigPayload.TYPE)) {
                PacketDistributor.sendToPlayer(player, new ServerConfigPayload(ServerConfig.active()));
            }
        });
    }

    /** Sneak + right-click applies items to Lazy Chests (vanilla never gives the block that click). */
    private static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        InteractionResult result = LazyChestInteractions.onUseBlock(event.getEntity(), event.getLevel(), event.getHand(), event.getHitVec());
        if (result != InteractionResult.PASS) {
            event.setCanceled(true);
            event.setCancellationResult(result);
        }
    }

    private static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(RenameChestPayload.TYPE, RenameChestPayload.STREAM_CODEC,
                (payload, context) -> RenameChestPayload.handle(payload, (ServerPlayer) context.player()));
        registrar.playToServer(ControllerActionPayload.TYPE, ControllerActionPayload.STREAM_CODEC,
                (payload, context) -> ControllerActionPayload.handle(payload, (ServerPlayer) context.player()));
        registrar.playToServer(RulesActionPayload.TYPE, RulesActionPayload.STREAM_CODEC,
                (payload, context) -> RulesActionPayload.handle(payload, (ServerPlayer) context.player()));
        registrar.playToServer(ReorderMembersPayload.TYPE, ReorderMembersPayload.STREAM_CODEC,
                (payload, context) -> ReorderMembersPayload.handle(payload, (ServerPlayer) context.player()));
        registrar.playToServer(com.lazystorage.network.PlaceRecipePayload.TYPE, com.lazystorage.network.PlaceRecipePayload.STREAM_CODEC,
                (payload, context) -> com.lazystorage.network.PlaceRecipePayload.handle(payload, (ServerPlayer) context.player()));
        registrar.playToServer(EditMemberPayload.TYPE, EditMemberPayload.STREAM_CODEC,
                (payload, context) -> EditMemberPayload.handle(payload, (ServerPlayer) context.player()));
        // The handler only runs on clients; the client class is resolved lazily, so dedicated servers never load it.
        registrar.playToClient(NetworkContentsPayload.TYPE, NetworkContentsPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.handleNetworkContents(payload));
        registrar.playToClient(LinkHighlightPayload.TYPE, LinkHighlightPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.handleLinkHighlight(payload));
        registrar.playToClient(ServerConfigPayload.TYPE, ServerConfigPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.handleServerConfig(payload));
        registrar.playToClient(NetworkGroupsPayload.TYPE, NetworkGroupsPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.handleNetworkGroups(payload));
        registrar.playToClient(NetworkMembersPayload.TYPE, NetworkMembersPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.handleNetworkMembers(payload));
        registrar.playToClient(RulesStatePayload.TYPE, RulesStatePayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.handleRulesState(payload));
    }

    // RegisterEvent fires once per registry; NeoForge fires blocks and items before the others,
    // so ModRegistry's cross-references (block items, block entity types) are always resolved.
    private static void onRegister(RegisterEvent event) {
        event.register(Registries.DATA_COMPONENT_TYPE, helper -> ModRegistry.registerDataComponents(helper::register));
        event.register(Registries.BLOCK, helper -> ModRegistry.registerBlocks(helper::register));
        event.register(Registries.ITEM, helper -> ModRegistry.registerItems(helper::register));
        event.register(Registries.BLOCK_ENTITY_TYPE, helper -> ModRegistry.registerBlockEntities(helper::register));
        event.register(Registries.MENU, helper -> ModRegistry.registerMenus(helper::register));
        event.register(Registries.CREATIVE_MODE_TAB, helper -> ModRegistry.registerCreativeTabs(helper::register));
    }

    // Expose Lazy Chests to pipes and other mods via the item handler capability (SPEC.md 7.1).
    private static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Item.BLOCK, ModRegistry.LAZY_CHEST_BE, (chest, side) -> new LazyChestItemHandler(chest));
    }
}
