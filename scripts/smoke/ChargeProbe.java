import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.kyaulabs.hexagens.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import team.reborn.energy.api.EnergyStorage;

/** Exercise the exposed API and let the real floor tick decide who receives energy. */
final class ChargeProbe {
    private final BlockPos pos;
    private final EnergyStorage input;
    private int ticks;
    ChargeProbe(ServerPlayer p,BlockPos pos) {
        this.pos=pos;
        var w=p.level();
        for(int x=-3;x<=3;x++)for(int z=-4;z<=3;z++)
            w.setBlockAndUpdate(pos.offset(x,-1,z),Blocks.POLISHED_DEEPSLATE.defaultBlockState());
        w.setBlockAndUpdate(pos,Hexagens.STATION.defaultBlockState());
        p.teleportTo(w,pos.getX()+1.32,pos.getY(),pos.getZ()-1.56,java.util.Set.of(),21.7f,33.4f,true);
        for(var slot:Hexagens.SUIT.keySet()) p.setItemSlot(slot,new ItemStack(Hexagens.SUIT.get(slot)));
        p.getInventory().setItem(8,new ItemStack(Hexagens.SUIT.get(EquipmentSlot.FEET)));
        p.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Hexagens.SUIT.get(EquipmentSlot.CHEST)));
        input=EnergyStorage.SIDED.find(w,pos,Direction.DOWN);
        check(input!=null && !input.supportsExtraction(),"Station missing input-only capability");
        for(var side:Direction.values())check(EnergyStorage.SIDED.find(w,pos,side)==input,"Disconnected face "+side);
        try(var tx=Transaction.openOuter()){check(input.insert(777,tx)==777,"Rejected test charge");}
        check(input.getAmount()==0,"Rolled-back charge persisted");
        try(var tx=Transaction.openOuter()){input.insert(4096,tx);tx.commit();}
        var be=w.getBlockEntity(pos);
        var saved=be.saveWithFullMetadata(w.registryAccess());
        var reload=BlockEntity.loadStatic(pos,w.getBlockState(pos),saved,w.registryAccess());
        check(reload!=null && reload.saveCustomOnly(w.registryAccess()).getLongOr("energy",-1)==4096,"Buffer did not persist");
    }
    boolean tick(ServerPlayer p) {
        ticks++;
        if(ticks==100) {
            check(HexSuit.charge(p)==0 && input.getAmount()==4096,"Station charged a nearby player");
            p.teleportTo(pos.getX()+.5,pos.getY()+3/16.0,pos.getZ()+.5);
        }
        if(ticks<117)return false;
        int total=HexSuit.charge(p);
        check(total>0 && total<=128*(ticks-100) && total+input.getAmount()==4096,"Station lost energy or exceeded 128 E/t");
        for(var slot:Hexagens.SUIT.keySet())check(HexSuit.get(HexSuit.piece(p,slot),"charge")>0,"Skipped "+slot);
        check(HexSuit.get(p.getInventory().getItem(8),"charge")==0 && HexSuit.get(p.getOffhandItem(),"charge")==0,
                "Charged carried gear");
        // A push into the station must debit precisely the same Fabric units at the other end.
        var w=p.level();
        var battery=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(
                net.minecraft.resources.Identifier.parse("energizedpower:creative_battery_box"));
        w.setBlockAndUpdate(pos.east(),battery.defaultBlockState());
        var source=EnergyStorage.SIDED.find(w,pos.east(),Direction.WEST);
        long before=input.getAmount();
        try(var tx=Transaction.openOuter()){
            check(source!=null && source.supportsExtraction(),"Battery has no output");
            long sent=source.extract(256,tx);
            check(sent==256 && input.insert(sent,tx)==sent,"Fabric battery-to-station transfer mismatch");
            tx.commit();
        }
        check(input.getAmount()==before+256,"Battery transfer was not 1:1");
        System.out.println("AFTERHOURS_CHARGING_STATION_OK worn="+total+" E buffer="+input.getAmount()+" E");
        return true;
    }
    private static void check(boolean test,String message){if(!test)throw new IllegalStateException(message);}
}
