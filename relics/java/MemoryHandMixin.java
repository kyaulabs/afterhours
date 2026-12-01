package net.kyaulabs.relics.mixin;

import net.kyaulabs.relics.client.MemoryPlayback;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class MemoryHandMixin {
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void echoes$keepLensOutOfShot(CallbackInfo ci) {
        if (MemoryPlayback.isPlaying()) ci.cancel();
    }
}
