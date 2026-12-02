package net.kyaulabs.hexagens;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

public final class BorePortal extends Block {
    BorePortal(Properties props){super(props);}
    static BlockPos paired(ServerLevel surface,BlockPos bed){return new BlockPos(bed.getX(),96+bed.getY()-surface.getMinY(),bed.getZ());}
    static boolean canPair(ServerLevel surface,BlockPos bed){
        var v=surface.getServer().getLevel(Hexagens.VOID); if(v==null)return false;
        var p=paired(surface,bed);
        if(!v.isEmptyBlock(p) || !v.isEmptyBlock(p.above()) || !v.isEmptyBlock(p.above(2)))return false;
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){
            int r=x*x+z*z;
            if(r>17)continue;
            for(int d=0;d<1+(17-r)/6;d++){
                var state=v.getBlockState(p.offset(x,-d,z));
                if(!state.isAir() && !state.is(Hexagens.VOIDSTONE))return false;
            }
        }
        return true;
    }
    static boolean pair(ServerLevel surface,BlockPos bed) {
        if(!canPair(surface,bed))return false;
        var v=surface.getServer().getLevel(Hexagens.VOID); var p=paired(surface,bed);
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){
            int r=x*x+z*z;if(r>17)continue;
            int depth=1+(17-r)/6;
            for(int d=0;d<depth;d++){
                var at=p.offset(x,-d,z);
                if(v.isEmptyBlock(at))v.setBlockAndUpdate(at,Hexagens.VOIDSTONE.defaultBlockState());
            }
        }
        return v.setBlockAndUpdate(p,Hexagens.PORTAL.defaultBlockState());
    }
    @Override public void stepOn(Level world,BlockPos pos,BlockState state,Entity entity){
        if(world instanceof ServerLevel level && entity instanceof ServerPlayer player && !player.isPassenger()){
            if(player.isOnPortalCooldown()){player.setPortalCooldown(15);return;}
            boolean leaving=level.dimension().equals(Hexagens.VOID);
            var dest=level.getServer().getLevel(leaving?Level.OVERWORLD:Hexagens.VOID);
            if(dest==null)return;
            var at=leaving?new BlockPos(pos.getX(),dest.getMinY()+pos.getY()-96,pos.getZ()):paired(level,pos);
            if(!dest.getBlockState(at).is(Hexagens.PORTAL) || !dest.isEmptyBlock(at.above()) || !dest.isEmptyBlock(at.above(2)))return;
            player.setPortalCooldown(60);
            player.teleportTo(dest,at.getX()+.5,at.getY()+1.01,at.getZ()+.5,Set.of(),player.getYRot(),player.getXRot(),true);
            player.resetFallDistance();
        }
    }
}
