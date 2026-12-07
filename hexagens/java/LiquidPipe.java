package net.kyaulabs.hexagens;

import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.blockgetter.v2.RenderDataBlockEntity;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;

public final class LiquidPipe extends PhasePipe implements EntityBlock {
    private static BlockEntityType<Glass> glassType;
    LiquidPipe(Properties p){super(p,Kind.LIQUID);}
    static void registerGlass(Block pipe){
        glassType=Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,Hexagens.id("liquid_sight_glass"),
                new BlockEntityType<>(Glass::new,Set.of(pipe)));
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new Glass(pos,state);}

    /** The last committed delivery through this cell. The two faces identify its actual path. */
    public record Flow(FluidVariant fluid,Direction inlet,Direction outlet) {}

    static void showRoute(ServerLevel level,Map<BlockPos,BlockPos> upstream,Direction source,
                          PhaseNetwork.Port destination,FluidVariant variant){
        var pos=destination.pos().relative(destination.side());
        var outlet=destination.side().getOpposite();
        while(pos!=null){
            var previous=upstream.get(pos);
            var inlet=previous==null?source:Direction.getNearest(previous.subtract(pos),source);
            if(level.getBlockEntity(pos) instanceof Glass glass)glass.show(level,new Flow(variant,inlet,outlet));
            pos=previous;
            outlet=inlet.getOpposite();
        }
    }

    public static final class Glass extends BlockEntity implements RenderDataBlockEntity {
        private static final int VISIBLE_TICKS=12;
        private volatile Flow flow;
        private long until;
        Glass(BlockPos pos,BlockState state){super(glassType,pos,state);}
        @Override public Flow getRenderData(){return flow;}
        private void show(ServerLevel level,Flow next){
            boolean idle=flow==null;
            until=level.getGameTime()+VISIBLE_TICKS;
            if(idle && getBlockState().getValue(SOURCE)==0)level.scheduleTick(worldPosition,getBlockState().getBlock(),VISIBLE_TICKS);
            if(!next.equals(flow)){
                flow=next;
                level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
            }
        }
        void expire(ServerLevel level,boolean passive){
            if(flow==null)return;
            long left=until-level.getGameTime();
            if(left<=0){
                flow=null;
                level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
            }else if(passive)level.scheduleTick(worldPosition,getBlockState().getBlock(),(int)left);
        }
        // Transport is instantaneous. Never save a cosmetic sample as pipe inventory.
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider registry){
            var tag=new CompoundTag();
            var f=flow;
            boolean visible=f!=null && level!=null && level.getGameTime()<until;
            tag.putBoolean("flowing",visible);
            if(visible){
                tag.store("fluid",FluidVariant.CODEC,registry.createSerializationContext(NbtOps.INSTANCE),f.fluid());
                tag.putInt("inlet",f.inlet().ordinal());
                tag.putInt("outlet",f.outlet().ordinal());
            }
            return tag;
        }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
        @Override protected void loadAdditional(ValueInput input){
            super.loadAdditional(input);
            Flow next=null;
            if(input.getBooleanOr("flowing",false)){
                var fluid=input.read("fluid",FluidVariant.CODEC).orElse(FluidVariant.blank());
                int in=input.getIntOr("inlet",-1),out=input.getIntOr("outlet",-1);
                if(!fluid.isBlank() && in>=0 && in<6 && out>=0 && out<6)
                    next=new Flow(fluid,Direction.values()[in],Direction.values()[out]);
            }
            if(!java.util.Objects.equals(flow,next)){
                flow=next;
                if(level!=null && level.isClientSide())level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
            }
        }
    }
}
