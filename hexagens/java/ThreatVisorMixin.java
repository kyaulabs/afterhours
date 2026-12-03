package net.kyaulabs.hexagens.mixin;

import net.kyaulabs.hexagens.Hex;
import net.kyaulabs.hexagens.HexSuit;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class ThreatVisorMixin {
    @Inject(method="shouldEntityAppearGlowing",at=@At("RETURN"),cancellable=true)
    private void hexagens$visorOutline(Entity entity, CallbackInfoReturnable<Boolean> result) {
        var viewer = Minecraft.getInstance().player;
        if (!result.getReturnValue() && viewer != null && entity instanceof Enemy
                && viewer.distanceToSqr(entity) <= 16 * 16 && HexSuit.paidInterval(viewer,Hex.THREAT))
            result.setReturnValue(true);
    }
}
