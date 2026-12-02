package net.kyaulabs.hexagens.mixin;

import java.util.List;
import net.kyaulabs.hexagens.Hexagens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class VoidAtmosphereMixin {
    @Unique private static final Identifier hexagens$night = Hexagens.id("void_night");
    @Shadow public abstract List<Identifier> getRequestedPostEffects();

    @Inject(method="update",at=@At("TAIL"))
    private void hexagens$veil(DeltaTracker delta, CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.dimension().equals(Hexagens.VOID))
            getRequestedPostEffects().add(0, hexagens$night);
    }
}
