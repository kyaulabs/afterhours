package net.kyaulabs.afterhours.mixin;

import net.kyaulabs.afterhours.EpochGates;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(CraftingMenu.class)
abstract class CraftingMenuMixin {
    // Both the inventory grid and the crafting table call this server-side result calculation.
    @Redirect(method = "slotChangedCraftingGrid", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble(Lnet/minecraft/world/item/crafting/RecipeInput;)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack afterhours$personalResult(CraftingRecipe recipe, RecipeInput input,
            AbstractContainerMenu menu, ServerLevel level, Player player, CraftingContainer grid,
            ResultContainer result, RecipeHolder<CraftingRecipe> selected) {
        return EpochGates.personalResult(player, recipe.assemble((CraftingInput)input));
    }
}
