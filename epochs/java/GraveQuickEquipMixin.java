package net.kyaulabs.afterhours.mixin;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import eu.pb4.graves.grave.Grave;
import net.kyaulabs.afterhours.GraveRecovery;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Grave.class, remap = false)
abstract class GraveQuickEquipMixin {
    @Inject(method = "quickEquip", at = @At("HEAD"))
    private void afterhours$countGear(ServerPlayer player, CallbackInfo ci, @Share("before") LocalIntRef before) {
        var grave = (Grave)(Object)this;
        if (grave.isOwner(player)) before.set(GraveRecovery.remainingItems(grave));
    }

    // Both equipment passes have finished here. XP, expiry and item drops happen afterwards.
    @Inject(method = "quickEquip", at = @At(value = "INVOKE",
            target = "Leu/pb4/graves/other/GraveUtils;grandExperience(Lnet/minecraft/world/entity/player/Player;I)V"))
    private void afterhours$creditGear(ServerPlayer player, CallbackInfo ci, @Share("before") LocalIntRef before) {
        GraveRecovery.checkTransfer((Grave)(Object)this, player, before.get());
    }
}
