package net.kyaulabs.hexagens;

import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

final class InfinityBow extends BowItem implements EnergyGear {
    private static final int ARC_COST=80;
    InfinityBow(Properties p){super(p.stacksTo(1).enchantable(1)
            .component(DataComponents.LORE,InfinityPower.lore("infinity_bow")));}
    @Override public InteractionResult use(Level level,Player player,InteractionHand hand) {
        return hasEnergy(player.getItemInHand(hand),player,1) ? super.use(level,player,hand) : InteractionResult.PASS;
    }
    @Override public boolean releaseUsing(ItemStack bow,Level level,LivingEntity archer,int remaining) {
        int cost = hasEnergy(bow,archer,ARC_COST) ? ARC_COST : 1;
        if (!hasEnergy(bow,archer,1) || !super.releaseUsing(bow,level,archer,remaining)) return false;
        if (!level.isClientSide()) spendEnergy(bow,archer,cost);
        return true;
    }
    @Override protected int getDurabilityUse(ItemStack arrow){return 0;} // Bill the completed shot once, including its normal wear.
    @Override protected Projectile createProjectile(Level world,LivingEntity archer,ItemStack bow,ItemStack ammo,boolean critical) {
        var shot=super.createProjectile(world,archer,bow,ammo,critical);
        if (shot instanceof AbstractArrow arrow) {
            boolean powered=hasEnergy(bow,archer,ARC_COST);
            arrow.setBaseDamage(powered?24:12);
            if (powered && world instanceof net.minecraft.server.level.ServerLevel server)
                server.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,shot.getX(),shot.getY(),shot.getZ(),6,.13,.1,.13,.12);
            if (powered && arrow instanceof Arrow tipped) tipped.addEffect(new MobEffectInstance(MobEffects.GLOWING,200));
        }
        return shot;
    }
    @Override public boolean isBarVisible(ItemStack stack){return true;}
    @Override public int getBarWidth(ItemStack stack){return bar(stack);}
    @Override public int getBarColor(ItemStack stack){return Hex.ENERGY_COLOR;}
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,TooltipDisplay display,Consumer<Component> lines,TooltipFlag flags){
        showCharge(stack,lines);
        lines.accept(Component.translatable("tooltip.hexagens.infinity_bow",Hex.amount("1 E"),Hex.amount(ARC_COST+" E")));
    }
}
