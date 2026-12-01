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

/** Only the player who used the lens receives a session. No entity or camera option is replaced. */
public final class MemoryPlayback implements ClientModInitializer {
    record Session(MemoryCue cue, ClientLevel level, long start, MemoryCameraPath path) {
        double time(float partial) { return level.getGameTime() - start + partial; }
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
        if (game.level == null) return;
        try {
            var path = MemoryCameraPath.load(game, cue.memory());
            current = new Session(cue, game.level, game.level.getGameTime(), path);
        } catch (IOException | RuntimeException failure) {
            System.getLogger("Echoes").log(System.Logger.Level.WARNING, "Could not load the camera for " + cue.memory(), failure);
        }
    }

    static Session active(Minecraft game) {
        if (current == null) return null;
        if (game.level != current.level || game.player == null || !game.player.isAlive()
                || current.time(0) >= current.cue.ticks()
                || !game.player.isHolding(Echoes.LENS) && current.time(0) > 1) current = null;
        return current;
    }

    public static boolean isPlaying() { return active(Minecraft.getInstance()) != null; }

    public static MemoryCameraPath.Shot shot(float partial) {
        var session = active(Minecraft.getInstance());
        return session == null ? null : session.path.sample(session.cue, session.time(partial));
    }
}
