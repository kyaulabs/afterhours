package net.kyaulabs.relics.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.kyaulabs.relics.client.MemoryPlayback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Run before FirstPerson opens its per-avatar rendering state.
@Mixin(value = EntityRenderDispatcher.class, priority = 1100)
abstract class MemoryViewerMixin {
    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private void echoes$keepWitnessOutOfShot(EntityRenderState state, CameraRenderState camera, double x, double y,
            double z, PoseStack pose, SubmitNodeCollector collector, CallbackInfo ci) {
        if (state instanceof AvatarRenderState avatar && MemoryPlayback.isPlaying()) {
            var player = Minecraft.getInstance().player;
            if (player != null && avatar.id == player.getId()) ci.cancel();
        }
    }
}
