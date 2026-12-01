package net.kyaulabs.relics;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** A private memory, placed at a structure's origin and rotated with its front. */
public record MemoryCue(Identifier memory, BlockPos origin, Direction front, long started, int approachTicks, int ticks, boolean playing)
        implements CustomPacketPayload {
    public static final Type<MemoryCue> TYPE = new Type<>(Echoes.id("memory"));
    static final StreamCodec<RegistryFriendlyByteBuf, MemoryCue> CODEC = StreamCodec.of(
            (buf, cue) -> {
                buf.writeIdentifier(cue.memory); buf.writeBlockPos(cue.origin); buf.writeEnum(cue.front);
                buf.writeLong(cue.started); buf.writeVarInt(cue.approachTicks); buf.writeVarInt(cue.ticks); buf.writeBoolean(cue.playing);
            },
            buf -> new MemoryCue(buf.readIdentifier(), buf.readBlockPos(), buf.readEnum(Direction.class),
                    buf.readLong(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));

    public MemoryCue {
        if (!front.getAxis().isHorizontal() || approachTicks < 0 || ticks < 1) throw new IllegalArgumentException("Invalid memory placement");
    }

    @Override public Type<MemoryCue> type() { return TYPE; }

    public Vec3 world(Vec3 local) {
        return Vec3.atCenterOf(origin).relative(front, local.x).relative(front.getClockWise(), local.z).add(0, local.y, 0);
    }

    public static MemoryCue play(ServerPlayer viewer, Identifier memory, BlockPos origin, Direction front, int approachTicks, int ticks) {
        var cue = new MemoryCue(memory, origin, front, viewer.level().getGameTime(), approachTicks, ticks, true);
        ServerPlayNetworking.send(viewer, cue);
        return cue;
    }

    public void stop(ServerPlayer viewer) {
        ServerPlayNetworking.send(viewer, new MemoryCue(memory, origin, front, started, approachTicks, ticks, false));
    }
}
