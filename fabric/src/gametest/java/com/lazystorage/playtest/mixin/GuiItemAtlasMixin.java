package com.lazystorage.playtest.mixin;

import net.minecraft.client.gui.render.GuiItemAtlas;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Item icons look the same every run. The game draws them on one big texture first, each wherever there is room, then
 * copies them to the screen. A shrunk copy (Jade's tool icon) reads that texture exactly between two pixels, and rounding
 * picked one depending on where the icon had landed. Reading a hundredth of a pixel up and to the left settles it.
 */
@Mixin(GuiItemAtlas.class)
public abstract class GuiItemAtlasMixin {

    @Shadow
    @Final
    private int textureSize;

    @Inject(method = "getOrUpdate", at = @At("RETURN"), cancellable = true)
    private void lazystorage$sameEveryRun(TrackingItemStackRenderState item, CallbackInfoReturnable<GuiItemAtlas.SlotView> cir) {
        GuiItemAtlas.SlotView slot = cir.getReturnValue();
        if (slot != null) {
            float nudge = 0.01F / textureSize; // v runs upwards
            cir.setReturnValue(new GuiItemAtlas.SlotView(slot.textureView(), slot.u0() - nudge, slot.v0() + nudge, slot.u1() - nudge, slot.v1() + nudge));
        }
    }
}
