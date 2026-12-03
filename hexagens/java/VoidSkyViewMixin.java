package net.kyaulabs.hexagens.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostPass;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(PostPass.class)
abstract class VoidSkyViewMixin {
    @Unique private Matrix4f hexagens$inverseView;
    @Unique private Vector4f hexagens$phase;

    @Redirect(method = "lambda$addToFrame$1", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lcom/mojang/renderpearl/api/commands/RenderPass;setUniform(Ljava/lang/String;Lcom/mojang/renderpearl/api/buffers/GpuBuffer;)V"))
    private void hexagens$bindSkyCamera(RenderPass pass, String block, GpuBuffer value) {
        var game = Minecraft.getInstance();
        if (!"HexagensSkyView".equals(block) || game.level == null) {
            pass.setUniform(block, value);
            return;
        }
        if (hexagens$inverseView == null) {
            hexagens$inverseView = new Matrix4f();
            hexagens$phase = new Vector4f();
        }
        game.gameRenderer.mainCamera().getViewRotationProjectionMatrix(hexagens$inverseView).invert();
        float tick = game.level.getGameTime() % 4800 + game.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        hexagens$phase.set(tick * (float) (2 * Math.PI / 4800), 0, 0, 0);
        var view = RenderSystem.getDynamicUniforms().writeTransform(hexagens$inverseView, hexagens$phase);
        pass.setUniform(block, view);
    }
}
