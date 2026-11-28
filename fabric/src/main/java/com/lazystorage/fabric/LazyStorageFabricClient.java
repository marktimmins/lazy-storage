package com.lazystorage.fabric;

import com.lazystorage.client.ClientPayloadHandlers;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.renderer.RenderType;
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
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import com.lazystorage.network.NetworkMembersPayload;
import com.lazystorage.network.RulesStatePayload;
import com.lazystorage.client.StorageRulesScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

public class LazyStorageFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(LazyKeys.SORT);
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
        // Inside world rendering: camera-relative positions, view rotation already applied.
        WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> LinkHighlights.render(context.camera().getPosition()));
        BlockEntityRenderers.register(ModRegistry.LAZY_CHEST_BE, LazyChestRenderer::new);
        // The chest model's frame overlay has see-through pixels (NeoForge reads "render_type" from the model).
        BlockRenderLayerMap.INSTANCE.putBlock(ModRegistry.LAZY_CHEST, RenderType.cutout());
        ColorProviderRegistry.BLOCK.register(LazyStorageClient.LAZY_CHEST_BLOCK_COLOR, ModRegistry.LAZY_CHEST);
        ColorProviderRegistry.ITEM.register(LazyStorageClient.LAZY_CHEST_ITEM_COLOR, ModRegistry.LAZY_CHEST);
    }
}
