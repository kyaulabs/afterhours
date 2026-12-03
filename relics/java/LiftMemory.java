package net.kyaulabs.relics;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** The remembered shift is an illustration. Only the real workshop can engrave a plate. */
public final class LiftMemory {
    public static final int APPROACH_TICKS = 120, STORY_TICKS = 320, ORE_LIFTS = 100, RETURN_START = 200;
    private record Replay(ServerLevel level, MemoryCue cue, net.minecraft.world.InteractionHand hand, int slot) {}
    private static final Map<UUID, Replay> viewers = new HashMap<>();

    static void look(ServerPlayer player, ServerLevel level, BlockPos hit) {
        BlockPos nearest = null;
        double distance = Double.MAX_VALUE;
        for (var pos : BlockPos.betweenClosed(hit.offset(-6,-4,-6), hit.offset(6,4,6))) {
            if (!level.hasChunkAt(pos) || FieldNotes.site(level.getBlockState(pos)) == null) continue;
            double d = pos.distSqr(hit);
            if (d < distance) { nearest = pos.immutable(); distance = d; }
        }
        if (nearest == null || player.distanceToSqr(Vec3.atCenterOf(nearest)) > 196) {
            player.sendOverlayMessage(Component.translatable("echoes.silent"));
            return;
        }
        var state = level.getBlockState(nearest);
        begin(player, level, nearest, FieldNotes.site(state), state.getValue(SequenceRelay.FACING));
    }

    static void begin(ServerPlayer player, ServerLevel level, BlockPos nearest, String site, net.minecraft.core.Direction front) {
        var previous = viewers.get(player.getUUID());
        if (previous != null && previous.level == level && previous.cue.origin().equals(nearest)) return;
        int duration = FieldNotes.LIFT.equals(site) ? STORY_TICKS : Meridian.ID.equals(site) ? 420 : 360;
        var cue = MemoryCue.play(player, Echoes.id(site), nearest, front, APPROACH_TICKS, duration);
        viewers.put(player.getUUID(), new Replay(level, cue, player.getUsedItemHand(), player.getInventory().getSelectedSlot()));
    }

    static void dismiss(ServerPlayer player, long started) {
        var replay = viewers.get(player.getUUID());
        if (replay != null && replay.cue.started() == started) viewers.remove(player.getUUID());
    }

    static void tick(MinecraftServer server) {
        viewers.entrySet().removeIf(entry -> {
            var replay = entry.getValue();
            var player = server.getPlayerList().getPlayer(entry.getKey());
            var cue = replay.cue;
            boolean legendary = Meridian.ID.equals(cue.memory().getPath());
            if (player == null) return true;
            if (player.level() != replay.level || !player.isAlive() || !player.getItemInHand(replay.hand).is(Echoes.LENS)
                    || player.getInventory().getSelectedSlot() != replay.slot
                    || player.distanceToSqr(Vec3.atCenterOf(cue.origin())) > 196
                    || !legendary && !cue.memory().getPath().equals(FieldNotes.site(replay.level.getBlockState(cue.origin())))) {
                cue.stop(player);
                return true;
            }
            int t = (int)(replay.level.getGameTime() - cue.started()) - cue.approachTicks();
            if (t >= cue.ticks()) {
                cue.stop(player);
                if (legendary) Meridian.finish(player);
                else FieldNotes.witnessed(player, cue.memory().getPath());
                if (FieldNotes.LIFT.equals(cue.memory().getPath()))
                    Echoes.WITNESSED.trigger(player, replay.level.getBlockState(cue.origin()));
                return true;
            }
            if (FieldNotes.LIFT.equals(cue.memory().getPath()) && t >= RETURN_START && t % 4 == 0)
                frame(player, replay, t);
            return false;
        });
    }

    static void clear(MinecraftServer server) { viewers.clear(); }

    private static void frame(ServerPlayer player, Replay replay, int t) {
        // Exact route of the lost contact, including the step down to the relay's rear.
        double[][] path = {{2,1,0},{2,1,1},{2,1,2},{1,1,2},{0,1,2},{-1,1,2},{-1,0,1},{-1,0,0}};
        // Trace to the lost contact, hold there, then cross to the rear terminal.
        double along = Math.min(1, (t - RETURN_START) / 80.0) * (path.length - 2)
                + Math.clamp((t - 308) / 12.0, 0, 1);
        int i = Math.min((int)along, path.length-2);
        var a = path[i]; var b = path[i+1];
        double f = along-i;
        var pulse = replay.cue.world(new Vec3(a[0]+(b[0]-a[0])*f, a[1]+(b[1]-a[1])*f+.25, a[2]+(b[2]-a[2])*f));
        replay.level.sendParticles(player, ParticleTypes.ELECTRIC_SPARK, true, true,
                pulse.x, pulse.y, pulse.z, 2, .025,.025,.025,0);
    }
}
