package com.lazystorage.playtest.mixin;

import net.minecraft.util.SpecialDates;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Screenshots must not depend on the day they are taken: from 24 to 26 December vanilla draws chests as presents,
 * which changed every approved picture with a chest in it. This covers placed chests; the chest items' models
 * (assets/minecraft/items) are replaced by their everyday ones.
 */
@Mixin(SpecialDates.class)
public abstract class SpecialDatesMixin {

    @Inject(method = "isExtendedChristmas", at = @At("HEAD"), cancellable = true)
    private static void lazystorage$neverChristmas(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }
}
