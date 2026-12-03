package net.kyaulabs.afterhours.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.alaindustrial.client.blueprint.BlueprintDef.Placement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.alaindustrial.client.blueprint.BlueprintSpecials", remap = false)
abstract class BlueprintPartsMixin {
    // Multipart machines and cables supply their meshes through the item renderer.
    @Inject(method = "drawBlockEntity", at = @At("HEAD"))
    private static void afterhours$drawPart(Placement part, BlockState state, PoseStack pose,
                                            SubmitNodeCollector nodes, CallbackInfo ci) {
        if (!part.blockId().equals("minecraft:air") || part.contents().size() != 1) return;
        var game = Minecraft.getInstance();
        var stack = BuiltInRegistries.ITEM.getOptional(Identifier.parse(part.contents().getFirst())).orElseThrow().getDefaultInstance();
        var model = new ItemStackRenderState();
        game.getItemModelResolver().updateForTopItem(model, stack, ItemDisplayContext.NONE, game.level, null, 0);
        pose.pushPose();
        pose.translate(0.5f, 0.5f, 0.5f);
        model.submit(pose, nodes, 15728880, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
