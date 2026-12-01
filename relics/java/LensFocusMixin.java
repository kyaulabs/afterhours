package net.kyaulabs.relics.mixin;

import net.kyaulabs.relics.Echoes;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Constant;

@Mixin(AbstractClientPlayer.class)
abstract class LensFocusMixin {
    @ModifyConstant(method = "getFieldOfViewModifier", constant = @Constant(floatValue = .1f))
    private float echoes$workshopFocus(float spyglassZoom) {
        return ((AbstractClientPlayer)(Object)this).getUseItem().is(Echoes.LENS) ? .72f : spyglassZoom;
    }
}
