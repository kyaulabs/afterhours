package net.kyaulabs.hexagens;

import java.util.function.Consumer;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import team.reborn.energy.api.base.SimpleEnergyItem;

/** All Void equipment uses the same Fabric energy component as machine charging inventories. */
public interface InfinityPower extends SimpleEnergyItem {
    static ItemLore lore(String item) {
        return new ItemLore(List.of(Component.translatable("lore.hexagens."+item).withStyle(ChatFormatting.GRAY)));
    }
    @Override default long getEnergyCapacity(ItemStack stack){return 64000;}
    @Override default long getEnergyMaxInput(ItemStack stack){return 512;}
    @Override default long getEnergyMaxOutput(ItemStack stack){return 0;}
    default int bar(ItemStack stack){
        long energy=getStoredEnergy(stack), capacity=getEnergyCapacity(stack);
        if (energy<=0) return 0;
        if (energy>=capacity) return 13;
        return Math.clamp(Math.round(13f*energy/capacity),1,12);
    }
    default void showCharge(ItemStack stack,Consumer<Component> lines){
        long stored=getStoredEnergy(stack), capacity=getEnergyCapacity(stack);
        long percent=stored*100/capacity;
        String charge=String.format(java.util.Locale.ROOT,"%,d / %,d E",stored,capacity);
        String fraction=stored>0 && percent==0 ? "<1%" : percent+"%";
        lines.accept(Component.translatable("tooltip.hexagens.charge",Hex.amount(charge),fraction).withStyle(ChatFormatting.GRAY));
    }
}
