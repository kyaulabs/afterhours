package net.kyaulabs.afterhours.mixin;

import net.kyaulabs.afterhours.EpochGates;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(SmithingMenu.class)
abstract class SmithingMenuMixin extends ItemCombinerMenu {
    private SmithingMenuMixin(MenuType<?> type, int id, Inventory inventory, ContainerLevelAccess access,
                              ItemCombinerMenuSlotDefinition slots) {
        super(type, id, inventory, access, slots);
    }

    @ModifyArg(method = "lambda$createResult$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/ResultContainer;setItem(ILnet/minecraft/world/item/ItemStack;)V"), index = 1)
    private ItemStack afterhours$result(ItemStack stack) {
        return EpochGates.personalResult(player, stack);
    }
}
