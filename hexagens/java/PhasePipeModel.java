package net.kyaulabs.hexagens.client;

import com.mojang.math.Quadrant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.*;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.model.FabricBlockStateModel;
import net.kyaulabs.hexagens.Hexagens;
import net.kyaulabs.hexagens.PhasePipe;
import net.kyaulabs.hexagens.LiquidPipe;
import net.fabricmc.fabric.api.blockgetter.v2.FabricBlockGetter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Only a pipe face coupled to external hardware carries its terminal fitting. */
final class PhasePipeModel extends WrapperBlockStateModel {
    private static final Direction[] FACES=Direction.values();
    private final EnumMap<Direction,ExtraModelKey<BlockStateModel>> terminals;

    private PhasePipeModel(BlockStateModel body,EnumMap<Direction,ExtraModelKey<BlockStateModel>> terminals){
        super(body);
        this.terminals=terminals;
    }

    static void register(){
        ModelLoadingPlugin.register(ctx->{
            var models=new HashMap<String,EnumMap<Direction,ExtraModelKey<BlockStateModel>>>();
            for(String pipe:List.of("item_pipe","liquid_pipe","energy_pipe","interface_pipe")){
                var ends=new EnumMap<Direction,ExtraModelKey<BlockStateModel>>(Direction.class);
                var sprite=Hexagens.id("block/"+pipe+"_terminal");
                for(Direction face:FACES){
                    var base=Variant.SimpleModelState.DEFAULT;
                    var turn=switch(face){
                        case NORTH -> base;
                        case EAST -> base.withY(Quadrant.R90);
                        case SOUTH -> base.withY(Quadrant.R180);
                        case WEST -> base.withY(Quadrant.R270);
                        case UP -> base.withX(Quadrant.R270);
                        case DOWN -> base.withX(Quadrant.R90);
                    };
                    ExtraModelKey<BlockStateModel> key=ExtraModelKey.create(()->pipe+"/"+face.getName());
                    ctx.addModel(key,SimpleUnbakedExtraModel.blockStateModel(sprite,turn.asModelState()));
                    ends.put(face,key);
                }
                models.put(pipe,ends);
            }
            ctx.modifyBlockModelAfterBake().register((body,context)->{
                var block=context.state().getBlock();
                if(!(block instanceof PhasePipe))return body;
                return new PhasePipeModel(body,models.get(BuiltInRegistries.BLOCK.getKey(block).getPath()));
            });
        });
    }

    private static int endpoints(BlockAndTintGetter world,BlockPos pos,BlockState state){
        int mask=0;
        for(var face:FACES){
            if(!state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(face)))continue;
            var neighbor=world.getBlockState(pos.relative(face));
            if(!neighbor.isAir() && !(neighbor.getBlock() instanceof PhasePipe))mask|=1<<face.ordinal();
        }
        return mask;
    }

    @Override public void emitQuads(QuadEmitter out,BlockAndTintGetter world,BlockPos pos,BlockState state,
                                    RandomSource random,Predicate<Direction> cull){
        super.emitQuads(out,world,pos,state,random,cull);
        if(state.getBlock() instanceof LiquidPipe && ((FabricBlockGetter)world).getBlockEntityRenderData(pos) instanceof LiquidPipe.Flow flow)
            LiquidColumn.emit(out,world,pos,flow);
        int ends=endpoints(world,pos,state);
        if(ends==0)return;
        var manager=(FabricModelManager)Minecraft.getInstance().getModelManager();
        for(var face:FACES){
            if((ends & (1<<face.ordinal()))==0)continue;
            var model=manager.getModel(terminals.get(face));
            ((FabricBlockStateModel)model).emitQuads(out,world,pos,state,random,cull);
        }
    }

    private record Geometry(Object body,int ends) {}
    @Override public Object createGeometryKey(BlockAndTintGetter world,BlockPos pos,BlockState state,RandomSource random){
        // Fluid variants can be component- and biome-tinted. Mesh the current snapshot at this position.
        if(state.getBlock() instanceof LiquidPipe)return null;
        Object body=super.createGeometryKey(world,pos,state,random);
        return body==null?null:new Geometry(body,endpoints(world,pos,state));
    }
}
