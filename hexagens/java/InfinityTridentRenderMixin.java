package net.kyaulabs.hexagens.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.kyaulabs.hexagens.Hexagens;
import net.kyaulabs.hexagens.InfinityTrident;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ThrownTridentRenderer;
import net.minecraft.client.renderer.entity.state.ThrownTridentRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ThrownTridentRenderer.class)
abstract class InfinityTridentRenderMixin extends EntityRenderer<ThrownTrident, ThrownTridentRenderState> {
    @Unique private ItemModelResolver hexagens$items;
    @Unique private ItemStack hexagens$trident;
    @Unique private ItemStack hexagens$foil;

    protected InfinityTridentRenderMixin(EntityRendererProvider.Context context) { super(context); }

    @Unique private static final class InfinityState extends ThrownTridentRenderState {
        final ItemStackRenderState item = new ItemStackRenderState();
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void rememberModelResolver(EntityRendererProvider.Context context, CallbackInfo ci) {
        hexagens$items = context.getItemModelResolver();
    }

    @Inject(method = "createRenderState()Lnet/minecraft/client/renderer/entity/state/ThrownTridentRenderState;",
            at = @At("HEAD"), cancellable = true)
    private void makeInfinityState(CallbackInfoReturnable<ThrownTridentRenderState> result) {
        result.setReturnValue(new InfinityState());
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/projectile/arrow/ThrownTrident;Lnet/minecraft/client/renderer/entity/state/ThrownTridentRenderState;F)V", at = @At("TAIL"))
    private void readInfinityModel(ThrownTrident projectile, ThrownTridentRenderState state, float tick, CallbackInfo ci) {
        if (!(state instanceof InfinityState infinity)) return;
        infinity.item.clear();
        if (InfinityTrident.isInfinity(projectile)) {
            // Resource reload creates the renderer before Fabric binds the item components.
            if (hexagens$trident == null) {
                hexagens$trident = Hexagens.TRIDENT.getDefaultInstance();
                hexagens$foil = hexagens$trident.copy();
                hexagens$foil.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            hexagens$items.updateForNonLiving(infinity.item, state.isFoil ? hexagens$foil : hexagens$trident,
                    ItemDisplayContext.NONE, projectile);
        }
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/ThrownTridentRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("HEAD"), cancellable = true)
    private void drawInfinityModel(ThrownTridentRenderState state, PoseStack poses, SubmitNodeCollector out,
                                   CameraRenderState camera, CallbackInfo ci) {
        if (!(state instanceof InfinityState infinity) || infinity.item.isEmpty()) return;
        poses.pushPose();
        poses.rotateDegrees(Axis.YP, state.yRot - 90);
        poses.rotateDegrees(Axis.ZP, state.xRot - 90);
        poses.scale(1.65F, 1.65F, 1.65F);
        poses.translate(0, -.54, 0);
        infinity.item.submit(poses, out, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
        poses.popPose();
        super.submit(state, poses, out, camera);
        ci.cancel();
    }
}
