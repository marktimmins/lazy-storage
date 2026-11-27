package com.lazystorage.fabric;

import com.lazystorage.client.LazyChestRenderer;
import com.lazystorage.client.LazyChestScreen;
import com.lazystorage.client.LazyStorageClient;
import com.lazystorage.registry.ModRegistry;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

public class LazyStorageFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        MenuScreens.register(ModRegistry.LAZY_CHEST_MENU, LazyChestScreen::new);
        BlockEntityRenderers.register(ModRegistry.LAZY_CHEST_BE, LazyChestRenderer::new);
        ColorProviderRegistry.BLOCK.register(LazyStorageClient.LAZY_CHEST_BLOCK_COLOR, ModRegistry.LAZY_CHEST);
        ColorProviderRegistry.ITEM.register(LazyStorageClient.LAZY_CHEST_ITEM_COLOR, ModRegistry.LAZY_CHEST);
    }
}
