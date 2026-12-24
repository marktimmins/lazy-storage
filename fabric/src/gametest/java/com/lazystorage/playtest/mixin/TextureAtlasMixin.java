package com.lazystorage.playtest.mixin;

import net.minecraft.client.renderer.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Animated textures (a furnace's fire) stand still in the wiki's pictures, or every run would catch another frame. The
 * first update still runs, because it draws the first frame.
 */
@Mixin(TextureAtlas.class)
public abstract class TextureAtlasMixin {

    @Unique
    private boolean lazystorage$drawn;

    @Inject(method = "upload", at = @At("HEAD"))
    private void lazystorage$newTextures(CallbackInfo ci) {
        lazystorage$drawn = false;
    }

    @Inject(method = "cycleAnimationFrames", at = @At("HEAD"), cancellable = true)
    private void lazystorage$standStill(CallbackInfo ci) {
        if (lazystorage$drawn && System.getProperty("lazystorage.docsPictures") != null) {
            ci.cancel();
        }
        lazystorage$drawn = true;
    }
}
