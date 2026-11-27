package com.lazystorage.fabric;

import com.lazystorage.client.ClientPayloadHandlers;
import com.lazystorage.client.ControllerScreen;
import com.lazystorage.client.LazyChestRenderer;
import com.lazystorage.client.LazyChestScreen;
import com.lazystorage.client.LazyStorageClient;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.network.NetworkContentsPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

public class LazyStorageFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        MenuScreens.register(ModRegistry.LAZY_CHEST_MENU, LazyChestScreen::new);
        MenuScreens.register(ModRegistry.CONTROLLER_MENU, ControllerScreen::new);
        ClientPlayNetworking.registerGlobalReceiver(NetworkContentsPayload.TYPE,
                (payload, context) -> ClientPayloadHandlers.handleNetworkContents(payload));
        BlockEntityRenderers.register(ModRegistry.LAZY_CHEST_BE, LazyChestRenderer::new);
        ColorProviderRegistry.BLOCK.register(LazyStorageClient.LAZY_CHEST_BLOCK_COLOR, ModRegistry.LAZY_CHEST);
        ColorProviderRegistry.ITEM.register(LazyStorageClient.LAZY_CHEST_ITEM_COLOR, ModRegistry.LAZY_CHEST);
    }
}
