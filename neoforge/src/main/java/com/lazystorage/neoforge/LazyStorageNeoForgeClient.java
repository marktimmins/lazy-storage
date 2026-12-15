package com.lazystorage.neoforge;

import com.lazystorage.LazyStorage;
import com.lazystorage.client.ControllerScreen;
import com.lazystorage.client.LazyConfigScreen;
import com.lazystorage.client.LazyKeys;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import com.lazystorage.client.StorageRulesScreen;
import com.lazystorage.client.LazyChestRenderer;
import com.lazystorage.client.LazyChestScreen;
import com.lazystorage.client.LazyStorageClient;
import com.lazystorage.registry.ModRegistry;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = LazyStorage.MOD_ID, value = Dist.CLIENT)
public final class LazyStorageNeoForgeClient {

    private LazyStorageNeoForgeClient() {
    }

    @SubscribeEvent
    static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(ModRegistry.LAZY_CHEST_MENU, LazyChestScreen::new);
        event.register(ModRegistry.CONTROLLER_MENU, ControllerScreen::new);
        event.register(ModRegistry.STORAGE_RULES_MENU, StorageRulesScreen::new);
    }

    /** The Config button in the mods list opens the mod's settings screen. */
    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        ModList.get().getModContainerById(LazyStorage.MOD_ID).ifPresent(container -> container.registerExtensionPoint(
                IConfigScreenFactory.class, (mod, parent) -> new LazyConfigScreen(parent)));
    }

    @SubscribeEvent
    static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        event.registerCategory(LazyKeys.CATEGORY);
        event.register(LazyKeys.SORT);
    }

    @SubscribeEvent
    static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModRegistry.LAZY_CHEST_BE, LazyChestRenderer::new);
    }

    @SubscribeEvent
    static void onBlockTints(RegisterColorHandlersEvent.BlockTintSources event) {
        event.register(LazyStorageClient.LAZY_CHEST_TINTS, ModRegistry.LAZY_CHEST);
    }

    @SubscribeEvent
    static void onItemTints(RegisterColorHandlersEvent.ItemTintSources event) {
        event.register(LazyStorage.id("chest_color"), LazyStorageClient.ChestColorTint.MAP_CODEC);
        event.register(LazyStorage.id("corner_tier"), LazyStorageClient.CornerTint.MAP_CODEC);
    }
}
