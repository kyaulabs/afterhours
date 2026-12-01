import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.kyaulabs.relics.client.MemoryPlayback;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.Direction;
import net.kyaulabs.relics.Echoes;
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
    private static net.minecraft.world.entity.Mob cow, zombie;
    private static BlockPos site;
    private static int focusTime;
    private static boolean shortAttempt;
    static volatile boolean completed;
    private int originalSlot;

    static void placeGuest(Minecraft game, BlockPos spot, Direction front) {
        guest = new RemotePlayer(game.level, new com.mojang.authlib.GameProfile(
                java.util.UUID.fromString("e62dff44-01c2-4544-8a08-39d5432dcbd5"), "WorkshopGuest"));
        guest.setId(-32000);
        guest.snapTo(spot.getX() + .5, spot.getY(), spot.getZ() + .5, 120, 0);
        game.level.addEntity(guest);
        cow = placeMob(game, EntityTypes.COW, spot.relative(front.getClockWise()), -32001);
        zombie = placeMob(game, EntityTypes.ZOMBIE, spot.relative(front.getOpposite(), 3).relative(front.getClockWise()), -32002);
        zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.item.Items.IRON_HELMET.getDefaultInstance());
        guest.setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.Items.IRON_PICKAXE.getDefaultInstance());
    }

    private static net.minecraft.world.entity.Mob placeMob(Minecraft game, EntityType<? extends net.minecraft.world.entity.Mob> type, BlockPos spot, int id) {
        var mob = type.create(game.level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        mob.setId(id);
        mob.snapTo(spot.getX() + .5, spot.getY(), spot.getZ() + .5, 150, 0);
        game.level.addEntity(mob);
        return mob;
    }

    private static float opacity(EntityType<?> type) {
        var state = new EntityRenderState();
        state.entityType = type;
        return MemoryPlayback.opacity(state);
    }

    static void focus(Minecraft game, BlockPos relay) {
        site = relay;
        shortAttempt = true;
        startUse(game);
    }

    private static void startUse(Minecraft game) {
        if (!game.player.getMainHandItem().is(Echoes.LENS)) throw new IllegalStateException("Lens missing");
        game.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(site));
        game.options.keyUse.setDown(true);
        if (shortAttempt) game.gameMode.useItem(game.player, InteractionHand.MAIN_HAND);
        else game.gameMode.useItemOn(game.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(site), Direction.UP, site, false));
        focusTime = 1;
    }

    private static void release(Minecraft game) {
        game.options.keyUse.setDown(false);
        if (game.player.isUsingItem()) game.gameMode.releaseUsingItem(game.player);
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
        if (focusTime != 0 && !MemoryPlayback.isPlaying()) {
            focusTime++;
            if (focusTime == 18 && !game.player.isScoping()) throw new IllegalStateException("Lens never came to the eye");
            if (shortAttempt && focusTime == 24) release(game);
            if (shortAttempt && focusTime == 38) {
                if (game.player.isScoping()) throw new IllegalStateException("Partial charge did not clear");
                shortAttempt = false;
                startUse(game);
            }
            if (!shortAttempt && focusTime == 48 && sessions == (CHECK_CANCEL ? 2 : 0)) capture(game, "lens");
            if (focusTime > 100) throw new IllegalStateException("Charged lens did not find the lift");
        }
        if (MemoryPlayback.isPlaying()) {
            if (!playing) {
                if (shortAttempt || focusTime < 58) throw new IllegalStateException("Memory started before the lens focused: " + focusTime);
                focusTime = 0;
                release(game);
                playing = true;
                sessions++;
                ticks = 0;
                playerStart = game.player.position();
                perspective = game.options.getCameraType();
                originalSlot = game.player.getInventory().getSelectedSlot();
            }
            ticks++;
            if (ticks == 6) firstEye = camera.position();
            if (ticks > 6 && (game.getCameraEntity() != game.player || game.options.getCameraType() != perspective
                    || game.player.position().distanceToSqr(playerStart) > .1))
                throw new IllegalStateException("Cinematic changed the player or their perspective");
            if (CHECK_CANCEL && sessions < 3 && ticks == 16) {
                if (sessions == 1) game.keyboardHandler.keyPress(game.getWindow().handle(), com.mojang.blaze3d.platform.InputConstants.PRESS,
                        new net.minecraft.client.input.KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE, 0, 0));
                else game.player.getInventory().setSelectedSlot((originalSlot + 1) % 9);
            }
            if (sessions == (CHECK_CANCEL ? 3 : 1)) {
                int approach = LiftMemory.APPROACH_TICKS;
                if (ticks == 15) {
                    if (guest == null || !camera.isDetached() || camera.position().distanceToSqr(playerStart) < 25
                            || opacity(EntityTypes.PLAYER) != 1)
                        throw new IllegalStateException("Opening distance=" + camera.position().distanceTo(playerStart)
                                + ", detached=" + camera.isDetached() + ", wearer=" + opacity(EntityTypes.PLAYER));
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
                if (ticks == approach - 40) {
                    float a = opacity(EntityTypes.PLAYER);
                    if (a <= .35 || a >= .65 || a != MemoryPlayback.opacity(game.getEntityRenderDispatcher().extractEntity(cow, 0))
                            || a != MemoryPlayback.opacity(game.getEntityRenderDispatcher().extractEntity(zombie, 0)) || opacity(EntityTypes.ITEM) != 1
                            || firstEye.distanceToSqr(camera.position()) < 1)
                        throw new IllegalStateException("Approach did not travel or dissolve both witnesses");
                    capture(game, "fade");
                }
                if (ticks == approach + 2) capture(game, "transition");
                if (ticks == approach + 40) {
                    if (opacity(EntityTypes.PLAYER) != 0 || opacity(EntityTypes.COW) != 0 || opacity(EntityTypes.ZOMBIE) != 0)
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
            if (CHECK_CANCEL && sessions < 3) {
                if (ticks >= 35 || game.gui.screen() != null) throw new IllegalStateException("Early exit failed");
                game.player.getInventory().setSelectedSlot(originalSlot);
                startUse(game);
            }
            if (sessions == (CHECK_CANCEL ? 3 : 1)) {
                if (ticks < LiftMemory.APPROACH_TICKS + LiftMemory.STORY_TICKS - 5 || opacity(EntityTypes.PLAYER) != 1)
                    throw new IllegalStateException("Memory ended early or failed to restore the guest");
                game.level.removeEntity(guest.getId(), Entity.RemovalReason.DISCARDED);
                game.level.removeEntity(cow.getId(), Entity.RemovalReason.DISCARDED);
                game.level.removeEntity(zombie.getId(), Entity.RemovalReason.DISCARDED);
                guest = null;
                System.out.println("AFTERHOURS_CINEMA_OK");
                finished = true;
                completed = true;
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
            AtlasProbe.assets(game);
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
