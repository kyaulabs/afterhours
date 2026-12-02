package net.kyaulabs.hexagens.qa;

import com.mojang.blaze3d.vertex.PoseStack;
import net.kyaulabs.hexagens.AttachmentView;
import net.minecraft.client.model.Model;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Capture real queued draws and smoke emissions during the flight fixture on each client. */
@Mixin(SubmitNodeCollection.class)
abstract class ExhaustStreams {
    @Inject(method="submitModel",at=@At("HEAD"))
    private void qa$stream(Model<?> model,Object state,PoseStack pose,RenderType layer,int light,int overlay,
                           int color,UvMapping uv,int outline,CallbackInfo ci) {
        AttachmentView.stream(state,color);
    }
}

@Mixin(ClientLevel.class)
abstract class ExhaustSmoke {
    @Inject(method="addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V",at=@At("HEAD"))
    private void qa$smoke(ParticleOptions kind,double x,double y,double z,double vx,double vy,double vz,CallbackInfo ci) {
        AttachmentView.smoke(kind,x,y,z,vy);
    }
}
