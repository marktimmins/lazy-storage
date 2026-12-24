package com.lazystorage.playtest.mixin;

import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Steady light in the wiki's pictures: vanilla's lamps and torches flicker at random, so every run would change the picture. */
@Mixin(LightmapRenderStateExtractor.class)
public abstract class LightmapMixin {

    @Shadow
    private float blockLightFlicker;

    @Inject(method = "tick", at = @At("TAIL"))
    private void lazystorage$noFlicker(CallbackInfo ci) {
        if (System.getProperty("lazystorage.docsPictures") != null) {
            this.blockLightFlicker = 0;
        }
    }
}
