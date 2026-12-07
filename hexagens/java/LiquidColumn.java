package net.kyaulabs.hexagens.client;

import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.kyaulabs.hexagens.LiquidPipe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;

/** A half-full channel within the glass, following only the faces that carried this delivery. */
final class LiquidColumn {
    private static final Direction[] FACES=Direction.values();
    private static final float LOW=6.5f/16, HIGH=9.5f/16, SURFACE=7.94f/16;
    static void emit(QuadEmitter out,BlockAndTintGetter world,BlockPos pos,LiquidPipe.Flow flow){
        var fluid=flow.fluid().getFluid().defaultFluidState();
        var model=Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid);
        int color=FluidVariantRendering.getColor(flow.fluid(),world,pos);
        if((color>>>24)==0)color|=0xff000000;
        int light=fluid.createLegacyBlock().getLightEmission();
        int open=(1<<flow.inlet().ordinal())|(1<<flow.outlet().ordinal());
        box(out,model,color,light,LOW,LOW,LOW,HIGH,SURFACE,HIGH,open,flow.outlet());
        for(var face:FACES){
            if((open & (1<<face.ordinal()))==0)continue;
            float x=LOW,y=LOW,z=LOW,X=HIGH,Y=SURFACE,Z=HIGH;
            switch(face){
                case WEST->{x=0;X=LOW;} case EAST->{x=HIGH;X=1;}
                case NORTH->{z=0;Z=LOW;} case SOUTH->{z=HIGH;Z=1;}
                case DOWN->{y=0;Y=LOW;} case UP->{y=SURFACE;Y=1;}
            }
            int hidden=(1<<face.ordinal())|(1<<face.getOpposite().ordinal());
            box(out,model,color,light,x,y,z,X,Y,Z,hidden,face==flow.inlet()?face.getOpposite():face);
        }
    }
    private static void box(QuadEmitter out,FluidModel model,int color,int light,float x,float y,float z,
                            float X,float Y,float Z,int hidden,Direction travel){
        for(var face:FACES){
            if((hidden & (1<<face.ordinal()))!=0)continue;
            switch(face){
                case UP->out.square(face,x,1-Z,X,1-z,1-Y);
                case DOWN->out.square(face,x,z,X,Z,y);
                case EAST->out.square(face,1-Z,y,1-z,Y,1-X);
                case WEST->out.square(face,z,y,Z,Y,x);
                case SOUTH->out.square(face,x,y,X,Y,1-Z);
                case NORTH->out.square(face,1-X,y,1-x,Y,z);
            }
            out.cullFace(null);
            for(int i=0;i<4;i++){
                float u=face.getAxis()==Direction.Axis.X?out.z(i):out.x(i);
                float v=face.getAxis()==Direction.Axis.Y?out.z(i):out.y(i);
                if(face.getAxis()!=travel.getAxis()){
                    u=face.getAxis()==Direction.Axis.Y?(travel.getAxis()==Direction.Axis.X?out.z(i):out.x(i)):
                      travel.getAxis()==Direction.Axis.Y?u:out.y(i);
                    v=out.x(i)*travel.getStepX()+out.y(i)*travel.getStepY()+out.z(i)*travel.getStepZ();
                    if(v<0)v+=1;
                }
                out.uv(i,u*.75f,1-v*.75f).color(i,color);
            }
            out.materialBake(model.flowingMaterial(),MutableQuadView.BAKE_NORMALIZED);
            out.chunkLayer(model.layer()).minLightmap(LightCoordsUtil.pack(light,0));
            out.emit();
        }
    }
}
