package net.kyaulabs.afterhours.mixin;

import java.util.function.IntSupplier;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.kyaulabs.afterhours.client.WorkshopMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LoadingOverlay.class)
abstract class WorkshopReloadMixin {
    @Shadow private float currentProgress;

    @Inject(method = "registerTextures", at = @At("TAIL"))
    private static void afterhours$earlyArt(TextureManager textures, CallbackInfo ci) {
        WorkshopMenu.registerWordmark(textures);
    }

    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE", target = "Ljava/util/function/IntSupplier;getAsInt()I"))
    private int afterhours$ink(IntSupplier original) { return 0xff121c23; }

    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V"))
    private void afterhours$printer(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier logo, int x, int y,
            float u, float v, int w, int h, int sourceW, int sourceH, int textureW, int textureH, int tint) {
        int center = g.guiWidth() / 2, mid = g.guiHeight() / 2;
        if (v == 0) WorkshopMenu.wordmark(g, center, mid - 29, Math.min(256, g.guiWidth() - 32), tint);
        // Mojang's logo arrives as two adjacent halves and has its own blend pipeline.
        int half = 30;
        g.blit(pipeline, logo, v == 0 ? center - half : center, mid + 28, u, v,
                half, half / 2, sourceW, sourceH, textureW, textureH, tint);
    }

    @Inject(method = "extractProgressBar", at = @At("HEAD"), cancellable = true)
    private void afterhours$gauge(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, float fade, CallbackInfo ci) {
        int width = Math.min(224, g.guiWidth() - 48), x = (g.guiWidth() - width) / 2;
        int y = Math.max(g.guiHeight() / 2 + 51, y1);
        int rail = ARGB.color(Math.round(fade * 255), 0x50606a);
        int copper = ARGB.color(Math.round(fade * 255), 0xf6b44c);
        g.fill(x, y, x + width, y + 2, rail);
        for (int i = 0; i <= 8; i++) {
            int tick = x + i * (width - 1) / 8;
            g.fill(tick, y + 2, tick + 1, y + (i % 4 == 0 ? 7 : 4), rail);
        }
        g.fill(x, y, x + Math.round(width * currentProgress), y + 2, copper);
        ci.cancel();
    }
}
