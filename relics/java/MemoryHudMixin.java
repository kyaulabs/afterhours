package net.kyaulabs.relics.mixin;

import net.kyaulabs.relics.client.MemoryPlayback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Hud.class)
abstract class MemoryHudMixin {
    @Shadow private void extractOverlayMessage(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        throw new AssertionError();
    }

    @Inject(method = "isHidden", at = @At("HEAD"), cancellable = true)
    private void echoes$quietHud(CallbackInfoReturnable<Boolean> result) {
        if (MemoryPlayback.isPlaying()) result.setReturnValue(true);
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void echoes$keepCaption(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        if (MemoryPlayback.isPlaying()) {
            extractOverlayMessage(graphics, delta);
            ci.cancel();
        }
    }
}
