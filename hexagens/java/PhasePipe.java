package net.kyaulabs.hexagens;

import java.util.*;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import team.reborn.energy.api.EnergyStorage;

public class PhasePipe extends PipeBlock {
    enum Kind { ITEM, LIQUID, ENERGY, INTERFACE }
    static final IntegerProperty SOURCE=IntegerProperty.create("source",0,6);
    final Kind kind;
    PhasePipe(Properties p,Kind kind){
        super(4,p);this.kind=kind;
        var state=defaultBlockState().setValue(SOURCE,0);
        for(var prop:PROPERTY_BY_DIRECTION.values()) state=state.setValue(prop,false);
        registerDefaultState(state);
    }
    static void register(){
        for(var type:Kind.values()){
            var id=type.name().toLowerCase(Locale.ROOT)+"_pipe";
            var block=Hexagens.block(id,p->{
                p.strength(2).noOcclusion().sound(SoundType.COPPER);
                return type==Kind.LIQUID?new LiquidPipe(p):new PhasePipe(p,type);
            });
            Hexagens.item(id,p->new BlockItem(block,p.useBlockDescriptionPrefix()));
            if(type==Kind.LIQUID)LiquidPipe.registerGlass(block);
            if(type==Kind.INTERFACE) ItemStorage.SIDED.registerForBlocks((world,pos,state,be,side)->
                    world instanceof ServerLevel server ? new PhaseWarehousePort(server,pos) : null,block);
        }
    }
    boolean warehouse(){return kind==Kind.ITEM || kind==Kind.INTERFACE;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){
        for(var prop:PROPERTY_BY_DIRECTION.values()) b.add(prop);
        b.add(SOURCE);
    }
    boolean hasPort(Level world,BlockPos at,Direction side){
        return switch(kind){
            case ITEM,INTERFACE -> ItemStorage.SIDED.find(world,at,side)!=null;
            case LIQUID -> FluidStorage.SIDED.find(world,at,side)!=null;
            case ENERGY -> EnergyStorage.SIDED.find(world,at,side)!=null;
        };
    }
    private boolean links(LevelReader level,BlockPos pos,Direction side,BlockState neighbor){
        if(neighbor.getBlock() instanceof PhasePipe pipe) return warehouse() && pipe.warehouse() || pipe.kind==kind;
        return neighbor.getBlock() instanceof PhaseHardware && warehouse() || neighbor.hasBlockEntity()
                || level instanceof Level world && hasPort(world,pos,side);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
        var state=defaultBlockState();
        for(var d:Direction.values()) state=state.setValue(PROPERTY_BY_DIRECTION.get(d),links(ctx.getLevel(),ctx.getClickedPos().relative(d),d.getOpposite(),ctx.getLevel().getBlockState(ctx.getClickedPos().relative(d))));
        return state;
    }
    @Override protected BlockState updateShape(BlockState s,LevelReader l,ScheduledTickAccess ticks,BlockPos p,Direction d,BlockPos other,BlockState neighbor,RandomSource random){
        return s.setValue(PROPERTY_BY_DIRECTION.get(d),links(l,other,d.getOpposite(),neighbor));
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter world,BlockPos pos,CollisionContext context){
        Direction end=null;
        for(var face:Direction.values()){
            if(!state.getValue(PROPERTY_BY_DIRECTION.get(face)))continue;
            if(end!=null)return super.getShape(state,world,pos,context);
            end=face;
        }
        // A dead-end section keeps its full straight housing and open mouth.
        if(end!=null)state=state.setValue(PROPERTY_BY_DIRECTION.get(end.getOpposite()),true);
        return super.getShape(state,world,pos,context);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level l,BlockPos p,Player player,BlockHitResult hit){
        if(!(l instanceof ServerLevel world) || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        if(kind==Kind.INTERFACE){Hexagens.say(sp,"Machine return to Phase Rack");return InteractionResult.SUCCESS;}
        int old=state.getValue(SOURCE), next=0;
        if(!player.isShiftKeyDown()){
            for(int i=old;i<6;i++){
                var d=Direction.values()[i];
                var at=p.relative(d);
                if(!world.hasChunkAt(at))continue;
                if(hasPort(world,at,d.getOpposite())){next=i+1;break;}
            }
        }
        world.setBlock(p,state.setValue(SOURCE,next),Block.UPDATE_ALL);
        if(next!=0) world.scheduleTick(p,this,1);
        Hexagens.say(sp,next==0?"Passive connection":"Extract from "+Direction.values()[next-1].getName());
        return InteractionResult.SUCCESS;
    }
    @Override protected void tick(BlockState s,ServerLevel l,BlockPos p,RandomSource random){
        int source=s.getValue(SOURCE);
        if(kind==Kind.LIQUID && l.getBlockEntity(p) instanceof LiquidPipe.Glass glass)glass.expire(l,source==0);
        if(source==0)return;
        l.scheduleTick(p,this,5);
        Direction dir=Direction.values()[source-1];
        var input=p.relative(dir);
        if(!l.hasChunkAt(input)) return;
        Map<BlockPos,BlockPos> upstream=kind==Kind.LIQUID?new HashMap<>():null;
        var routes=PhaseNetwork.pipeOutputs(l,p,this,upstream);
        if(routes.isEmpty())return;
        // Rotate the first destination so permanently hungry machines share a line.
        int start=Math.floorMod(l.getGameTime()/5,routes.size());
        for(int i=0;i<routes.size();i++){
            var end=routes.get((start+i)%routes.size());
            if(end.pos().equals(input))continue;
            var side=dir.getOpposite();
            switch(kind){
                case ITEM->{
                    var from=ItemStorage.SIDED.find(l,input,side);
                    var to=ItemStorage.SIDED.find(l,end.pos(),end.side());
                    if(from!=null && to!=null && StorageUtil.move(from,to,v->true,16,null)>0)return;
                }
                case LIQUID->{
                    var from=FluidStorage.SIDED.find(l,input,side);
                    var to=FluidStorage.SIDED.find(l,end.pos(),end.side());
                    if(from==null || to==null || from==to)continue;
                    for(var view:from.nonEmptyViews()){
                        var variant=view.getResource();
                        if(!variant.isBlank() && StorageUtil.move(from,to,variant::equals,81000,null)>0){
                            LiquidPipe.showRoute(l,upstream,dir,end,variant);
                            return;
                        }
                    }
                }
                case ENERGY->{
                    var from=EnergyStorage.SIDED.find(l,input,side);
                    var to=EnergyStorage.SIDED.find(l,end.pos(),end.side());
                    if(from==null || to==null || from==to)continue;
                    try(var tx=Transaction.openOuter()){
                        long amount;
                        try(var test=tx.openNested()){amount=from.extract(32768,test);}
                        long accepted=to.insert(amount,tx);
                        if(accepted>0 && from.extract(accepted,tx)==accepted){tx.commit();return;}
                    }
                }
                default->{}
            }
        }
    }
}
