package net.kyaulabs.hexagens;

import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.transfer.v1.fluid.*;
import net.fabricmc.fabric.api.transfer.v1.storage.*;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import static net.kyaulabs.hexagens.SessionProbe.*;

/** Exercise a real, branched line, then photograph the same sight glass on each client. */
final class LiquidTrial {
    static final BlockPos MID=new BlockPos(4,150,-9);
    static final String[] SAMPLES={"water","lava","biofuel","empty"};
    private static final long BUCKET=81000;
    private int stage=-2,ticks;
    private Storage<FluidVariant> from,to;
    private FluidVariant variant;
    static Identifier fluidId(String sample){
        return Identifier.parse((sample.equals("biofuel")?"techreborn:":"minecraft:")+sample);
    }
    static LiquidPipe.Flow sample(net.minecraft.world.level.BlockGetter world,BlockPos pos){
        return ((LiquidPipe.Glass)world.getBlockEntity(pos)).getRenderData();
    }
    private void change(Storage<FluidVariant> tank,FluidVariant fluid,boolean insert){
        try(var tx=Transaction.openOuter()){
            long n=insert?tank.insert(fluid,BUCKET,tx):tank.extract(fluid,BUCKET,tx);
            check(n==BUCKET,"Sight glass tank amount "+fluid+" "+n);
            tx.commit();
        }
    }
    private static void camera(ServerPlayer p,ServerLevel l,double dx){
        p.closeContainer();p.setGameMode(GameType.SPECTATOR);
        p.teleportTo(l,MID.getX()+.5+dx,MID.getY()+1.27-p.getEyeHeight(),MID.getZ()-3.55,Set.of(),0,0,true);
        p.lookAt(Anchor.EYES,new Vec3(MID.getX()+.5,MID.getY()+.53,MID.getZ()+.5));
    }
    boolean tick(ServerLevel l,ServerPlayer p,ServerPlayer witness){
        ticks++;
        if(stage==-2){
            camera(p,l,-.46);if(witness!=null)camera(witness,l,.58);
            for(int x=-8;x<=8;x++)for(int z=-7;z<=5;z++)l.setBlockAndUpdate(MID.offset(x,-1,z),Hexagens.VOIDSTONE.defaultBlockState());
            var pipe=(PhasePipe)BuiltInRegistries.BLOCK.getValue(Hexagens.id("liquid_pipe"));
            var tank=BuiltInRegistries.BLOCK.getValue(Identifier.parse("energizedpower:fluid_tank_small"));
            for(int x:List.of(-2,2))l.setBlockAndUpdate(MID.offset(x,0,0),tank.defaultBlockState());
            var line=List.of(MID.west(),MID,MID.east(),MID.south());
            for(var pos:line)l.setBlockAndUpdate(pos,pipe.defaultBlockState());
            for(var pos:line)l.setBlockAndUpdate(pos,Block.updateFromNeighbourShapes(l.getBlockState(pos),l,pos));
            from=FluidStorage.SIDED.find(l,MID.west(2),Direction.EAST);
            to=FluidStorage.SIDED.find(l,MID.east(2),Direction.WEST);
            change(from,FluidVariant.of(Fluids.WATER),true);
            change(to,FluidVariant.of(Fluids.LAVA),true);
            var source=MID.west();
            l.setBlockAndUpdate(source,l.getBlockState(source).setValue(PhasePipe.SOURCE,Direction.WEST.ordinal()+1));
            l.scheduleTick(source,pipe,1);
            l.setBlockAndUpdate(MID.north().above(),Blocks.LIGHT.defaultBlockState());
            mark("fluid-test");stage=-1;ticks=0;return false;
        }
        if(stage==-1){
            check(sample(l,MID)==null,"A rejected transfer lit the tube");
            if(ticks<18)return false;
            change(to,FluidVariant.of(Fluids.LAVA),false);
            variant=FluidVariant.of(Fluids.WATER);stage=0;ticks=0;
        }
        String id=SAMPLES[stage];
        boolean empty=stage==3;
        var displayed=sample(l,MID);
        if(!empty)StorageUtil.move(to,from,variant::equals,BUCKET,null);
        check(sample(l,MID.south())==null,"The unused branch filled");
        if(empty?displayed!=null:displayed==null || !displayed.fluid().equals(variant))return false;
        if(!empty){
            for(var x:List.of(MID.west(),MID,MID.east())){
                var f=sample(l,x);
                check(f!=null && f.fluid().equals(variant) && f.inlet()==Direction.WEST && f.outlet()==Direction.EAST,
                        "Wrong sight glass variant or route at "+x);
            }
        }
        mark("fluid-ready-"+id);
        if(!has("fluid-"+id+"-HexTester") || witness!=null && !has("fluid-"+id+"-HexWitness"))return false;
        if(empty){
            System.out.println("AFTERHOURS_LIQUID_OK water lava techreborn:biofuel idle rejected-transfer dry-branch");
            return true;
        }
        change(from,variant,false);
        if(++stage<3){
            var fluid=BuiltInRegistries.FLUID.getValue(fluidId(SAMPLES[stage]));
            check(fluid!=Fluids.EMPTY,"Missing QA fluid "+SAMPLES[stage]);
            variant=FluidVariant.of(fluid);change(from,variant,true);
        }
        return false;
    }
}
