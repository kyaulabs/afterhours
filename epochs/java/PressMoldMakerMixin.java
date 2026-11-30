package net.kyaulabs.afterhours.mixin;

import net.kyaulabs.afterhours.EpochGates;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "me.jddev0.ep.block.entity.PressMoldMakerBlockEntity", remap = false)
abstract class PressMoldMakerMixin {
    // This machine accepts a recipe ID from its menu and never calls getRecipeFor.
    @Inject(method = "craftItem", at = @At("HEAD"), cancellable = true)
    private void afterhours$mold(Identifier id, CallbackInfo action) {
        if (!(((BlockEntity)(Object)this).getLevel() instanceof ServerLevel level)) return;
        var recipe = level.recipeAccess().byKey(ResourceKey.create(Registries.RECIPE, id));
        if (recipe.isEmpty()) return;
        var mold = recipe.get().value();
        if (Identifier.parse("energizedpower:press_mold_maker").equals(BuiltInRegistries.RECIPE_TYPE.getKey(mold.getType()))
                && !EpochGates.workshopAllows(level, mold.assemble(null))) action.cancel();
    }
}
