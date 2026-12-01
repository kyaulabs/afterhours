package net.kyaulabs.afterhours.mixin;

import net.kyaulabs.afterhours.client.WorkshopMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GenericMessageScreen.class)
abstract class WorkshopMessageMixin {
    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void afterhours$preparing(GuiGraphicsExtractor g, int x, int y, float delta, CallbackInfo ci) {
        WorkshopMenu.loadingBackdrop(g);
        ci.cancel();
    }
}
