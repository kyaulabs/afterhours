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
        int color=MemoryGhosts.color(tick);
        if((color>>>24)==0) return;
        var camera = context.levelState().cameraRenderState.pos;
        var pose = context.poseStack();
        if (!LIFT.equals(session.cue().memory())) {
            MemoryGhosts.scenery(context,session,color);
            double fraction=tick/session.cue().ticks();
            var path=session.path();
            for(var part:path.subjects) {
                double u = path.actionProgress(part,fraction,session.cue().ticks());
                double ease=u*u*(3-2*u);
                var position=session.cue().world(part.position(ease));
                if(part.subject().equals("villager")) {
                    float speed=part.start().equals(part.end())?0:(float)Math.sin(u*Math.PI)*.52f;
                    drawWorker(context,position,part.yaw()-session.cue().front().toYRot(),(float)(ease*10),speed,color);
                    continue;
                }
                pose.pushPose();
                pose.translate(position.subtract(camera));
                pose.scale(part.scale(),part.scale(),part.scale());
                if(part.itemTexture()!=null) {
                    var toward=camera.subtract(position);
                    pose.rotateDegrees(Axis.YP,(float)Math.toDegrees(Math.atan2(toward.x,toward.z)));
                    MemoryGhosts.item(context,part.itemTexture(),color);
                } else {
                    pose.rotateDegrees(Axis.YP,net.minecraft.core.Direction.EAST.toYRot()-session.cue().front().toYRot());
                    pose.translate(-.5,-.5,-.5);
                    MemoryGhosts.block(context,part.blockAt(fraction),color);
                }
                pose.popPose();
            }
            if(path.worker!=null) {
                var worker=path.worker;
                var beat=path.subjects.get(worker.beat());
                double u=path.actionProgress(beat,fraction,session.cue().ticks());
                var feet=worker.start().lerp(worker.end(),u*u*(3-2*u));
                var active=path.subject(fraction);
                double local=path.actionProgress(active,fraction,session.cue().ticks());
                var focus=active.position(local*local*(3-2*local)).subtract(feet);
                float yaw=(float)Math.toDegrees(Math.atan2(-focus.x,-focus.z))
                        +net.minecraft.core.Direction.EAST.toYRot()-session.cue().front().toYRot();
                float speed=worker.start().equals(worker.end())?0:(float)Math.sin(u*Math.PI)*.52f;
                drawWorker(context,session.cue().world(feet),yaw,(float)u*12,speed,color);
            }
            return;
        }
        float walk = Math.min(tick / LiftMemory.ORE_LIFTS, 1);
        var feet = session.cue().world(new Vec3(-.95 + walk * .60, -.50, .95));
        drawWorker(context, feet, 165 - session.cue().front().toYRot(), walk * 7.2f, .42f * Math.clamp((1 - walk) * 6, 0, 1),color);

        double u = Math.clamp((tick-LiftMemory.ORE_LIFTS)/(LiftMemory.RETURN_START-(double)LiftMemory.ORE_LIFTS),0,1);
        var ore = session.cue().world(new Vec3(1 + Math.max(0,u*2-1)*2,.63 + Math.min(1,u*2)*1.14,0));
        pose.pushPose();
        pose.translate(ore.subtract(camera));
        pose.scale(.52f,.52f,.52f);
        pose.translate(-.5,-.5,-.5);
        MemoryGhosts.block(context,Blocks.RAW_IRON_BLOCK.defaultBlockState(),color);
        pose.popPose();
    }

    private static void drawWorker(LevelRenderContext context, Vec3 feet, float yaw, float step, float speed,int color) {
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
        MemoryGhosts.model(context, worker, state, VILLAGER,color);
        pose.popPose();
    }

}
