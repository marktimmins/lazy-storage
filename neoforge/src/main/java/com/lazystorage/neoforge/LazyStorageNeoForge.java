package com.lazystorage.neoforge;

import com.lazystorage.LazyStorage;
import com.lazystorage.registry.ModRegistry;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(LazyStorage.MOD_ID)
public class LazyStorageNeoForge {

    public LazyStorageNeoForge(IEventBus modBus) {
        LazyStorage.init();
        modBus.addListener(LazyStorageNeoForge::onRegister);
    }

    // RegisterEvent fires once per registry, blocks before items, so the common order is preserved.
    private static void onRegister(RegisterEvent event) {
        event.register(Registries.BLOCK, helper -> ModRegistry.registerBlocks(helper::register));
        event.register(Registries.ITEM, helper -> ModRegistry.registerItems(helper::register));
        event.register(Registries.CREATIVE_MODE_TAB, helper -> ModRegistry.registerCreativeTabs(helper::register));
    }
}
