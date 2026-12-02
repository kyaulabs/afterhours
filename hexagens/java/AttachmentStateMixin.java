package net.kyaulabs.hexagens.mixin;

import net.kyaulabs.hexagens.client.AttachmentMotion;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
abstract class AttachmentStateMixin {
    @Inject(method="extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",at=@At("RETURN"))
    private void hexagens$attachments(Avatar avatar,AvatarRenderState state,float partial,CallbackInfo ci) {
        if(avatar instanceof AbstractClientPlayer player) AttachmentMotion.extract(player,state,partial);
    }
}
