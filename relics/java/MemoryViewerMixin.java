package net.kyaulabs.relics.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.kyaulabs.relics.client.MemoryPlayback;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Run before FirstPerson opens its per-avatar rendering state.
@Mixin(value = EntityRenderDispatcher.class, priority = 1100)
abstract class MemoryViewerMixin {
    @Inject(method = "extractEntity", at = @At("RETURN"))
    private void echoes$fadeShadow(net.minecraft.world.entity.Entity entity, float partial, CallbackInfoReturnable<EntityRenderState> result) {
        var state = result.getReturnValue();
        float alpha = MemoryPlayback.opacity(state);
        if (alpha >= 1) return;
        state.outlineColor = 0;
        state.shadowPieces.replaceAll(s -> new EntityRenderState.ShadowPiece(s.relativeX(), s.relativeY(),
                s.relativeZ(), s.shapeBelow(), s.alpha() * alpha));
    }

    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private void echoes$keepWitnessOutOfShot(EntityRenderState state, CameraRenderState camera, double x, double y,
            double z, PoseStack pose, SubmitNodeCollector collector, CallbackInfo ci) {
        if (MemoryPlayback.opacity(state) == 0) ci.cancel();
    }

    @Redirect(method = "submit", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
    private <S extends EntityRenderState> void echoes$fadeLayers(EntityRenderer<?, S> renderer, S state,
            PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        net.kyaulabs.relics.client.EntityFade.submit(renderer, state, pose, collector, camera);
    }
}
