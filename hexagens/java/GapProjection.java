package net.kyaulabs.hexagens.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.*;
import net.fabricmc.fabric.api.client.model.loading.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.kyaulabs.hexagens.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.dispatch.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Clip the cart shell and its display block at the same height on both sides of the crossing. */
final class GapProjection implements BlockEntityRenderer<GapRail.Dock,GapProjection.State> {
    private static final ExtraModelKey<BlockStateModel> HULL=ExtraModelKey.create(()->"Infinitum cart projection");
    private static final ExtraModelKey<BlockStateModel> SLICE_LIGHT=ExtraModelKey.create(()->"Gap Rail scan line");
    static void register() {
        ModelLoadingPlugin.register(ctx->{
            ctx.addModel(HULL,SimpleUnbakedExtraModel.blockStateModel(Hexagens.id("block/gap_cart_shell")));
            ctx.addModel(SLICE_LIGHT,SimpleUnbakedExtraModel.blockStateModel(Hexagens.id("block/gap_scan_line")));
        });
        BlockEntityRendererRegistry.register(Hexagens.GAP_DOCK,ctx->new GapProjection());
    }
    static final class State extends BlockEntityRenderState {
        int dx,dz,cargo,offset,step; boolean receiving,active;
    }
    @Override public State createRenderState() { return new State(); }
    @Override public void extractRenderState(GapRail.Dock dock,State s,float partial,Vec3 camera,ModelFeatureRenderer.CrumblingOverlay damage) {
        BlockEntityRenderer.super.extractRenderState(dock,s,partial,camera,damage);
        float progress=dock.progress(partial);
        s.active=progress>=0 && progress<1;
        if (!s.active) return;
        s.dx=dock.track().getX()-dock.getBlockPos().getX(); s.dz=dock.track().getZ()-dock.getBlockPos().getZ();
        s.cargo=dock.displayBlock; s.offset=dock.displayOffset;
        s.step=Math.min(31,(int)(32*progress)); s.receiving=dock.receiving;
    }
    private record Key(BlockStateModel model,int step,int offset,boolean cargo,boolean receiving) {}
    private final Map<Key,List<BlockStateModelPart>> slices=new LinkedHashMap<>(128,.75f,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Key,List<BlockStateModelPart>> entry) { return size()>256; }
    };
    private record Vertex(Vector3f p,float u,float v) {
        Vertex between(Vertex b,float t) { return new Vertex(new Vector3f(p).lerp(b.p,t),u+(b.u-u)*t,v+(b.v-v)*t); }
        long uv() { return UVPair.pack(u,v); }
    }
    private record Slice(List<BakedQuad> sides,Material.Baked particleMaterial,int materialFlags) implements BlockStateModelPart {
        @Override public List<BakedQuad> getQuads(Direction side) { return side==null ? sides : List.of(); }
        @Override public boolean useAmbientOcclusion() { return false; }
    }
    private List<BlockStateModelPart> cut(Key k) {
        var out=new ArrayList<BlockStateModelPart>();
        var parts=new ArrayList<BlockStateModelPart>(); k.model.collectParts(RandomSource.create(0),parts);
        float plane=1.35f*(1-k.step/32f);
        for (var part:parts) {
            var faces=new ArrayList<BakedQuad>();
            for (int d=-1;d<6;d++) for (var q:part.getQuads(d<0 ? null : Direction.values()[d])) {
                var verts=new Vertex[4];
                for(int i=0;i<4;i++) {
                    var p=new Vector3f(q.position(i));
                    if(k.cargo) p.mul(.75f).add(.125f,.29f+(k.offset-6)/16f,.125f);
                    verts[i]=new Vertex(p,UVPair.unpackU(q.packedUV(i)),UVPair.unpackV(q.packedUV(i)));
                }
                var polygon=new ArrayList<Vertex>(5);
                for(int i=0;i<4;i++) {
                    var a=verts[(i+3)%4]; var b=verts[i];
                    float ay=a.p.y-plane,by=b.p.y-plane;
                    boolean ain=k.receiving ? ay>=0 : ay<=0, bin=k.receiving ? by>=0 : by<=0;
                    if (ain!=bin) polygon.add(a.between(b,ay/(ay-by)));
                    if (bin) polygon.add(b);
                }
                for(int i=1;i+1<polygon.size();i++) {
                    var a=polygon.getFirst(); var b=polygon.get(i); var c=polygon.get(i+1);
                    faces.add(new BakedQuad(a.p,b.p,c.p,c.p,a.uv(),b.uv(),c.uv(),c.uv(),q.direction(),q.materialInfo()));
                }
            }
            if(!faces.isEmpty()) out.add(new Slice(List.copyOf(faces),part.particleMaterial(),part.materialFlags()));
        }
        return List.copyOf(out);
    }
    @Override public void submit(State s,PoseStack poses,SubmitNodeCollector out,CameraRenderState camera) {
        if(!s.active)return;
        var game=Minecraft.getInstance();
        var hull=((FabricModelManager)game.getModelManager()).getModel(HULL);
        var block=Block.stateById(s.cargo);
        var cargo=game.getModelManager().getBlockStateModelSet().get(block);
        poses.pushPose();
        poses.translate(s.dx+.5,.0625,s.dz+.5);
        if(s.dx==0) poses.rotateDegrees(com.mojang.math.Axis.YP,90);
        poses.translate(-.5,0,-.5);
        for(boolean load:new boolean[]{false,true}) {
            if(load && block.isAir())continue;
            var key=new Key(load ? cargo : hull,s.step,load ? s.offset : 0,load,s.receiving);
            var geometry=slices.computeIfAbsent(key,this::cut);
            out.submitBlockModel(poses,RenderTypes.solidMovingBlock(),geometry,BlockModelRenderState.EMPTY_TINTS,s.lightCoords,OverlayTexture.NO_OVERLAY,0);
        }
        poses.translate(0,1.35f*(1-s.step/32f),0);
        var ring=((FabricModelManager)game.getModelManager()).getModel(SLICE_LIGHT);
        var ringParts=new ArrayList<BlockStateModelPart>();
        ring.collectParts(RandomSource.create(0),ringParts);
        out.submitBlockModel(poses,RenderTypes.solidMovingBlock(),ringParts,BlockModelRenderState.EMPTY_TINTS,0xf000f0,OverlayTexture.NO_OVERLAY,0);
        poses.popPose();
    }
}
