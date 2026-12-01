package net.kyaulabs.relics.client;

import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Use the game's villager and raw iron models, depth-tested against the real workshop. */
final class LiftApparitions {
    private static final Identifier LIFT = Identifier.parse("afterhours_relics:ore_lift");
    private static final Identifier VILLAGER = Identifier.parse("afterhours_relics:textures/entity/lift_operator.png");
    private static EntityModelSet baked;
    private static VillagerModel worker;

    static void render(LevelRenderContext context) {
        var game = Minecraft.getInstance();
        var session = MemoryPlayback.active(game);
        if (session == null || !LIFT.equals(session.cue().memory())) return;
        float partial = context.levelState().worldPartialTicks;
        float tick = (float)session.time(partial);
        if (tick >= 48) return;
        var pose = context.poseStack();
        pose.pushPose();
        try {
            var camera = context.levelState().cameraRenderState.pos;
            if (tick < 24) {
                var feet = session.cue().world(new Vec3(.60 - tick * .035, -.50, 1.15));
                pose.translate(feet.subtract(camera));
                pose.rotateDegrees(Axis.YP, 110 - session.cue().front().toYRot());
                pose.scale(-.94f, -.94f, .94f);
                pose.translate(0, -1.501, 0);
                var models = game.getEntityModels();
                if (baked != models) {
                    worker = new VillagerModel(models.bakeLayer(ModelLayers.VILLAGER));
                    baked = models;
                }
                var state = new VillagerRenderState();
                state.walkAnimationPos = tick * .30f;
                state.walkAnimationSpeed = .42f;
                MemoryGhosts.model(context, worker, state, VILLAGER);
            } else {
                double u = (tick - 24) / 24.0;
                var ore = session.cue().world(new Vec3(1 + Math.max(0, u * 2 - 1) * 2,
                        .63 + Math.min(1, u * 2) * 1.14, 0));
                pose.translate(ore.subtract(camera));
                pose.scale(.52f, .52f, .52f);
                pose.translate(-.5, -.5, -.5);
                MemoryGhosts.block(context, Blocks.RAW_IRON_BLOCK.defaultBlockState());
            }
        } finally {
            pose.popPose();
        }
    }
}
