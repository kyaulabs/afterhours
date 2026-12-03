package net.kyaulabs.afterhours.mixin;

import java.lang.ref.WeakReference;
import java.util.Optional;
import net.kyaulabs.afterhours.EpochGates;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RecipeCache.class)
abstract class RecipeCacheMixin {
    @Shadow private WeakReference<RecipeManager> cachedRecipeManager;
    @Unique private int afterhours$lastRank = -1;

    @Inject(method = "get", at = @At("HEAD"))
    private void afterhours$refresh(ServerLevel level, CraftingInput input,
            CallbackInfoReturnable<Optional<RecipeHolder<CraftingRecipe>>> result) {
        int rank = EpochGates.workshopRank(level);
        if (afterhours$lastRank != rank) {
            // Let vanilla invalidate its cached hits and misses on its next manager check.
            cachedRecipeManager.clear();
            afterhours$lastRank = rank;
        }
    }
}
