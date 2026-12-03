package net.kyaulabs.hexagens;

import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.TooltipDisplay;

public final class HexArmor extends Item implements EnergyGear {
    final EquipmentSlot slot;
    HexArmor(Properties properties,EquipmentSlot slot) {
        super(EnergyGear.cell(properties));
        this.slot=slot;
    }
    @Override public long getStoredEnergy(ItemStack stack){return HexSuit.get(stack,"charge");}
    @Override public void setStoredEnergy(ItemStack stack,long energy){HexSuit.put(stack,"charge",(int)Math.clamp(energy,0L,getEnergyCapacity(stack)));}
    @Override public long getEnergyCapacity(ItemStack stack){return HexSuit.capacity(stack);}
    @Override public boolean isBarVisible(ItemStack stack){return true;}
    @Override public int getBarWidth(ItemStack stack){return bar(stack);}
    @Override public int getBarColor(ItemStack stack){return Hex.ENERGY_COLOR;}
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,TooltipDisplay display,Consumer<Component> lines,TooltipFlag flags){
        showCharge(stack,lines);
    }
}
