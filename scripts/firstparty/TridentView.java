package net.kyaulabs.hexagens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import static net.kyaulabs.hexagens.SessionProbe.*;

final class TridentView {
    private static int settle;

    static void tick(Minecraft game, String name) {
        if (!has("trident-preview") || !game.level.dimension().equals(Hexagens.VOID) || has("trident-view-" + name)) return;
        var player = game.player;
        var projectiles = game.level.getEntitiesOfClass(ThrownTrident.class, player.getBoundingBox().inflate(14));
        if (projectiles.size() < 2 || game.gui.screen() != null) return;
        check(projectiles.stream().filter(InfinityTrident::isInfinity).count() == 1, "Custom projectile model also replaced vanilla");
        var aim = TridentTrial.PREVIEW.add(-.75, -.7, 0).subtract(player.getEyePosition());
        player.setYRot((float) Math.toDegrees(Math.atan2(-aim.x, aim.z)));
        player.setXRot((float) -Math.toDegrees(Math.atan2(aim.y, Math.hypot(aim.x, aim.z))));
        game.options.fov().set(38);
        game.gui.toastManager().clear();
        game.gui.hud.getChat().clearMessages(false);
        if (++settle == 14 && name.equals("HexTester")) {
            check(player.getMainHandItem().is(Hexagens.TRIDENT) && player.getMainHandItem().isBarVisible(), "Owner did not receive trident and energy bar");
            Screenshot.grab(game.gameDirectory, "trident-held.png", game.gameRenderer.mainRenderTarget(), 1, ignored -> {});
        }
        if (settle == 20 && !game.gui.hud.isHidden()) game.gui.hud.toggle();
        if (settle == 27) {
            Screenshot.grab(game.gameDirectory, "trident-comparison.png", game.gameRenderer.mainRenderTarget(), 1, ignored -> mark("trident-view-" + name));
            System.out.println("AFTERHOURS_TRIDENT_VIEW " + name + " tracked the custom projectile");
        }
    }
}
