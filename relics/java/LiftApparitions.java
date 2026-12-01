package net.kyaulabs.relics.client;

import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.kyaulabs.relics.LiftMemory;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Draw the remembered workers and equipment in the same depth buffer as the ruins. */
final class LiftApparitions {
    private static final Identifier LIFT = Identifier.parse("afterhours_relics:ore_lift");
    private static final Identifier VILLAGER = Identifier.parse("afterhours_relics:textures/entity/lift_operator.png");
    private static EntityModelSet baked;
    private static VillagerModel worker;

    static void render(LevelRenderContext context) {
        var game = Minecraft.getInstance();
        var session = MemoryPlayback.active(game);
        if (session == null) return;
        float partial = context.levelState().worldPartialTicks;
        float tick = (float)session.time(partial);
        if (tick < 0) return;
        var camera = context.levelState().cameraRenderState.pos;
        var pose = context.poseStack();
        if (!LIFT.equals(session.cue().memory())) {
            if (net.kyaulabs.relics.Meridian.ID.equals(session.cue().memory())) drawArchive(context, session);
            double fraction = tick / session.cue().ticks();
            var part = session.path().subject(fraction);
            if (part == null) return;
            double u = Math.clamp((fraction - part.at()) / (session.path().subjectEnd(part) - part.at()), 0, 1);
            double ease = u * u * (3 - 2 * u);
            var position = session.cue().world(part.start().lerp(part.end(), ease));
            if (part.subject().equals("villager")) {
                float speed = part.start().equals(part.end()) ? 0 : (float)Math.sin(u * Math.PI) * .52f;
                drawWorker(context, position, part.yaw() - session.cue().front().toYRot(), (float)(ease * 10), speed);
            } else {
                var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(Identifier.parse(part.subject()));
                pose.pushPose();
                pose.translate(position.subtract(camera));
                pose.rotateDegrees(Axis.YP, 90 - session.cue().front().toYRot());
                pose.scale(part.scale(), part.scale(), part.scale());
                pose.translate(-.5, -.5, -.5);
                MemoryGhosts.block(context, block.defaultBlockState());
                pose.popPose();
            }
            return;
        }
        float walk = Math.min(tick / LiftMemory.ORE_LIFTS, 1);
        var feet = session.cue().world(new Vec3(-.95 + walk * .60, -.50, .95));
        drawWorker(context, feet, 165 - session.cue().front().toYRot(), walk * 7.2f, .42f * Math.clamp((1 - walk) * 6, 0, 1));

        if (tick >= LiftMemory.ORE_LIFTS && tick < LiftMemory.RETURN_START) {
            double u = (tick - LiftMemory.ORE_LIFTS) / (LiftMemory.RETURN_START - LiftMemory.ORE_LIFTS);
            var ore = session.cue().world(new Vec3(1 + Math.max(0, u * 2 - 1) * 2,
                    .63 + Math.min(1, u * 2) * 1.14, 0));
            pose.pushPose();
            pose.translate(ore.subtract(camera));
            pose.scale(.52f, .52f, .52f);
            pose.translate(-.5, -.5, -.5);
            MemoryGhosts.block(context, Blocks.RAW_IRON_BLOCK.defaultBlockState());
            pose.popPose();
        }
    }

    private static void drawWorker(LevelRenderContext context, Vec3 feet, float yaw, float step, float speed) {
        var models = Minecraft.getInstance().getEntityModels();
        if (baked != models) {
            worker = new VillagerModel(models.bakeLayer(ModelLayers.VILLAGER));
            baked = models;
        }
        var state = new VillagerRenderState();
        state.walkAnimationPos = step;
        state.walkAnimationSpeed = speed;
        var pose = context.poseStack();
        pose.pushPose();
        pose.translate(feet.subtract(context.levelState().cameraRenderState.pos));
        pose.rotateDegrees(Axis.YP, yaw);
        pose.scale(-.94f, -.94f, .94f);
        pose.translate(0, -1.501, 0);
        MemoryGhosts.model(context, worker, state, VILLAGER);
        pose.popPose();
    }

    private static void drawArchive(LevelRenderContext context, MemoryPlayback.Session session) {
        for (int x = -3; x <= 3; x++) {
            for (int z = -2; z <= 1; z++) {
                if (Math.abs(x) == 3 && z == 1) continue;
                archiveBlock(context, session, x, 0, z, Blocks.POLISHED_TUFF);
            }
            if (x != 0) archiveBlock(context, session, x, 1, -2, Blocks.BOOKSHELF);
            if (Math.abs(x) == 3) {
                for (int y = 1; y <= 3; y++) archiveBlock(context, session, x, y, -2, Blocks.CHISELED_TUFF_BRICKS);
            }
            archiveBlock(context, session, x, 4, -2, Blocks.DARK_OAK_SLAB);
        }
    }

    private static void archiveBlock(LevelRenderContext context, MemoryPlayback.Session session, int x, int y, int z,
                                     net.minecraft.world.level.block.Block block) {
        var pose = context.poseStack();
        pose.pushPose();
        pose.translate(session.cue().world(new Vec3(x, y, z)).subtract(context.levelState().cameraRenderState.pos));
        pose.translate(-.5, -.5, -.5);
        MemoryGhosts.block(context, block.defaultBlockState());
        pose.popPose();
    }
}
