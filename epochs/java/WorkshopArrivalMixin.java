package net.kyaulabs.afterhours.mixin;

import java.util.concurrent.ThreadLocalRandom;
import net.kyaulabs.afterhours.client.WorkshopMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelLoadingScreen.class)
abstract class WorkshopArrivalMixin extends Screen {
    @Shadow private LevelLoadingScreen.Reason reason;
    @Unique private final int afterhours$note = ThreadLocalRandom.current().nextInt(4);

    protected WorkshopArrivalMixin(Component title) { super(title); }

    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void afterhours$arrival(GuiGraphicsExtractor g, int x, int y, float delta, CallbackInfo ci) {
        if (reason == LevelLoadingScreen.Reason.OTHER) {
            WorkshopMenu.loadingBackdrop(g);
            ci.cancel();
        }
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void afterhours$fieldNote(GuiGraphicsExtractor g, int x, int y, float delta, CallbackInfo ci) {
        int margin = Math.max(10, Math.min(24, width / 30));
        Component note = afterhours$note == 0
                ? Component.translatable("afterhours.menu.note.0", Component.keybind("key.afterhours_epochs.journal"))
                : Component.translatable("afterhours.menu.note." + afterhours$note);
        var lines = font.split(note, width - margin * 2 - 13);
        int top = height - margin - lines.size() * font.lineHeight - 5;
        g.fillGradient(0, top - 14, width, height, 0, 0xe8101920);
        g.fill(margin, top, margin + 2, top + lines.size() * font.lineHeight + 2, 0xffffbc54);
        int lineY = top + 1;
        for (var line : lines) {
            g.text(font, line, margin + 9, lineY, 0xffffeed5);
            lineY += font.lineHeight;
        }
    }
}
