package net.kyaulabs.afterhours.mixin;

import net.kyaulabs.afterhours.EpochGates;

import java.util.stream.Stream;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RecipeMap.class)
abstract class RecipeMapMixin {
    @Inject(method = "getRecipesFor", at = @At("RETURN"), cancellable = true)
    private <I extends RecipeInput, T extends Recipe<I>> void afterhours$matching(
            RecipeType<T> type, I input, Level level, CallbackInfoReturnable<Stream<RecipeHolder<T>>> result) {
        result.setReturnValue(result.getReturnValue().filter(holder -> EpochGates.available(holder.value(), input, level)));
    }
}
