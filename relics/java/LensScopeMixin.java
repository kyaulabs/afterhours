package net.kyaulabs.relics.mixin;

import net.kyaulabs.relics.Echoes;
import net.kyaulabs.relics.client.MemoryPlayback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class LensScopeMixin {
    @Inject(method = "isScoping", at = @At("HEAD"), cancellable = true)
    private void echoes$lookThroughLens(CallbackInfoReturnable<Boolean> result) {
        var player = (Player)(Object)this;
        if (player.isUsingItem() && player.getUseItem().is(Echoes.LENS))
            result.setReturnValue(player != Minecraft.getInstance().player || !MemoryPlayback.isPlaying());
    }
}
