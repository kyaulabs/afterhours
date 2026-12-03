package net.kyaulabs.hexagens;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class FieldTool extends Item {
    private final String design;
    FieldTool(Properties props, String design) { super(props); this.design=design; }
    static VoidIslands.Island bearing(ServerPlayer p) {
        var island = VoidIslands.nearest(p.level().getChunkSource().randomState(),p.getBlockX(),p.getBlockZ());
        Hexagens.say(p,"Star fix  X " + island.x() + "   Z " + island.z() + "   Y " + island.y());
        return island;
    }
    @Override public InteractionResult use(Level world, Player player, InteractionHand hand) {
        if (!world.dimension().equals(Hexagens.VOID)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p) {
            if (design.equals("survey_sight")) bearing(p);
            else {
                var stack = p.getItemInHand(hand);
                if (p.getCooldowns().isOnCooldown(stack)) return InteractionResult.FAIL;
                p.getCooldowns().addCooldown(stack,12);
                Vec3 v=p.getLookAngle().scale(2.2);
                HexAbilities.motion(p,v.add(0,.32,0)); p.resetFallDistance();
            }
        }
        return InteractionResult.SUCCESS;
    }
}
