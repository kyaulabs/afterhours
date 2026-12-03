package net.kyaulabs.relics.mixin;

import net.kyaulabs.relics.client.MemoryPlayback;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class MemoryCameraMixin {
    @Shadow private boolean detached;
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    // Align before Minecraft builds the culling frustum and camera matrices.
    @Inject(method = "alignWithEntity", at = @At("RETURN"))
    private void echoes$frame(float partial, CallbackInfo ci) {
        var shot = MemoryPlayback.shot(partial);
        if (shot == null) return;
        detached = true;
        var direction = shot.target().subtract(shot.eye());
        setPosition(shot.eye());
        setRotation((float)Math.toDegrees(Math.atan2(-direction.x, direction.z)),
                (float)-Math.toDegrees(Math.atan2(direction.y, direction.horizontalDistance())));
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void echoes$hideViewmodel(CameraRenderState state, DeltaTracker delta, CallbackInfo ci) {
        if (MemoryPlayback.isPlaying()) state.isFirstPerson = false;
    }
}
