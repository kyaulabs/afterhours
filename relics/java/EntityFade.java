package net.kyaulabs.relics.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import java.util.stream.Collectors;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.model.geometry.ItemQuads;

/** Only submissions made inside this entity renderer inherit its fade. */
public final class EntityFade {
    private static float alpha = 1;
    public static float alpha() { return alpha; }

    public static <S extends EntityRenderState> void submit(EntityRenderer<?, S> renderer, S state, PoseStack pose,
            SubmitNodeCollector collector, CameraRenderState camera) {
        float previous = alpha;
        try {
            alpha = MemoryPlayback.opacity(state);
            renderer.submit(state, pose, collector, camera);
        } finally { alpha = previous; }
    }

    public static int tint(int color, float opacity) {
        if (opacity == 1) return color;
        return (Math.round((color >>> 24) * opacity) << 24) | (color & 0xffffff);
    }

    public static void item(OrderedSubmitNodeCollector out, PoseStack pose, ItemQuads item, int[] colors, int light, int overlay) {
        float opacity = alpha;
        var atlases = item.all().stream().collect(Collectors.groupingBy(q -> q.materialInfo().sprite().atlasLocation()));
        atlases.forEach((atlas, quads) -> out.submitCustomGeometry(pose, RenderTypes.entityTranslucentCull(atlas), (transform, vertices) -> {
            var instance = new QuadInstance();
            instance.setOverlayCoords(overlay);
            for (var quad : quads) {
                var material = quad.materialInfo();
                int i = material.tintIndex();
                instance.setColor(tint(i >= 0 && i < colors.length ? colors[i] : -1, opacity));
                instance.setLightCoords(net.minecraft.util.LightCoordsUtil.lightCoordsWithEmission(light, material.lightEmission()));
                vertices.putBakedQuad(transform, quad, instance);
            }
        }));
    }

    private EntityFade() {}
}
