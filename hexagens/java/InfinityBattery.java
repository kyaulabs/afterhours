package net.kyaulabs.hexagens;

import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.TooltipDisplay;

public final class InfinityBattery extends Item implements InfinityPower {
    public static final int CAPACITY=256000;
    InfinityBattery(Properties p){super(p.stacksTo(1));}
    @Override public long getEnergyCapacity(ItemStack stack){return CAPACITY;}
    static boolean ready(ItemStack stack){
        return stack.is(Hexagens.BATTERY) && (Hexagens.BATTERY.getStoredEnergy(stack)==CAPACITY || HexSuit.get(stack,"reserve_ready")!=0);
    }
    static int available(Player owner) {
        int total=0;
        for(var stack:owner.getInventory().getNonEquipmentItems()) if(ready(stack))total+=Hexagens.BATTERY.getStoredEnergy(stack);
        var off=owner.getOffhandItem();
        return total+(ready(off)?(int)Hexagens.BATTERY.getStoredEnergy(off):0);
    }
    static int availableForTools(Player owner) {
        int carried = available(owner);
        if (carried == 0) return 0;
        int recall = HexSuit.reserve(owner);
        return recall == 0 ? carried : carried - Math.clamp(recall - HexSuit.wornCharge(owner), 0, carried);
    }
    public static int readyCapacity(Player owner) {
        int capacity=ready(owner.getOffhandItem())?CAPACITY:0;
        for(var stack:owner.getInventory().getNonEquipmentItems()) if (ready(stack)) capacity+=CAPACITY;
        return capacity;
    }
    static void supply(Player owner,int requested) {
        for(var stack:owner.getInventory().getNonEquipmentItems()){
            if(requested<=0)return;
            requested-=draw(stack,requested);
        }
        if(requested>0)draw(owner.getOffhandItem(),requested);
    }
    private static int draw(ItemStack stack,int needed){
        if(!ready(stack))return 0;
        long old=Hexagens.BATTERY.getStoredEnergy(stack);
        int used=(int)Math.min(old,needed);
        Hexagens.BATTERY.setStoredEnergy(stack,old-used);
        HexSuit.put(stack,"reserve_ready",old>used?1:0);
        return used;
    }
    @Override public boolean isBarVisible(ItemStack stack){return true;}
    @Override public int getBarWidth(ItemStack stack){return bar(stack);}
    @Override public int getBarColor(ItemStack stack){return Hex.ENERGY_COLOR;}
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,TooltipDisplay display,Consumer<Component> lines,TooltipFlag flags){
        showCharge(stack,lines);
        lines.accept(Component.translatable(ready(stack)?"tooltip.hexagens.reserve_ready":"tooltip.hexagens.reserve_fill"));
    }
}
