package net.kyaulabs.hexagens.client;

import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
    private static final Mesh MODEL = load();
    private static final RenderType HIDE = RenderTypes.entitySolid(Hexagens.id("textures/entity/void_angler.png"));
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
        int start = Math.clamp((int)state.frame-1, 0, MODEL.poses.length-1);
        short[] a = MODEL.poses[start], b = MODEL.poses[Math.min(start+1, MODEL.poses.length-1)];
        float phase = state.frame - (start+1);
        float[] positions = new float[a.length];
        for (int i=0; i<a.length; i++) positions[i] = Mth.lerp(phase, a[i], b[i])/2048f;
        for (int group=0; group<3; group++) {
            var faces = MODEL.groups.get(group);
            int light = group == 2 ? LightCoordsUtil.FULL_BRIGHT : LightCoordsUtil.lightCoordsWithEmission(state.lightCoords, 5);
            int overlay = group == 2 ? OverlayTexture.NO_OVERLAY : state.overlay;
            var layer = group == 2 ? LURE_GLASS : group == 1 ? SOLID : HIDE;
            SubmitNodeCollector.CustomGeometryRenderer draw = (pose, buffer) -> {
                for (var face : faces) face.draw(positions, pose, buffer, light, overlay);
            };
            collector.submitCustomGeometry(poses, layer, draw);
            // The Void replaces sky pixels by depth. Give the additive light an opaque bulb beneath it.
            if (group == 2) collector.order(1).submitCustomGeometry(poses, LURE_GLOW, draw);
        }
        poses.popPose();
    }

    private record Triangle(int color, int[] xyz, float[] uv) {
        void draw(float[] p, PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
            int a=xyz[0], b=xyz[1], c=xyz[2];
            float bx=p[b]-p[a], by=p[b+1]-p[a+1], bz=p[b+2]-p[a+2];
            float cx=p[c]-p[a], cy=p[c+1]-p[a+1], cz=p[c+2]-p[a+2];
            float nx=by*cz-bz*cy, ny=bz*cx-bx*cz, nz=bx*cy-by*cx;
            float length=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
            if (length < .000001f) return;
            for (int i=0; i<4; i++) {
                int corner=Math.min(i,2), at=xyz[corner];
                out.addVertex(pose,p[at],p[at+1],p[at+2]).setColor(color).setUv(uv[2*corner],uv[2*corner+1])
                        .setOverlay(overlay).setLight(light).setNormal(pose,nx/length,ny/length,nz/length);
            }
        }
    }

    private record Mesh(List<List<Triangle>> groups, short[][] poses) {}
    private static Mesh load() {
        var asset = VoidAnglerRenderer.class.getResourceAsStream("/assets/hexagens/models/entity/void_angler.bin.gz");
        if (asset == null) throw new IllegalStateException("Missing Void Angler mesh");
        try (var input = new DataInputStream(new BufferedInputStream(new GZIPInputStream(asset)))) {
            if (input.readInt() != 0x414e4731) throw new IOException("Invalid Angler mesh format");
            int vertices=input.readUnsignedShort(), triangles=input.readUnsignedShort(), frames=input.readUnsignedShort();
            List<List<Triangle>> groups=List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
            for (int i=0; i<triangles; i++) {
                int group=input.readUnsignedByte();
                int color=0xff000000 | input.readUnsignedByte()<<16 | input.readUnsignedByte()<<8 | input.readUnsignedByte();
                int[] xyz=new int[3];
                float[] uv=new float[6];
                for (int j=0; j<3; j++) {
                    xyz[j]=3*input.readUnsignedShort();
                    uv[j*2]=input.readFloat();
                    uv[j*2+1]=input.readFloat();
                }
                groups.get(group).add(new Triangle(color,xyz,uv));
            }
            short[][] poses=new short[frames][3*vertices];
            for (short[] frame : poses) for (int i=0; i<frame.length; i++) frame[i]=input.readShort();
            return new Mesh(groups, poses);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
}
