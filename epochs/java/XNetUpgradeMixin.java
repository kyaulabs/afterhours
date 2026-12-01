package net.kyaulabs.afterhours.mixin;

import net.kyaulabs.afterhours.EpochGates;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "mcjty.xnet.modules.various.items.ConnectorUpgradeItem", remap = false)
abstract class XNetUpgradeMixin {
    // Applying a loose upgrade transforms the placed connector without consulting a recipe.
    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void afterhours$upgrade(UseOnContext use, CallbackInfoReturnable<InteractionResult> result) {
        if (!(use.getLevel() instanceof ServerLevel level)) return;
        var item = use.getItemInHand();
        var player = use.getPlayer();
        if (!EpochGates.workshopAllows(level, item) || (player != null && EpochGates.personalResult(player, item).isEmpty()))
            result.setReturnValue(InteractionResult.FAIL);
    }
}
