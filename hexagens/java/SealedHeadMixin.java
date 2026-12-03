package net.kyaulabs.hexagens.mixin;

import net.kyaulabs.hexagens.Hex;
import net.kyaulabs.hexagens.HexSuit;
import net.kyaulabs.hexagens.Hexagens;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep the skin visible through the pressure glass. Seat the hat and ordinary goggles inside the shell. */
@Mixin(HumanoidModel.class)
abstract class SealedHeadMixin {
    @Unique private boolean hexagens$covered, hexagens$previousHead, hexagens$previousHat;

    @Inject(method="setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at=@At("HEAD"))
    private void hexagens$restoreHead(HumanoidRenderState state, CallbackInfo ci) {
        if (hexagens$covered) {
            var model=(HumanoidModel<?>)(Object)this;
            model.head.skipDraw=hexagens$previousHead;
            model.hat.skipDraw=hexagens$previousHat;
            hexagens$covered=false;
        }
    }

    @Inject(method="setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at=@At("RETURN"))
    private void hexagens$seatShell(HumanoidRenderState state, CallbackInfo ci) {
        if (state instanceof AvatarRenderState avatar && avatar.isSpectator) return;
        var visor=state.headEquipment;
        if (!visor.is(Hexagens.SUIT.get(EquipmentSlot.HEAD)) || (HexSuit.get(visor,"installed") & Hex.LIFE_SUPPORT.bit())==0) return;
        var model=(HumanoidModel<?>)(Object)this;
        hexagens$previousHead=model.head.skipDraw;
        hexagens$previousHat=model.hat.skipDraw;
        if (model.head.hasChild("life_support_shell")) model.head.skipDraw=true;
        model.hat.skipDraw=true;
        hexagens$covered=true;
    }
}
