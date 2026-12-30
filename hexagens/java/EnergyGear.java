package net.kyaulabs.hexagens;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** A rechargeable piece of equipment. The battery is a power source, not wearable equipment. */
public interface EnergyGear extends InfinityPower {
    static Item.Properties cell(Item.Properties properties) {
        return properties.stacksTo(1).component(DataComponents.MAX_DAMAGE,null)
                .component(DataComponents.DAMAGE,null).component(DataComponents.REPAIRABLE,null);
    }

    static boolean isTool(ItemStack stack) {
        return stack.getItem() instanceof EnergyGear gear && !(gear instanceof HexArmor);
    }

    static boolean flatTool(ItemStack stack, Player owner) {
        return isTool(stack) && !((EnergyGear) stack.getItem()).hasEnergy(stack, owner, 1);
    }

    static boolean offline(ItemStack stack, LivingEntity wearer) {
        if (stack.getItem() instanceof HexArmor && wearer instanceof Player p)
            return HexSuit.charge(p)<=HexSuit.reserve(p);
        return stack.getItem() instanceof EnergyGear gear && !gear.hasEnergy(stack, wearer, 1);
    }

    default boolean hasEnergy(ItemStack stack, Entity holder, int amount) {
        long stored = getStoredEnergy(stack);
        return stored >= amount || holder instanceof Player player && InfinityBattery.availableForTools(player) >= amount - stored;
    }

    /** Spend on the server, using the held item's cell before the owner's battery reserve. */
    default boolean spendEnergy(ItemStack stack, Entity holder, int amount) {
        if (amount <= 0) return true;
        long stored = getStoredEnergy(stack);
        int local = (int) Math.min(stored, amount);
        int remainder = amount - local;
        if (remainder > 0) {
            if (!(holder instanceof ServerPlayer player) || InfinityBattery.availableForTools(player) < remainder) return false;
            InfinityBattery.supply(player, remainder);
        }
        if (local > 0) setStoredEnergy(stack, stored - local);
        return true;
    }

    default void wear(ItemStack stack, int amount, ServerPlayer owner) {
        if (amount<=0 || owner!=null && owner.hasInfiniteMaterials()) return;
        int draw=amount;
        if(this instanceof HexArmor armor && owner!=null && HexSuit.piece(owner,armor.slot)==stack) {
            draw=Math.min(amount,Math.max(0,HexSuit.charge(owner)-HexSuit.reserve(owner)));
            int local=(int)Math.min(draw,getStoredEnergy(stack));
            if (local>0) setStoredEnergy(stack,getStoredEnergy(stack)-local);
            if (draw>local) HexSuit.spend(owner,draw-local,false);
        } else if (this instanceof HexArmor) {
            long stored=getStoredEnergy(stack);
            if(stored>0) setStoredEnergy(stack,Math.max(0,stored-draw));
        } else {
            long stored = getStoredEnergy(stack);
            int available = stored >= draw || owner == null ? 0 : InfinityBattery.availableForTools(owner);
            spendEnergy(stack, owner, (int) Math.min(draw, stored + available));
        }
    }
}
