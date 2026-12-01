package net.kyaulabs.relics.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.kyaulabs.relics.client.EntityFade;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SubmitNodeCollection.class, priority = 1200)
abstract class MemoryLayerMixin {
    @ModifyVariable(method = "submitModel", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private int echoes$modelTint(int color) { return EntityFade.tint(color, EntityFade.alpha()); }

    @ModifyVariable(method = "submitModel", at = @At("HEAD"), argsOnly = true)
    private RenderType echoes$modelMaterial(RenderType material) {
        if (EntityFade.alpha() == 1 || material.isOutline()) return material;
        var setup = (FadeTexture.Setup)(Object)((FadeTexture)(Object)material).echoes$setup();
        var texture = setup.echoes$textures().get("Sampler0");
        return texture instanceof FadeTexture.Binding binding ? RenderTypes.entityTranslucent(binding.echoes$location()) : material;
    }

    @ModifyVariable(method = "nameTag", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private static int echoes$nameTint(int color) { return EntityFade.tint(color, EntityFade.alpha()); }

    @ModifyVariable(method = "nameTag", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private static int echoes$nameBackground(int color) { return EntityFade.tint(color, EntityFade.alpha()); }

    @Inject(method = "submitItem", at = @At("HEAD"), cancellable = true)
    private void echoes$heldItem(PoseStack pose, ItemDisplayContext context, int light, int overlay, int outline,
            int[] colors, ItemQuads item, ItemStackRenderState.FoilType foil, CallbackInfo ci) {
        if (EntityFade.alpha() == 1) return;
        EntityFade.item((OrderedSubmitNodeCollector)(Object)this, pose, item, colors, light, overlay);
        ci.cancel();
    }
}
