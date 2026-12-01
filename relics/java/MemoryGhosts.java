package net.kyaulabs.relics.client;

import com.mojang.blaze3d.vertex.QuadInstance;
import java.util.ArrayList;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/** Draw remembered subjects at the current pose, with 50% surface opacity and normal world occlusion. */
public final class MemoryGhosts {
    private static final int GHOST_COLOR = 0x80C8F4FF;

    public static <S> void model(LevelRenderContext context, Model<? super S> model, S state, Identifier skin) {
        context.submitNodeCollector().submitModel(model, state, context.poseStack(), RenderTypes.entityTranslucentCull(skin),
                LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, GHOST_COLOR, null, 0);
    }

    public static void block(LevelRenderContext context, BlockState state) {
        var models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        var parts = new ArrayList<BlockStateModelPart>();
        models.get(state).collectParts(RandomSource.create(0), parts);
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(),
                RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS), (transform, vertices) -> {
                    var instance = new QuadInstance();
                    instance.setColor(GHOST_COLOR);
                    instance.setLightCoords(LightCoordsUtil.FULL_BRIGHT);
                    instance.setOverlayCoords(OverlayTexture.NO_OVERLAY);
                    for (var part : parts) {
                        for (var face : Direction.values())
                            for (var quad : part.getQuads(face)) vertices.putBakedQuad(transform, quad, instance);
                        for (var quad : part.getQuads(null)) vertices.putBakedQuad(transform, quad, instance);
                    }
                });
    }

    private MemoryGhosts() {}
}
