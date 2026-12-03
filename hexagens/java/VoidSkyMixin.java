package net.kyaulabs.hexagens.mixin;

import net.kyaulabs.hexagens.Hexagens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.model.sprite.AtlasManager;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(SkyRenderer.class)
abstract class VoidSkyMixin {
    @Shadow @Final private AbstractTexture endSkyTexture;
    @Shadow private AbstractTexture getTexture(TextureManager manager, Identifier key) {throw new AssertionError();}
    @Unique private AbstractTexture hexagens$starfield;
    @Inject(method="<init>",at=@At("TAIL"))
    private void hexagens$loadSky(TextureManager manager, AtlasManager atlases, RenderTarget target, CallbackInfo ci) {
        hexagens$starfield=getTexture(manager,Hexagens.id("textures/environment/starfield.png"));
    }
    @Redirect(method="renderEndSky",at=@At(value="FIELD",target="Lnet/minecraft/client/renderer/SkyRenderer;endSkyTexture:Lnet/minecraft/client/renderer/texture/AbstractTexture;"))
    private AbstractTexture hexagens$stars(SkyRenderer renderer) {
        var game=Minecraft.getInstance();
        return game.level!=null && game.level.dimension().equals(Hexagens.VOID)
                ? hexagens$starfield : endSkyTexture;
    }
}
