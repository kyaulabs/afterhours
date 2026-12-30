package net.kyaulabs.hexagens.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.kyaulabs.hexagens.Hexagens;
import net.kyaulabs.hexagens.VoidAngler;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.*;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

public final class VoidAnglerRenderer extends EntityRenderer<VoidAngler, VoidAnglerRenderer.State> {
    private static final CreatureMesh.Mesh MODEL = CreatureMesh.load("void_angler");
    private static final RenderType HIDE = RenderTypes.entitySolid(Hexagens.id("textures/entity/void_angler.png"));
    private static final RenderType HIDE_FILL = RenderTypes.eyes(Hexagens.id("textures/entity/void_angler.png"));
    private static final RenderType SOLID = RenderTypes.entitySolid(Hexagens.id("textures/entity/void_angler_solid.png"));
    private static final net.minecraft.resources.Identifier LURE_TEXTURE = Hexagens.id("textures/entity/void_angler_lure.png");
    private static final RenderType LURE_GLASS = RenderTypes.entitySolid(LURE_TEXTURE);
    private static final RenderType LURE_GLOW = RenderTypes.eyes(LURE_TEXTURE);

    static void register() { EntityRendererRegistry.register(VoidAngler.TYPE, VoidAnglerRenderer::new); }
    private VoidAnglerRenderer(EntityRendererProvider.Context context) { super(context); }

    public static final class State extends EntityRenderState {
        float yaw, frame;
        int overlay;
    }

    @Override public State createRenderState() { return new State(); }
    @Override protected AABB getBoundingBoxForCulling(VoidAngler fish, float partial) {
        return super.getBoundingBoxForCulling(fish, partial).inflate(6);
    }
    @Override public void extractRenderState(VoidAngler fish, State state, float partial) {
        super.extractRenderState(fish, state, partial);
        state.yaw = fish.getYRot(partial);
        state.frame = fish.attackFrame(partial);
        state.overlay = OverlayTexture.pack(0, OverlayTexture.v(fish.hurtTime > 0 || fish.deathTime > 0));
    }
    @Override public void submit(State state, PoseStack poses, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submit(state, poses, collector, camera);
        if (state.isInvisible) return;
        poses.pushPose();
        poses.rotateDegrees(Axis.YP, -state.yaw);
        int start = Math.clamp((int)state.frame-1, 0, MODEL.poses().length-1);
        short[] a = MODEL.poses()[start], b = MODEL.poses()[Math.min(start+1, MODEL.poses().length-1)];
        float phase = state.frame - (start+1);
        float[] positions = new float[a.length];
        for (int i=0; i<a.length; i++) positions[i] = Mth.lerp(phase, a[i], b[i])/2048f;
        for (int group=0; group<3; group++) {
            var faces = MODEL.groups().get(group);
            int light = group == 2 ? LightCoordsUtil.FULL_BRIGHT : LightCoordsUtil.lightCoordsWithEmission(state.lightCoords, 5);
            int overlay = group == 2 ? OverlayTexture.NO_OVERLAY : state.overlay;
            var layer = group == 2 ? LURE_GLASS : group == 1 ? SOLID : HIDE;
            SubmitNodeCollector.CustomGeometryRenderer draw = (pose, buffer) -> {
                for (var face : faces) face.draw(positions, pose, buffer, light, overlay);
            };
            collector.submitCustomGeometry(poses, layer, draw);
            // The Void replaces sky pixels by depth. Give the additive light an opaque bulb beneath it.
            if (group == 2) collector.order(1).submitCustomGeometry(poses, LURE_GLOW, draw);
            if (group == 0) collector.order(1).submitCustomGeometry(poses, HIDE_FILL, (pose, buffer) -> {
                for (var face : faces) face.draw(positions, pose, buffer, LightCoordsUtil.FULL_BRIGHT, overlay, .52f);
            });
        }
        poses.popPose();
    }

}
