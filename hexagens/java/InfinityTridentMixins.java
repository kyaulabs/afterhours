package net.kyaulabs.hexagens.mixin;

import net.kyaulabs.hexagens.InfinityTrident;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TridentItem.class)
abstract class InfinityTridentUseMixin {
    // Charge only after vanilla accepts the throw, before the pickup stack is copied.
    @ModifyArg(method = "releaseUsing", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;hurtWithoutBreaking(ILnet/minecraft/world/entity/player/Player;)V"))
    private int chargeThrow(int wear) {
        return (Object) this instanceof InfinityTrident ? InfinityTrident.THROW_COST : wear;
    }
}

@Mixin(ThrownTrident.class)
abstract class InfinityTridentProjectileMixin {
    @Inject(method = "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)V", at = @At("RETURN"))
    private void markThrow(Level level, LivingEntity owner, ItemStack pickup, CallbackInfo ci) {
        InfinityTrident.markProjectile((ThrownTrident) (Object) this, pickup);
    }

    @Inject(method = "<init>(Lnet/minecraft/world/level/Level;DDDLnet/minecraft/world/item/ItemStack;)V", at = @At("RETURN"))
    private void markLaunch(Level level, double x, double y, double z, ItemStack pickup, CallbackInfo ci) {
        InfinityTrident.markProjectile((ThrownTrident) (Object) this, pickup);
    }

    @ModifyConstant(method = "onHitEntity", constant = @Constant(floatValue = 8.0F))
    private float infinityDamage(float damage) {
        return InfinityTrident.isInfinity((ThrownTrident) (Object) this) ? InfinityTrident.THROW_DAMAGE : damage;
    }
}
