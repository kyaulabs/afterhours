package net.kyaulabs.afterhours.mixin;

import com.jaquadro.minecraft.storagedrawers.util.CompactingHelper;
import net.kyaulabs.afterhours.EpochGates;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CompactingHelper.class, remap = false)
abstract class CompactingDrawerMixin {
    @Shadow @Final private Level world;

    // Drawers also discover conversions through their own tier registry.
    @Inject(method = {"findHigherTier", "findLowerTier"}, at = @At("RETURN"), cancellable = true)
    private void afterhours$checkTier(ItemStack input, CallbackInfoReturnable<CompactingHelper.Result> result) {
        var output = result.getReturnValue().getStack();
        if (!output.isEmpty() && world instanceof ServerLevel server && !EpochGates.workshopAllows(server, output))
            result.setReturnValue(new CompactingHelper.Result(ItemStack.EMPTY, 0));
    }
}
