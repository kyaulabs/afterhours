package net.kyaulabs.afterhours.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Comparator;
import java.util.Optional;
import net.kyaulabs.afterhours.EpochGates;

import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(RecipeManager.class)
abstract class RecipeManagerMixin {
    @Shadow private RecipeMap recipes;

    // BCLib selects its preferred match directly from byType(), bypassing RecipeMap.getRecipesFor.
    @WrapMethod(method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;")
    private <I extends RecipeInput, T extends Recipe<I>> Optional<RecipeHolder<T>> afterhours$preferred(
            RecipeType<T> type, I input, Level level, Operation<Optional<RecipeHolder<T>>> original) {
        var preferred = original.call(type, input, level);
        if (preferred.isEmpty() || EpochGates.available(preferred.get().value(), input, level)) return preferred;
        // Preserve BCLib's ordering among the remaining unlocked alternatives.
        return recipes.getRecipesFor(type, input, level).min(Comparator
                .comparing((RecipeHolder<T> holder) -> holder.id().identifier().getNamespace().equals("minecraft"))
                .thenComparing(holder -> holder.id().identifier().getNamespace())
                .thenComparing(holder -> holder.id().identifier().getPath()));
    }

    // Vanilla's cached match skips RecipeMap. Fall back to the filtered lookup if it is locked.
    @Redirect(method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/crafting/RecipeHolder;)Ljava/util/Optional;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/crafting/Recipe;matches(Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;)Z"))
    private <I extends RecipeInput> boolean afterhours$cached(Recipe<I> recipe, I input, Level level) {
        return recipe.matches(input, level) && EpochGates.available(recipe, input, level);
    }
}
