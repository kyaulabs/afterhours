package net.kyaulabs.afterhours.mixin;

import net.kyaulabs.afterhours.EpochGates;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "reborncore.common.recipes.RecipeCrafter", remap = false)
abstract class RebornCrafterMixin {
    @Shadow public BlockEntity blockEntity;

    // Reborn Core checks every primary and secondary product before starting the job.
    @Inject(method = "canFitOutput", at = @At("HEAD"), cancellable = true)
    private void afterhours$output(ItemStack output, int slot, CallbackInfoReturnable<Boolean> result) {
        if (blockEntity.getLevel() instanceof ServerLevel level && !EpochGates.workshopAllows(level, output))
            result.setReturnValue(false);
    }
}
