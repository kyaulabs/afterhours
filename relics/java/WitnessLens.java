package net.kyaulabs.relics;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpyglassItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

public final class WitnessLens extends SpyglassItem {
    public static final int FOCUS_TICKS = 60;

    WitnessLens(Properties properties) { super(properties); }

    @Override public net.minecraft.world.InteractionResult use(Level level, net.minecraft.world.entity.player.Player player,
                                                               net.minecraft.world.InteractionHand hand) {
        if (!player.isShiftKeyDown()) return super.use(level, player, hand);
        if (player instanceof ServerPlayer owner) FieldNotes.open(owner);
        return net.minecraft.world.InteractionResult.SUCCESS;
    }

    @Override public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        int ticks = getUseDuration(stack, user) - remaining + 1;
        if (!(level instanceof ServerLevel world) || !(user instanceof ServerPlayer viewer) || ticks > FOCUS_TICKS) return;
        if (ticks >= 20 && ticks % 10 == 0) {
            var rim = viewer.getEyePosition().add(viewer.getViewVector(1).scale(.48));
            double yaw = Math.toRadians(viewer.getYRot());
            for (int side : new int[]{-1, 1}) {
                var edge = rim.add(side * .20 * Math.cos(yaw), 0, side * .20 * Math.sin(yaw));
                // The holder sees the glints in the scope. Nearby clients see them beside the actual lens.
                for (var observer : world.players()) {
                    if (observer != viewer && observer.distanceToSqr(viewer) < 1024)
                        world.sendParticles(observer, ParticleTypes.WAX_ON, false, false, edge.x, edge.y, edge.z, 1, .015, .018, .015, 0);
                }
            }
        }
        if (ticks != FOCUS_TICKS) return;
        if (!Echoes.qualified(viewer)) {
            viewer.sendOverlayMessage(Component.translatable("echoes.lens_locked"));
            return;
        }
        if (Meridian.focus(viewer, world)) return;
        if (viewer.pick(14, 1, false) instanceof BlockHitResult hit && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK)
            LiftMemory.look(viewer, world, hit.getBlockPos());
        else viewer.sendOverlayMessage(Component.translatable("echoes.silent"));
    }
}
