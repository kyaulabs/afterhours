package net.kyaulabs.hexagens.client;

import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.client.rendering.v1.hud.*;
import net.kyaulabs.hexagens.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class VoidAirHud {
    private static final Identifier BUBBLE = Identifier.withDefaultNamespace("hud/air");

    public static int color(int seconds) { return seconds <= 30 ? 0xffff5555 : 0xffffffff; }

    static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.AIR_BAR, Hexagens.id("void_air"), (graphics, delta) -> {
            var game = Minecraft.getInstance();
            var player = game.player;
            if (player == null || !player.isAlive() || !player.level().dimension().equals(Hexagens.VOID)) return;
            int seconds = ((AttachmentTarget) player).getAttachedOrElse(VoidAir.HUD_SECONDS, -1);
            if (seconds < 0) return;
            String time = "%d:%02d".formatted(seconds / 60, seconds % 60);
            // Outside the health/armor columns, including extra hearts and mount health.
            int x = graphics.guiWidth() / 2 - 95 - game.font.width(time);
            int y = graphics.guiHeight() - 39;
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BUBBLE, x - 11, y, 9, 9);
            graphics.text(game.font, time, x, y, color(seconds), true);
        });
    }
    private VoidAirHud() {}
}
