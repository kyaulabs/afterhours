package net.kyaulabs.hexagens;

import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Unit;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

final class InfinityBow extends BowItem implements InfinityPower {
    InfinityBow(Properties p){super(p.durability(384).enchantable(1).component(DataComponents.UNBREAKABLE,Unit.INSTANCE)
            .component(DataComponents.LORE,InfinityPower.lore("infinity_bow")));}
    @Override protected Projectile createProjectile(Level world,LivingEntity archer,ItemStack bow,ItemStack ammo,boolean critical) {
        var shot=super.createProjectile(world,archer,bow,ammo,critical);
        if (shot instanceof AbstractArrow arrow) {
            boolean powered=tryUseEnergy(bow,80);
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
        lines.accept(Component.translatable("tooltip.hexagens.infinity_bow",Hex.amount("80 E")));
    }
}
