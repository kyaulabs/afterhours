package net.kyaulabs.hexagens;

import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import team.reborn.energy.api.base.SimpleEnergyItem;

/** All Void equipment uses the same Fabric energy component as machine charging inventories. */
public interface InfinityPower extends SimpleEnergyItem {
    @Override default long getEnergyCapacity(ItemStack stack){return 64000;}
    @Override default long getEnergyMaxInput(ItemStack stack){return 512;}
    @Override default long getEnergyMaxOutput(ItemStack stack){return 0;}
    default int bar(ItemStack stack){return Math.round(13f*getStoredEnergy(stack)/getEnergyCapacity(stack));}
    default void showCharge(ItemStack stack,Consumer<Component> lines){
        lines.accept(Hex.amount(getStoredEnergy(stack)+" / "+getEnergyCapacity(stack)+" E"));
    }
}
