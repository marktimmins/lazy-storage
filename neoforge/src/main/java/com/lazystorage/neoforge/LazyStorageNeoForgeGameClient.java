package com.lazystorage.neoforge;

import com.lazystorage.LazyStorage;
import com.lazystorage.client.LinkHighlights;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Client-side game-bus events (the mod-bus ones are in {@link LazyStorageNeoForgeClient}). */
@EventBusSubscriber(modid = LazyStorage.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class LazyStorageNeoForgeGameClient {

    private LazyStorageNeoForgeGameClient() {
    }

    /** Inside world rendering: camera-relative positions, view rotation already applied. */
    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            LinkHighlights.render(event.getCamera().getPosition());
        }
    }
}
