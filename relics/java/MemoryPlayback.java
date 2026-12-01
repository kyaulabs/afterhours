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
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.network.chat.Component;

/** Only the player who used the lens receives a session. No entity or camera option is replaced. */
public final class MemoryPlayback implements ClientModInitializer {
    record Session(MemoryCue cue, ClientLevel level, long start, MemoryCameraPath path, MemoryApproach approach, int slot) {
        double elapsed(float partial) { return level.getGameTime() - start + partial; }
        double time(float partial) { return elapsed(partial) - cue.approachTicks(); }
    }
    private static Session current;

    @Override public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(MemoryCue.TYPE, (cue, context) -> receive(context.client(), cue));
        ClientPlayNetworking.registerGlobalReceiver(net.kyaulabs.relics.FieldNotes.Pages.TYPE,
                (pages, context) -> FieldBook.open(context.client(), pages));
        ClientTickEvents.END_CLIENT_TICK.register(game -> {
            var session = active(game);
            if (session == null || session.time(0) < 0) return;
            var subject = session.path.subject(session.time(0) / session.cue.ticks());
            if (subject != null && subject != lastSound) {
                lastSound = subject;
                var pos = session.cue.world(subject.start());
                var sound = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getValue(subject.sound());
                if (sound != null) session.level.playLocalSound(pos.x, pos.y, pos.z, sound,
                        net.minecraft.sounds.SoundSource.BLOCKS, .65f, 1, false);
            }
        });
        LevelRenderEvents.COLLECT_SUBMITS.register(LiftApparitions::render);
    }

    private static void receive(Minecraft game, MemoryCue cue) {
        if (!cue.playing()) {
            if (current != null && current.cue.started() == cue.started() && current.cue.origin().equals(cue.origin())
                    && current.cue.memory().equals(cue.memory())) current = null;
            return;
        }
        current = null;
        lastSound = null;
        if (game.level == null || game.player == null) return;
        try {
            var path = MemoryCameraPath.load(game, cue.memory()).fitToSite(game, cue);
            var approach = cue.approachTicks() > 0 ? MemoryApproach.compose(game, cue, path) : null;
            current = new Session(cue, game.level, game.level.getGameTime(), path, approach, game.player.getInventory().getSelectedSlot());
        } catch (IOException | RuntimeException failure) {
            System.getLogger("Echoes").log(System.Logger.Level.WARNING, "Could not load the camera for " + cue.memory(), failure);
        }
    }

    static Session active(Minecraft game) {
        if (current == null) return null;
        if (game.player != null && current.level == game.level && game.player.getInventory().getSelectedSlot() != current.slot) {
            dismiss();
            return null;
        }
        if (game.level != current.level || game.player == null || !game.player.isAlive()
                || current.time(0) >= current.cue.ticks()
                || !game.player.isHolding(Echoes.LENS) && current.elapsed(0) > 1) current = null;
        return current;
    }

    public static boolean isPlaying() { return active(Minecraft.getInstance()) != null; }
    private static MemoryCameraPath.Apparition lastSound;

    public static void dismiss() {
        if (current == null) return;
        var cue = current.cue;
        current = null;
        ClientPlayNetworking.send(new MemoryCue.Dismiss(cue.started()));
    }

    public static MemoryCameraPath.Shot shot(float partial) {
        var session = active(Minecraft.getInstance());
        if (session == null) return null;
        if (session.time(partial) < 0 && session.approach != null)
            return session.approach.sample(Minecraft.getInstance(), session.elapsed(partial) / session.cue.approachTicks());
        var frame = session.path.sample(session.cue, session.time(partial));
        if (net.kyaulabs.relics.FieldNotes.LIFT.equals(session.cue.memory().getPath())) return frame;
        return new MemoryCameraPath.Shot(MemoryApproach.visibleEye(Minecraft.getInstance(), frame.target(), frame.eye()), frame.target());
    }

    public static float opacity(EntityRenderState entity) {
        if (current == null || !(entity instanceof net.minecraft.client.renderer.entity.state.LivingEntityRenderState)
                && (entity.entityType == null || !DefaultAttributes.hasSupplier(entity.entityType))) return 1;
        var game = Minecraft.getInstance();
        var session = active(game);
        if (session == null) return 1;
        float partial = game.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double time = session.time(partial);
        if (time >= 0) return 0;
        double x = Math.clamp(-time / Math.min(80, session.cue.approachTicks()), 0, 1);
        return (float)(x * x * (3 - 2 * x));
    }

    public static void overlay(GuiGraphicsExtractor graphics, float partial) {
        var game = Minecraft.getInstance();
        var session = active(game);
        if (session == null) return;
        double t = session.time(partial);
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
