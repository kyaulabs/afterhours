package net.kyaulabs.hexagens.mixin;

import net.kyaulabs.hexagens.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class QuietStepMixin {
    @Inject(method="dampensVibrations",at=@At("HEAD"),cancellable=true)
    private void hexagens$quietStep(CallbackInfoReturnable<Boolean> result) {
        if((Object)this instanceof Player p && HexSuit.paidInterval(p,Hex.QUIET_STEP)) result.setReturnValue(true);
    }
}
