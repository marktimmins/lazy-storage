package com.lazystorage.fabric;

import com.lazystorage.LazyStorage;
import com.lazystorage.chest.LazyChestInteractions;
import com.lazystorage.network.ControllerActionPayload;
import com.lazystorage.network.LinkHighlightPayload;
import com.lazystorage.network.NetworkContentsPayload;
import com.lazystorage.network.RenameChestPayload;
import com.lazystorage.registry.ModRegistry;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.Registry;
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

        PayloadTypeRegistry.playC2S().register(RenameChestPayload.TYPE, RenameChestPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RenameChestPayload.TYPE, (payload, context) -> RenameChestPayload.handle(payload, context.player()));
        PayloadTypeRegistry.playC2S().register(ControllerActionPayload.TYPE, ControllerActionPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ControllerActionPayload.TYPE, (payload, context) -> ControllerActionPayload.handle(payload, context.player()));
        PayloadTypeRegistry.playS2C().register(NetworkContentsPayload.TYPE, NetworkContentsPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(LinkHighlightPayload.TYPE, LinkHighlightPayload.STREAM_CODEC);

        // Sneak + right-click applies items to Lazy Chests (vanilla never gives the block that click).
        UseBlockCallback.EVENT.register(LazyChestInteractions::onUseBlock);

        // Expose Lazy Chests to pipes and other mods via the Transfer API (SPEC.md 7.1).
        ItemStorage.SIDED.registerForBlockEntity((chest, side) -> InventoryStorage.of(chest, side), ModRegistry.LAZY_CHEST_BE);
    }
}
