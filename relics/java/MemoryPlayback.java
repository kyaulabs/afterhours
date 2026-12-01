package net.kyaulabs.relics.client;

import java.io.IOException;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.kyaulabs.relics.Echoes;
import net.kyaulabs.relics.MemoryCue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** Only the player who used the lens receives a session. No entity or camera option is replaced. */
public final class MemoryPlayback implements ClientModInitializer {
    record Session(MemoryCue cue, ClientLevel level, long start, MemoryCameraPath path, MemoryApproach approach) {
        double elapsed(float partial) { return level.getGameTime() - start + partial; }
        double time(float partial) { return elapsed(partial) - cue.approachTicks(); }
    }
    private static Session current;

    @Override public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(MemoryCue.TYPE, (cue, context) -> receive(context.client(), cue));
        ClientTickEvents.END_CLIENT_TICK.register(game -> active(game));
        LevelRenderEvents.COLLECT_SUBMITS.register(LiftApparitions::render);
    }

    private static void receive(Minecraft game, MemoryCue cue) {
        if (!cue.playing()) {
            if (current != null && current.cue.started() == cue.started() && current.cue.origin().equals(cue.origin())
                    && current.cue.memory().equals(cue.memory())) current = null;
            return;
        }
        current = null;
        if (game.level == null || game.player == null) return;
        try {
            var path = MemoryCameraPath.load(game, cue.memory());
            var approach = cue.approachTicks() > 0 ? MemoryApproach.compose(game, cue, path) : null;
            current = new Session(cue, game.level, game.level.getGameTime(), path, approach);
        } catch (IOException | RuntimeException failure) {
            System.getLogger("Echoes").log(System.Logger.Level.WARNING, "Could not load the camera for " + cue.memory(), failure);
        }
    }

    static Session active(Minecraft game) {
        if (current == null) return null;
        if (game.level != current.level || game.player == null || !game.player.isAlive()
                || current.time(0) >= current.cue.ticks()
                || !game.player.isHolding(Echoes.LENS) && current.elapsed(0) > 1) current = null;
        return current;
    }

    public static boolean isPlaying() { return active(Minecraft.getInstance()) != null; }

    public static MemoryCameraPath.Shot shot(float partial) {
        var session = active(Minecraft.getInstance());
        if (session == null) return null;
        if (session.time(partial) < 0 && session.approach != null)
            return session.approach.sample(Minecraft.getInstance(), session.elapsed(partial) / session.cue.approachTicks());
        return session.path.sample(session.cue, session.time(partial));
    }

    public static float avatarOpacity(AvatarRenderState avatar) {
        var game = Minecraft.getInstance();
        var session = active(game);
        if (session == null) return 1;
        float partial = game.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        var center = Vec3.atCenterOf(session.cue.origin());
        if (avatar.id != game.player.getId() && center.distanceToSqr(avatar.x, avatar.y, avatar.z) > 196) return 1;
        if (session.time(partial) >= 0) return 0;
        return (float)Math.clamp(-session.time(partial) / Math.min(32, session.cue.approachTicks()), 0, 1);
    }

    public static void overlay(GuiGraphicsExtractor graphics, float partial) {
        var game = Minecraft.getInstance();
        var session = active(game);
        if (session == null) return;
        double t = session.time(partial);
        // A short dissolve hides the last frame of clothing, equipment and name tags.
        if (session.approach != null && t > -12 && t < 12) {
            int alpha = (int)Math.round(255 * (1 - Math.abs(t) / 12.0));
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha << 24);
        }
        if (t < 0) return;
        var key = session.path.caption(t / session.cue.ticks());
        if (key == null) return;
        int center = graphics.guiWidth() / 2;
        var lines = game.font.split(Component.translatable(key), Math.min(320, graphics.guiWidth() - 24));
        int halfWidth = lines.stream().mapToInt(game.font::width).max().orElse(0) / 2 + 7;
        int bottom = graphics.guiHeight() - 18, y = bottom - lines.size() * game.font.lineHeight;
        graphics.fill(center - halfWidth, y - 4, center + halfWidth, bottom + 3, 0xC4181A1E);
        for (var line : lines) {
            graphics.centeredText(game.font, line, center, y, 0xFFF8F3E8);
            y += game.font.lineHeight;
        }
    }
}
