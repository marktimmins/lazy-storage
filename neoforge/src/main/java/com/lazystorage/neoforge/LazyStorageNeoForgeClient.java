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
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.chest.LazyChestMenu;
import com.lazystorage.storage.ControllerMenu;
import com.lazystorage.routing.StorageRulesMenu;

@EventBusSubscriber(modid = LazyStorage.MOD_ID, value = Dist.CLIENT)
public final class LazyStorageNeoForgeClient {

    private LazyStorageNeoForgeClient() {
    }

    /**
     * Screens, block entity renderers and item tint types are client registries since 26.4. A screen or renderer is
     * registered under its menu or block entity type's id.
     */
    @SubscribeEvent
    static void onRegister(RegisterEvent event) {
        event.register(ClientRegistries.MENU_SCREEN, helper -> {
            helper.register(LazyStorage.id("lazy_chest"), (MenuScreens.ScreenConstructor<LazyChestMenu, LazyChestScreen>) LazyChestScreen::new);
            helper.register(LazyStorage.id("storage_controller"), (MenuScreens.ScreenConstructor<ControllerMenu, ControllerScreen>) ControllerScreen::new);
            helper.register(LazyStorage.id("storage_rules"), (MenuScreens.ScreenConstructor<StorageRulesMenu, StorageRulesScreen>) StorageRulesScreen::new);
        });
        event.register(ClientRegistries.BLOCK_ENTITY_RENDERER, helper -> helper.register(LazyStorage.id("lazy_chest"),
                (BlockEntityRendererProvider<LazyChestBlockEntity, LazyChestRenderer.State>) LazyChestRenderer::new));
        event.register(ClientRegistries.ITEM_TINT_SOURCE_TYPE, helper -> {
            helper.register(LazyStorage.id("chest_color"), LazyStorageClient.ChestColorTint.MAP_CODEC);
            helper.register(LazyStorage.id("corner_tier"), LazyStorageClient.CornerTint.MAP_CODEC);
        });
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
    static void onBlockTints(RegisterColorHandlersEvent.BlockTintSources event) {
        event.register(LazyStorageClient.LAZY_CHEST_TINTS, ModRegistry.LAZY_CHEST);
    }
}
