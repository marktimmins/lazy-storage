package com.lazystorage.neoforge;

import com.lazystorage.LazyStorage;
import com.lazystorage.client.LinkHighlights;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Client-side game-bus events (the mod-bus ones are in {@link LazyStorageNeoForgeClient}). */
@EventBusSubscriber(modid = LazyStorage.MOD_ID, value = Dist.CLIENT)
public final class LazyStorageNeoForgeGameClient {

    private LazyStorageNeoForgeGameClient() {
    }

    /** The link outlines are gizmos, added each client tick. */
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        LinkHighlights.tick();
    }
}
