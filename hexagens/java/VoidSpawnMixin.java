package net.kyaulabs.hexagens.mixin;

import net.kyaulabs.hexagens.Hexagens;
import net.kyaulabs.hexagens.VoidAngler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
abstract class VoidSpawnMixin {
    // New mobs from biome tables, spawners, patrols and mod events all enter here.
    // Players, dropped items, projectiles and existing entities loading from disk do not use this rule.
    @Inject(method={"addFreshEntity","addWithUUID"}, at=@At("HEAD"), cancellable=true)
    private void hexagens$voidFauna(Entity entity, CallbackInfoReturnable<Boolean> result) {
        if (entity instanceof Mob && (((ServerLevel)(Object)this).dimension().equals(Hexagens.VOID) != (entity instanceof VoidAngler || entity instanceof net.kyaulabs.hexagens.HuntBoss)))
            result.setReturnValue(false);
    }
}
