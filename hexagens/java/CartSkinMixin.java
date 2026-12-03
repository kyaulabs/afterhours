package net.kyaulabs.hexagens.mixin;

import java.util.WeakHashMap;
import com.mojang.blaze3d.vertex.PoseStack;
import net.kyaulabs.hexagens.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.AbstractMinecartRenderer;
import net.minecraft.client.renderer.entity.state.MinecartRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractMinecartRenderer.class)
abstract class CartSkinMixin {
    @Shadow @Final private static Identifier MINECART_LOCATION;
    @Unique private static final WeakHashMap<MinecartRenderState,Boolean> hexagens$skins = new WeakHashMap<>();
    @Unique private static final WeakHashMap<MinecartRenderState,Boolean> hexagens$projected = new WeakHashMap<>();
    @Unique private static final Identifier hexagens$skin = Hexagens.id("textures/entity/infinitum_cart.png");
    @Inject(method="extractRenderState(Lnet/minecraft/world/entity/vehicle/minecart/AbstractMinecart;Lnet/minecraft/client/renderer/entity/state/MinecartRenderState;F)V", at=@At("TAIL"))
    private void chassisState(AbstractMinecart cart, MinecartRenderState state, float tick, CallbackInfo ci) {
        boolean fitted=InfinitumCart.equipped(cart);
        hexagens$skins.put(state,fitted);
        boolean projected=false;
        if (fitted) for (var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var pos=cart.blockPosition().relative(side);
            if (cart.level().getBlockEntity(pos) instanceof GapRail.Dock dock && dock.projectedCart==cart.getId()
                    && !dock.receiving && dock.progress(tick)>=0 && dock.progress(tick)<1) { projected=true; break; }
        }
        hexagens$projected.put(state,projected);
    }
    @Inject(method="submit(Lnet/minecraft/client/renderer/entity/state/MinecartRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",at=@At("HEAD"),cancellable=true)
    private void slicedHull(MinecartRenderState state,PoseStack pose,SubmitNodeCollector out,CameraRenderState camera,CallbackInfo ci) {
        if (Boolean.TRUE.equals(hexagens$projected.get(state))) ci.cancel();
    }
    @Redirect(method="submit(Lnet/minecraft/client/renderer/entity/state/MinecartRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at=@At(value="FIELD",target="Lnet/minecraft/client/renderer/entity/AbstractMinecartRenderer;MINECART_LOCATION:Lnet/minecraft/resources/Identifier;"))
    private Identifier chassisSkin(MinecartRenderState state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        return Boolean.TRUE.equals(hexagens$skins.get(state)) ? hexagens$skin : MINECART_LOCATION;
    }
}
