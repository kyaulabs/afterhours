import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.kyaulabs.relics.client.MemoryPlayback;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;

/** Observe actual client camera frames, including lens cancellation and recovery. */
final class CinemaProbe {
    // Pass --jvm-arg=-Dafterhours.qa.cancelMemory=true when testing interruption separately.
    static final boolean CHECK_CANCEL = Boolean.getBoolean("afterhours.qa.cancelMemory");
    private int sessions, ticks, settle;
    private boolean playing, finished, checkedTrack;
    private Vec3 playerStart, firstEye;
    private CameraType perspective;

    static void register() {
        var probe = new CinemaProbe();
        ClientTickEvents.END_CLIENT_TICK.register(game -> {
            try { probe.check(game); }
            catch (RuntimeException failure) { failure.printStackTrace(); game.stop(); }
        });
    }

    private void check(Minecraft game) {
        if (finished || game.player == null) return;
        if (!checkedTrack) {
            checkTrack(game);
            checkedTrack = true;
        }
        var camera = game.gameRenderer.mainCamera();
        if (MemoryPlayback.isPlaying()) {
            if (!playing) {
                playing = true;
                sessions++;
                ticks = 0;
                playerStart = game.player.position();
                perspective = game.options.getCameraType();
            }
            ticks++;
            if (ticks == 6) firstEye = camera.position();
            if (ticks > 6 && (game.getCameraEntity() != game.player || game.options.getCameraType() != perspective
                    || game.player.position().distanceToSqr(playerStart) > .1))
                throw new IllegalStateException("Cinematic changed the player or their perspective");
            if (sessions == (CHECK_CANCEL ? 2 : 1)) {
                if (ticks == 13) capture(game, "worker");
                if (ticks == 40) {
                    if (firstEye.distanceToSqr(camera.position()) < .20) throw new IllegalStateException("Camera failed to travel");
                    capture(game, "cargo");
                }
                if (ticks == 66) capture(game, "return");
            }
        } else if (playing) {
            if (++settle < 3) return; // Wait until a normal render has replaced the final cinematic frame.
            if (game.options.getCameraType() != perspective || game.getCameraEntity() != game.player)
                throw new IllegalStateException("Cinematic did not restore the player's view");
            if (perspective.isFirstPerson() && camera.position().distanceToSqr(game.player.getEyePosition()) > .15)
                throw new IllegalStateException("First-person camera did not return to the player");
            if (CHECK_CANCEL && sessions == 1 && ticks >= 35) throw new IllegalStateException("Putting the lens away failed to cancel the memory");
            if (sessions == (CHECK_CANCEL ? 2 : 1)) {
                if (ticks < 66) throw new IllegalStateException("Memory ended before the return shot");
                System.out.println("AFTERHOURS_CINEMA_OK");
                finished = true;
            }
            playing = false;
            settle = 0;
        }
    }

    private static void checkTrack(Minecraft game) {
        var id = net.minecraft.resources.Identifier.parse("afterhours_local_qa:test_track");
        var anchor = new net.minecraft.core.BlockPos(12, 24, -6);
        var center = Vec3.atCenterOf(anchor);
        try {
            var path = net.kyaulabs.relics.client.MemoryCameraPath.load(game, id);
            var east = new net.kyaulabs.relics.MemoryCue(id, anchor, net.minecraft.core.Direction.EAST, 0, 60, true);
            var north = new net.kyaulabs.relics.MemoryCue(id, anchor, net.minecraft.core.Direction.NORTH, 0, 100, true);
            if (!path.sample(east, 29).eye().equals(center.add(2, 1, 0))
                    || !path.sample(east, 30).eye().equals(center.add(0, 2, 3))
                    || !path.sample(north, 75).eye().equals(center.add(1, 2, 0))
                    || !path.sample(north, 100).target().equals(center))
                throw new IllegalStateException("Alternate track did not honor its cut, duration or orientation");
        } catch (java.io.IOException failure) { throw new IllegalStateException("Cannot open the test memory", failure); }
    }

    private static void capture(Minecraft game, String scene) {
        Screenshot.grab(game.gameDirectory, "memory-" + scene + ".png", game.gameRenderer.mainRenderTarget(),
                1, result -> System.out.println("Memory screenshot " + result.getString()));
    }
}
