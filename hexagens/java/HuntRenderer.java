package net.kyaulabs.hexagens.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.kyaulabs.hexagens.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.*;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

final class HuntRenderer extends EntityRenderer<HuntBoss,HuntRenderer.State> {
    private final CreatureMesh.Mesh mesh;
    private static final int[][] neckRanges;
    static {
        try(var input=new java.io.InputStreamReader(java.util.Objects.requireNonNull(HuntRenderer.class.getResourceAsStream("/assets/hexagens/animations/wyrm_neck.json")),java.nio.charset.StandardCharsets.UTF_8)){
            neckRanges=new com.google.gson.Gson().fromJson(input,int[][].class);
        }catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
    }
    private static final RenderType SKIN=RenderTypes.entitySolid(Hexagens.id("textures/entity/hunt_skin.png"));
    private static final RenderType GLOW=RenderTypes.eyes(Hexagens.id("textures/entity/hunt_skin.png"));
    static void register(){
        for(var hunt:VoidHunt.values())EntityRendererRegistry.register(hunt.type,ctx->new HuntRenderer(ctx,hunt));
        EntityRendererRegistry.register(HuntLimb.TYPE,NoopRenderer::new);
    }
    private HuntRenderer(EntityRendererProvider.Context ctx,VoidHunt hunt){super(ctx);mesh=CreatureMesh.load(hunt.id);}
    static class State extends EntityRenderState { int index,overlay; float blend,yaw,pitch; int[] glimpse; }
    @Override public State createRenderState(){return new State();}
    @Override protected AABB getBoundingBoxForCulling(HuntBoss boss,float partial){return boss.getBoundingBox().inflate(9);}
    @Override public void extractRenderState(HuntBoss boss,State state,float partial){
        super.extractRenderState(boss,state,partial);
        HuntMove move=boss.motion();
        int clip=move.ordinal();
        if(boss.side()<0)clip=switch(move){case ROLL->12;case HOOK->13;case WING->14;default->clip;};
        float t=(boss.age()+partial)/move.ticks;
        t=move==HuntMove.WALK||move==HuntMove.REST?t-Mth.floor(t):Mth.clamp(t,0,1);
        float frame=t*8;
        int first=Math.min(7,(int)frame);
        state.index=clip*9+first;state.blend=frame-first;
        state.yaw=boss.getYRot(partial);
        state.glimpse=RiftGlimpse.sample(boss);
        float breath=move==HuntMove.BREATH?Math.min(Mth.clamp(t/.30f,0,1),Mth.clamp((1-t)/.24f,0,1)):0;
        state.pitch=(float)Math.toRadians(boss.aimPitch())*breath;
        state.overlay=OverlayTexture.pack(0,OverlayTexture.v(boss.hurtTime>0||boss.deathTime>0));
    }
    @Override public void submit(State s,PoseStack stack,SubmitNodeCollector out,CameraRenderState camera) {
        super.submit(s,stack,out,camera);
        if(s.isInvisible)return;
        stack.pushPose();stack.rotateDegrees(Axis.YP,-s.yaw);
        var a=mesh.poses()[s.index];var b=mesh.poses()[s.index+1];
        float[] positions=new float[a.length];
        for(int i=0;i<a.length;i++)positions[i]=Mth.lerp(s.blend,a[i],b[i])/2048f;
        if(s.pitch!=0) {
            // Pitch the exported neck/head vertices about the first cervical joint.
            double sn=Math.sin(s.pitch),cs=Math.cos(s.pitch);
            for(int[] range:neckRanges)for(int v=range[0]*3;v<range[1]*3;v+=3) {
                double y=positions[v+1]-2.32,z=positions[v+2]-1.12;
                positions[v+1]=(float)(2.32+y*cs-z*sn);positions[v+2]=(float)(1.12+y*sn+z*cs);
            }
        }
        for(int group:new int[]{0,2}) {
            var tris=mesh.groups().get(group);
            int light=group==2?LightCoordsUtil.FULL_BRIGHT:LightCoordsUtil.lightCoordsWithEmission(s.lightCoords,6);
            SubmitNodeCollector.CustomGeometryRenderer draw=(pose,buf)->{
                for(var tri:tris)tri.draw(positions,pose,buf,light,s.overlay);
            };
            out.submitCustomGeometry(stack,SKIN,draw);
            if(group==2)out.order(1).submitCustomGeometry(stack,GLOW,draw);
        }
        RiftGlimpse.draw(s.glimpse,stack,out);
        stack.popPose();
    }
}
