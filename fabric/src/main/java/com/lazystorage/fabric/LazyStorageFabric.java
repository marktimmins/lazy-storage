package com.lazystorage.fabric;

import com.lazystorage.LazyStorage;
import com.lazystorage.registry.ModRegistry;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

public class LazyStorageFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        LazyStorage.init();
        ModRegistry.registerBlocks((id, block) -> Registry.register(BuiltInRegistries.BLOCK, id, block));
        ModRegistry.registerItems((id, item) -> Registry.register(BuiltInRegistries.ITEM, id, item));
        ModRegistry.registerCreativeTabs((id, tab) -> Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id, tab));
    }
}
