package net.kyaulabs.relics.mixin;

import java.util.Map;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderType.class)
public interface FadeTexture {
    @Accessor("state") RenderSetup echoes$setup();

    @Mixin(RenderSetup.class)
    interface Setup {
        @Accessor("textures") Map<String, ?> echoes$textures();
    }

    @Mixin(targets = "net.minecraft.client.renderer.rendertype.RenderSetup$TextureBinding")
    interface Binding {
        @Accessor("location") Identifier echoes$location();
    }
}
