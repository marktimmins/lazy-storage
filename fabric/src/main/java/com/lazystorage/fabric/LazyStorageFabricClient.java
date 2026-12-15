package com.lazystorage.fabric;

import com.lazystorage.client.ClientPayloadHandlers;
import com.lazystorage.client.ControllerScreen;
import com.lazystorage.client.LazyChestRenderer;
import com.lazystorage.client.LazyChestScreen;
import com.lazystorage.client.LazyStorageClient;
import com.lazystorage.client.LinkHighlights;
import com.lazystorage.network.LinkHighlightPayload;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.network.NetworkContentsPayload;
import com.lazystorage.network.NetworkGroupsPayload;
import com.lazystorage.network.ServerConfigPayload;
import com.lazystorage.client.LazyKeys;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import com.lazystorage.network.NetworkMembersPayload;
import com.lazystorage.network.RulesStatePayload;
import com.lazystorage.client.StorageRulesScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.minecraft.client.color.item.ItemTintSources;
import com.lazystorage.LazyStorage;
import net.minecraft.client.gui.screens.MenuScreens;

public class LazyStorageFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        KeyMappingHelper.registerKeyMapping(LazyKeys.SORT);
        MenuScreens.register(ModRegistry.LAZY_CHEST_MENU, LazyChestScreen::new);
        MenuScreens.register(ModRegistry.CONTROLLER_MENU, ControllerScreen::new);
        MenuScreens.register(ModRegistry.STORAGE_RULES_MENU, StorageRulesScreen::new);
        ClientPlayNetworking.registerGlobalReceiver(ServerConfigPayload.TYPE,
                (payload, context) -> ClientPayloadHandlers.handleServerConfig(payload));
        ClientPlayNetworking.registerGlobalReceiver(NetworkGroupsPayload.TYPE,
                (payload, context) -> ClientPayloadHandlers.handleNetworkGroups(payload));
        ClientPlayNetworking.registerGlobalReceiver(NetworkMembersPayload.TYPE,
                (payload, context) -> ClientPayloadHandlers.handleNetworkMembers(payload));
        ClientPlayNetworking.registerGlobalReceiver(RulesStatePayload.TYPE,
                (payload, context) -> ClientPayloadHandlers.handleRulesState(payload));
        ClientPlayNetworking.registerGlobalReceiver(NetworkContentsPayload.TYPE,
                (payload, context) -> ClientPayloadHandlers.handleNetworkContents(payload));
        ClientPlayNetworking.registerGlobalReceiver(LinkHighlightPayload.TYPE,
                (payload, context) -> ClientPayloadHandlers.handleLinkHighlight(payload));
        // The link outlines are gizmos, added each client tick.
        ClientTickEvents.END_CLIENT_TICK.register(client -> LinkHighlights.tick());
        BlockEntityRendererRegistry.register(ModRegistry.LAZY_CHEST_BE, LazyChestRenderer::new);
        BlockColorRegistry.register(LazyStorageClient.LAZY_CHEST_TINTS, ModRegistry.LAZY_CHEST);
        ItemTintSources.ID_MAPPER.put(LazyStorage.id("chest_color"), LazyStorageClient.ChestColorTint.MAP_CODEC);
        ItemTintSources.ID_MAPPER.put(LazyStorage.id("corner_tier"), LazyStorageClient.CornerTint.MAP_CODEC);
    }
}
