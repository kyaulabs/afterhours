package net.kyaulabs.relics;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** The remembered shift is an illustration. Only the real workshop can engrave a plate. */
final class LiftMemory {
    private record Replay(ServerLevel level, BlockPos relay, Direction front, long start) {}
    private static final Map<UUID, Replay> viewers = new HashMap<>();

    static void look(ServerPlayer player, ServerLevel level, BlockPos hit) {
        BlockPos nearest = null;
        double distance = Double.MAX_VALUE;
        for (var pos : BlockPos.betweenClosed(hit.offset(-6,-4,-6), hit.offset(6,4,6))) {
            if (!level.hasChunkAt(pos) || !level.getBlockState(pos).is(Echoes.ARCHIVE)) continue;
            double d = pos.distSqr(hit);
            if (d < distance) { nearest = pos.immutable(); distance = d; }
        }
        if (nearest == null) {
            player.sendOverlayMessage(Component.translatable("echoes.silent"));
            return;
        }
        var state = level.getBlockState(nearest);
        viewers.put(player.getUUID(), new Replay(level, nearest, state.getValue(SequenceRelay.FACING), level.getGameTime()));
    }

    static void tick(MinecraftServer server) {
        viewers.entrySet().removeIf(entry -> {
            var replay = entry.getValue();
            var player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null || player.level() != replay.level || !player.isHolding(Echoes.LENS)
                    || player.distanceToSqr(Vec3.atCenterOf(replay.relay)) > 196
                    || !replay.level.getBlockState(replay.relay).is(Echoes.ARCHIVE)) return true;
            int t = (int)(replay.level.getGameTime() - replay.start);
            if (t >= 80) {
                Echoes.WITNESSED.trigger(player, replay.level.getBlockState(replay.relay));
                return true;
            }
            if (t % 2 == 0) frame(player, replay, t);
            return false;
        });
    }

    static void clear(MinecraftServer server) { viewers.clear(); }

    private static void frame(ServerPlayer player, Replay replay, int t) {
        var front = replay.front;
        var side = front.getClockWise();
        var base = Vec3.atCenterOf(replay.relay);
        if (t == 0 || t == 24 || t == 48)
            player.sendOverlayMessage(Component.translatable("echoes.memory." + (t == 0 ? "load" : t == 24 ? "lift" : "return")));
        if (t < 24) {
            // Head, shoulders, lantern hand. The operator walks away as the load starts.
            var feet = base.relative(side, 1.15).relative(front, .6 - t*.035).add(0,-.45,0);
            for (double h : new double[]{.2,.55,.9,1.2,1.65}) spark(player, replay, feet.add(0,h,0), false);
            spark(player, replay, feet.relative(front,.3).add(0,1.1,0), false);
        } else if (t < 48) {
            double progress = (t - 24) / 22.0;
            var ore = base.relative(front, 1 + Math.max(0, progress*2 - 1)*2)
                    .add(0, .4 + Math.min(1,progress*2), 0);
            spark(player, replay, ore, true);
        } else {
            // Exact route of the lost contact, including the step down to the relay's rear.
            double[][] path = {{2,1,0},{2,1,1},{2,1,2},{1,1,2},{0,1,2},{-1,1,2},{-1,0,1},{-1,0,0}};
            double along = (t - 48) / 30.0 * (path.length-1);
            int i = Math.min((int)along, path.length-2);
            var a = path[i]; var b = path[i+1];
            double f = along-i;
            var pulse = base.relative(front,a[0]+(b[0]-a[0])*f).relative(side,a[2]+(b[2]-a[2])*f)
                    .add(0,a[1]+(b[1]-a[1])*f+.25,0);
            spark(player, replay, pulse, true);
        }
    }

    private static void spark(ServerPlayer player, Replay replay, Vec3 p, boolean signal) {
        replay.level.sendParticles(player, signal ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.END_ROD,
                true, true, p.x, p.y, p.z, 2, .025,.025,.025,0);
    }
}
