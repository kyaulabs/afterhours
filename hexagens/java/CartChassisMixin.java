package net.kyaulabs.hexagens.mixin;

import net.kyaulabs.hexagens.InfinitumCart;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.gamerules.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VehicleEntity.class)
abstract class CartChassisMixin {
    @Inject(method="destroy(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/Item;)V",at=@At("HEAD"))
    private void dropChassis(ServerLevel level, Item body, CallbackInfo ci) {
        if ((Object)this instanceof AbstractMinecart cart && !(cart instanceof InfinitumCart)
                && InfinitumCart.equipped(cart) && level.getGameRules().get(GameRules.ENTITY_DROPS))
            cart.spawnAtLocation(level,InfinitumCart.ITEM);
    }
}
