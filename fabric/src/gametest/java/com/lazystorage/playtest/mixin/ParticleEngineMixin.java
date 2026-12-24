package com.lazystorage.playtest.mixin;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No smoke or sparks in the wiki's pictures: they fly at random, so every run would change the picture. */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {

    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void lazystorage$noParticles(Particle particle, CallbackInfo ci) {
        if (System.getProperty("lazystorage.docsPictures") != null) {
            ci.cancel();
        }
    }
}
