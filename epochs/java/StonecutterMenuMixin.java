package net.kyaulabs.afterhours.mixin;

import net.kyaulabs.afterhours.EpochGates;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StonecutterMenu.class)
abstract class StonecutterMenuMixin {
    @Unique private Player afterhours$player;

    @Inject(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V", at = @At("RETURN"))
    private void afterhours$owner(int id, Inventory inventory, ContainerLevelAccess access, CallbackInfo ci) {
        afterhours$player = inventory.player;
    }

    @ModifyArg(method = "lambda$setupResultSlot$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/Slot;set(Lnet/minecraft/world/item/ItemStack;)V"), index = 0)
    private ItemStack afterhours$result(ItemStack stack) {
        return EpochGates.personalResult(afterhours$player, stack);
    }
}
