package net.kyaulabs.relics.mixin;

import net.kyaulabs.relics.client.MemoryPlayback;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
abstract class MemoryAvatarTintMixin {
    @Shadow public abstract Identifier getTextureLocation(LivingEntityRenderState state);

    @Inject(method = "getModelTint", at = @At("RETURN"), cancellable = true)
    private void echoes$fade(LivingEntityRenderState state, CallbackInfoReturnable<Integer> result) {
        if (state instanceof AvatarRenderState avatar) {
            float alpha = MemoryPlayback.avatarOpacity(avatar);
            if (alpha >= 1) return;
            int color = result.getReturnValueI();
            result.setReturnValue((Math.round((color >>> 24) * alpha) << 24) | (color & 0xffffff));
        }
    }

    @Inject(method = "getRenderType", at = @At("RETURN"), cancellable = true)
    private void echoes$translucent(LivingEntityRenderState state, boolean visible, boolean translucent,
            boolean glowing, CallbackInfoReturnable<RenderType> result) {
        if (visible && result.getReturnValue() != null && state instanceof AvatarRenderState avatar
                && MemoryPlayback.avatarOpacity(avatar) < 1)
            result.setReturnValue(RenderTypes.entityTranslucentCull(getTextureLocation(state)));
    }
}
