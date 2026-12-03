package net.kyaulabs.hexagens.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.kyaulabs.hexagens.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.levelgen.Heightmap;

/** A pocket view of the terrain where the hart is about to land, framed by its tines. */
final class RiftGlimpse {
    private static final RenderType STONE=RenderTypes.entitySolid(Hexagens.id("textures/entity/hunt_skin.png"));
    private static final int N=7;
    static int[] sample(HuntBoss boss) {
        if(boss.hunt!=VoidHunt.HART || boss.motion()!=HuntMove.CHARGE || boss.age()>28)return null;
        var target=boss.mark();int[] heights=new int[N*N];
        for(int z=0;z<N;z++)for(int x=0;x<N;x++){
            var col=target.offset((x-3)*2,0,(z-3)*2);
            heights[z*N+x]=Math.clamp(boss.level().getHeight(Heightmap.Types.WORLD_SURFACE,col.getX(),col.getZ())-target.getY(),-5,4);
        }
        return heights;
    }
    static void draw(int[] heights,PoseStack stack,SubmitNodeCollector out) {
        if(heights==null)return;
        stack.pushPose();stack.translate(-.315,3.99,.99);stack.scale(.09f,.065f,.09f);
        out.submitCustomGeometry(stack,STONE,(pose,buf)->{
            for(int z=0;z<N;z++)for(int x=0;x<N;x++){
                int radial=(x-3)*(x-3)+(z-3)*(z-3),h=heights[z*N+x];
                if(radial>11 || h<=-5)continue;
                float b=-2.3f+(radial-6)*.27f;
                float[][] p={{x,h,z},{x+1,h,z},{x+1,h,z+1},{x,h,z+1},{x,b,z},{x+1,b,z},{x+1,b,z+1},{x,b,z+1}};
                int[][] faces={{3,2,1,0},{0,1,5,4},{1,2,6,5},{2,3,7,6},{3,0,4,7},{4,5,6,7}};
                for(int f=0;f<faces.length;f++)for(int k:faces[f]){
                    var v=p[k];int color=f==0?0xff9d83be:0xff564464;
                    buf.addVertex(pose,v[0],v[1],v[2]).setColor(color).setUv(.5f,.5f).setLight(LightCoordsUtil.FULL_BRIGHT)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setNormal(pose,0,1,0);
                }
            }
        });stack.popPose();
    }
}
