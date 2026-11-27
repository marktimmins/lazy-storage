package com.lazystorage.neoforge;

import com.lazystorage.LazyStorage;
import com.lazystorage.network.RenameChestPayload;
import com.lazystorage.registry.ModRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(LazyStorage.MOD_ID)
public class LazyStorageNeoForge {

    public LazyStorageNeoForge(IEventBus modBus) {
        LazyStorage.init();
        modBus.addListener(LazyStorageNeoForge::onRegister);
        modBus.addListener(LazyStorageNeoForge::onRegisterCapabilities);
        modBus.addListener(LazyStorageNeoForge::onRegisterPayloads);
    }

    private static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(RenameChestPayload.TYPE, RenameChestPayload.STREAM_CODEC,
                (payload, context) -> RenameChestPayload.handle(payload, (ServerPlayer) context.player()));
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
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModRegistry.LAZY_CHEST_BE, (chest, side) -> new InvWrapper(chest));
    }
}
