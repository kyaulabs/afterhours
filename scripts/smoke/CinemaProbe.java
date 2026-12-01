import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.kyaulabs.relics.client.MemoryPlayback;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.kyaulabs.relics.LiftMemory;

/** Observe actual client camera frames, including lens cancellation and recovery. */
final class CinemaProbe {
    // Pass --jvm-arg=-Dafterhours.qa.cancelMemory=true when testing interruption separately.
    static final boolean CHECK_CANCEL = Boolean.getBoolean("afterhours.qa.cancelMemory");
    private int sessions, ticks, settle;
    private boolean playing, finished, checkedTrack;
    private Vec3 playerStart, firstEye;
    private CameraType perspective;
    private static RemotePlayer guest;

    static void placeGuest(Minecraft game, BlockPos spot) {
        guest = new RemotePlayer(game.level, new com.mojang.authlib.GameProfile(
                java.util.UUID.fromString("e62dff44-01c2-4544-8a08-39d5432dcbd5"), "WorkshopGuest"));
        guest.setId(-32000);
        guest.snapTo(spot.getX() + .5, spot.getY(), spot.getZ() + .5, 120, 0);
        game.level.addEntity(guest);
    }

    private static float opacity(Entity person, double offset) {
        var state = new AvatarRenderState();
        state.id = person.getId();
        state.x = person.getX() + offset;
        state.y = person.getY();
        state.z = person.getZ();
        return MemoryPlayback.avatarOpacity(state);
    }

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
                int approach = LiftMemory.APPROACH_TICKS;
                if (ticks == 15) {
                    if (guest == null || !camera.isDetached() || camera.position().distanceToSqr(playerStart) < 25
                            || opacity(game.player, 0) != 1 || opacity(guest, 0) != 1)
                        throw new IllegalStateException("Opening distance=" + camera.position().distanceTo(playerStart)
                                + ", detached=" + camera.isDetached() + ", wearer=" + opacity(game.player, 0)
                                + ", guest=" + (guest == null ? "absent" : opacity(guest, 0)));
                    var eye = camera.position();
                    var group = game.player.getEyePosition().lerp(guest.getEyePosition(), .5);
                    var side = group.subtract(eye).cross(new Vec3(0, 1, 0)).normalize();
                    double separation = Math.abs(game.player.position().subtract(guest.position()).dot(side));
                    if (separation < .65) throw new IllegalStateException("Opening lined the witnesses up behind one another");
                    for (var person : java.util.List.of(game.player, guest)) {
                        var ray = new net.minecraft.world.level.ClipContext(eye, person.getEyePosition(),
                                net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, game.player);
                        if (game.level.clip(ray).getType() != net.minecraft.world.phys.HitResult.Type.MISS)
                            throw new IllegalStateException("Workshop obscures a witness in the opening");
                    }
                    capture(game, "approach");
                }
                if (ticks == approach - 16) {
                    float a = opacity(game.player, 0);
                    if (a <= 0 || a >= 1 || a != opacity(guest, 0) || opacity(guest, 50) != 1
                            || firstEye.distanceToSqr(camera.position()) < 1)
                        throw new IllegalStateException("Approach did not travel or dissolve both witnesses");
                    capture(game, "fade");
                }
                if (ticks == approach + 40) {
                    if (opacity(game.player, 0) != 0 || opacity(guest, 0) != 0)
                        throw new IllegalStateException("Present-day witnesses still visible in the memory");
                    capture(game, "worker");
                }
                if (ticks == approach + 154) capture(game, "cargo");
                if (ticks == approach + 290) capture(game, "return");
            }
        } else if (playing) {
            if (++settle < 3) return; // Wait until a normal render has replaced the final cinematic frame.
            if (game.options.getCameraType() != perspective || game.getCameraEntity() != game.player)
                throw new IllegalStateException("Cinematic did not restore the player's view");
            if (perspective.isFirstPerson() && camera.position().distanceToSqr(game.player.getEyePosition()) > .15)
                throw new IllegalStateException("First-person camera did not return to the player");
            if (CHECK_CANCEL && sessions == 1 && ticks >= 35) throw new IllegalStateException("Putting the lens away failed to cancel the memory");
            if (sessions == (CHECK_CANCEL ? 2 : 1)) {
                if (ticks < LiftMemory.APPROACH_TICKS + LiftMemory.STORY_TICKS - 5 || opacity(guest, 0) != 1)
                    throw new IllegalStateException("Memory ended early or failed to restore the guest");
                game.level.removeEntity(guest.getId(), Entity.RemovalReason.DISCARDED);
                guest = null;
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
            var east = new net.kyaulabs.relics.MemoryCue(id, anchor, net.minecraft.core.Direction.EAST, 0, 0, 60, true);
            var north = new net.kyaulabs.relics.MemoryCue(id, anchor, net.minecraft.core.Direction.NORTH, 0, 0, 100, true);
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
