package net.kyaulabs.relics.client;

import com.mojang.blaze3d.vertex.QuadInstance;
import java.util.ArrayList;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/** Draw remembered subjects at the current pose, with 50% surface opacity and normal world occlusion. */
public final class MemoryGhosts {
    static final int REVEAL_TICKS = 40;

    static int color(float ticks) {
        float t=Math.clamp(ticks/REVEAL_TICKS,0f,1f);
        return Math.round(128*t*t*(3-2*t))<<24 | 0x00c8f4ff;
    }
    private static final java.util.Map<BlockState, java.util.List<BlockStateModelPart>> meshes = new java.util.IdentityHashMap<>();
    private static Object previousModels;

    public static <S> void model(LevelRenderContext context, Model<? super S> model, S state, Identifier skin, int color) {
        context.submitNodeCollector().submitModel(model, state, context.poseStack(), RenderTypes.entityTranslucentCull(skin),
                LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color, null, 0);
    }

    private static java.util.List<BlockStateModelPart> parts(BlockState state) {
        var models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        if (previousModels != models) {
            meshes.clear();
            previousModels = models;
        }
        return meshes.computeIfAbsent(state, key -> {
            var baked = new ArrayList<BlockStateModelPart>();
            models.get(key).collectParts(RandomSource.create(0), baked);
            return baked;
        });
    }

    private static QuadInstance paint(int color) {
        var instance=new QuadInstance();
        instance.setColor(color);
        instance.setLightCoords(LightCoordsUtil.FULL_BRIGHT);
        instance.setOverlayCoords(OverlayTexture.NO_OVERLAY);
        return instance;
    }

    private static void emit(BlockState state,int sides,com.mojang.blaze3d.vertex.PoseStack.Pose transform,
                             com.mojang.blaze3d.vertex.VertexConsumer vertices,QuadInstance instance) {
        for(var part:parts(state)) {
            for(var face:Direction.values()) if((sides & (1<<face.ordinal()))!=0)
                for(var quad:part.getQuads(face)) vertices.putBakedQuad(transform,quad,instance);
            for(var quad:part.getQuads(null)) vertices.putBakedQuad(transform,quad,instance);
        }
    }

    static void block(LevelRenderContext context,BlockState state,int color) {
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(),
                RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS),
                (pose,vertices) -> emit(state,-1,pose,vertices,paint(color)));
    }

    static void scenery(LevelRenderContext context,MemoryPlayback.Session session,int color) {
        if(session.path().scenery.isEmpty()) return;
        var pose=context.poseStack();
        pose.pushPose();
        pose.translate(session.cue().world(net.minecraft.world.phys.Vec3.ZERO).subtract(context.levelState().cameraRenderState.pos));
        pose.rotateDegrees(com.mojang.math.Axis.YP,Direction.EAST.toYRot()-session.cue().front().toYRot());
        pose.translate(-.5,-.5,-.5);
        context.submitNodeCollector().submitCustomGeometry(pose,RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS),
                (transform,vertices) -> {
                    var local=new com.mojang.blaze3d.vertex.PoseStack();
                    var instance=paint(color);
                    for(var cell:session.path().scenery) {
                        local.last().set(transform);
                        local.translate(cell.pos().getX(),cell.pos().getY(),cell.pos().getZ());
                        emit(cell.state(),cell.sides(),local.last(),vertices,instance);
                    }
                });
        pose.popPose();
    }

    static void item(LevelRenderContext context,Identifier texture,int color) {
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(),RenderTypes.entityTranslucentCull(texture),
                (transform,vertices) -> {
                    for(int i=0;i<4;i++) {
                        int x=(i==1 || i==2)?1:0, y=i>=2?1:0;
                        vertices.addVertex(transform,x-.5f,y-.5f,0).setColor(color).setUv(x,1-y)
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT)
                                .setNormal(transform,0,0,1);
                    }
                });
    }

    private MemoryGhosts() {}
}
