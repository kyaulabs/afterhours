package net.kyaulabs.afterhours.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(AbstractButton.class)
abstract class WorkshopButtonMixin {
    @Unique private static final WidgetSprites AFTERHOURS_BUTTONS = new WidgetSprites(
            Identifier.parse("afterhours_epochs:workshop/button"), Identifier.parse("afterhours_epochs:workshop/disabled"),
            Identifier.parse("afterhours_epochs:workshop/focused"));

    @Redirect(method = "extractDefaultSprite", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/WidgetSprites;get(ZZ)Lnet/minecraft/resources/Identifier;"))
    private Identifier afterhours$button(WidgetSprites original, boolean active, boolean focused) {
        var client = Minecraft.getInstance();
        var style = client.gui.screen() instanceof TitleScreen && !client.options.highContrast().get() ? AFTERHOURS_BUTTONS : original;
        return style.get(active, focused);
    }
}
