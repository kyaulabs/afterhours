package net.kyaulabs.relics.mixin;

import net.kyaulabs.relics.client.MemoryPlayback;
import net.kyaulabs.relics.client.LensRim;
import net.minecraft.client.Minecraft;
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
    @Shadow private void extractSpyglassOverlay(GuiGraphicsExtractor graphics, float scale) { throw new AssertionError(); }

    @Inject(method = "isHidden", at = @At("HEAD"), cancellable = true)
    private void echoes$quietHud(CallbackInfoReturnable<Boolean> result) {
        if (MemoryPlayback.isPlaying() || LensRim.raised()) result.setReturnValue(true);
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void echoes$keepCaption(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        if (MemoryPlayback.isPlaying()) {
            MemoryPlayback.overlay(graphics, delta.getGameTimeDeltaPartialTick(false));
            ci.cancel();
        } else if (LensRim.raised()) {
            float ticks = Minecraft.getInstance().player.getTicksUsingItem(delta.getGameTimeDeltaPartialTick(false));
            float scale = 1.04f - .18f * (1 - Math.clamp(ticks / 8, 0, 1));
            scale = Math.min(scale, .83f * graphics.guiWidth() / Math.min(graphics.guiWidth(), graphics.guiHeight()));
            extractSpyglassOverlay(graphics, scale);
            LensRim.draw(graphics, scale);
            ci.cancel();
        }
    }
}
