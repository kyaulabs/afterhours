package net.kyaulabs.afterhours.mixin;

import net.kyaulabs.afterhours.EpochGates;

import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(RecipeManager.class)
abstract class RecipeManagerMixin {
    // Vanilla's cached match skips RecipeMap. Fall back to the filtered lookup if it is locked.
    @Redirect(method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/crafting/RecipeHolder;)Ljava/util/Optional;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/crafting/Recipe;matches(Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;)Z"))
    private <I extends RecipeInput> boolean afterhours$cached(Recipe<I> recipe, I input, Level level) {
        return recipe.matches(input, level) && EpochGates.available(recipe, input, level);
    }
}
