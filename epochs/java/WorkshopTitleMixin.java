package net.kyaulabs.afterhours.mixin;

import com.mojang.realmsclient.gui.screens.RealmsNotificationsScreen;
import net.kyaulabs.afterhours.client.WorkshopMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
abstract class WorkshopTitleMixin extends Screen {
    @Shadow private SplashRenderer splash;
    @Unique private boolean afterhours$placeControls;

    protected WorkshopTitleMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("RETURN"))
    private void afterhours$init(CallbackInfo ci) {
        splash = null;
        afterhours$placeControls = true;
    }

    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/TitleScreen;extractPanorama(Lnet/minecraft/client/gui/GuiGraphicsExtractor;F)V"))
    private void afterhours$landscape(TitleScreen screen, GuiGraphicsExtractor g, float delta) {
        int center = WorkshopMenu.menuCenter(width);
        if (afterhours$placeControls) {
            // Mod Menu adds its widgets after vanilla init. Move their real mouse and keyboard targets together.
            for (var child : children()) {
                if (child instanceof AbstractWidget w && !(w instanceof PlainTextButton)
                        && w.getY() >= height / 4 && w.getY() < height - 10) {
                    w.setX(w.getX() + center - width / 2);
                }
            }
            afterhours$placeControls = false;
        }
        WorkshopMenu.foundry(g);
        g.fillGradient(0, height - 34, width, height, 0, 0xad0b1116);
    }

    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/LogoRenderer;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IF)V"))
    private void afterhours$heading(LogoRenderer renderer, GuiGraphicsExtractor g, int w, float alpha) {
        int center = WorkshopMenu.menuCenter(w), baseline = height / 4 + 48;
        WorkshopMenu.wordmark(g, center, baseline - 71, 225, ARGB.white(alpha));
        g.fill(center - 99, baseline - 9, center + 100, baseline - 8, ARGB.colorFromFloat(alpha * .6f, .8f, .62f, .34f));
    }

    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lcom/mojang/realmsclient/gui/screens/RealmsNotificationsScreen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"))
    private void afterhours$realms(RealmsNotificationsScreen realms, GuiGraphicsExtractor g, int x, int y, float delta) {
        int offset = WorkshopMenu.menuCenter(width) - width / 2;
        g.pose().pushMatrix();
        g.pose().translate(offset, 0);
        realms.extractRenderState(g, x - offset, y, delta);
        g.pose().popMatrix();
    }
}
