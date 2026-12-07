package net.kyaulabs.hexagens.client;

import java.io.StringReader;
import java.util.ArrayList;
import com.google.gson.JsonArray;
import com.mojang.blaze3d.platform.Transparency;
import net.fabricmc.fabric.api.client.model.loading.v1.UnbakedModelDeserializer;
import net.kyaulabs.hexagens.Hexagens;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.resources.model.cuboid.CuboidModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.geometry.UnbakedGeometry;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

/** Bake the closed Blender meshes with the same sprite atlas and transforms as the frame. */
final class MachinedModel {
    private record Facet(String material, Vector3f[] vertices, Direction cullSide) {}
    static void register() {
        UnbakedModelDeserializer.register(Hexagens.id("machined"), (json, ctx) -> {
            var vanilla = json.deepCopy();
            vanilla.remove("fabric:type");
            var source = vanilla.remove("facets").getAsJsonArray();
            var model = CuboidModel.fromStream(new StringReader(vanilla.toString()));
            var faces = new ArrayList<Facet>();
            for (var element : source) {
                JsonArray face = element.getAsJsonArray();
                var corners = face.get(1).getAsJsonArray();
                if (corners.size()!=3 && corners.size()!=4) throw new IllegalArgumentException("Expected triangle or quad");
                var vertices = new Vector3f[corners.size()];
                for (int i=0;i<vertices.length;i++) {
                    var v=corners.get(i).getAsJsonArray();
                    vertices[i]=new Vector3f(v.get(0).getAsFloat(),v.get(1).getAsFloat(),v.get(2).getAsFloat()).div(16);
                }
                var cullSide=face.size()>2?Direction.byName(face.get(2).getAsString()):null;
                faces.add(new Facet(face.get(0).getAsString(),vertices,cullSide));
            }
            UnbakedGeometry geometry = (slots,baker,state,name) -> {
                var quads = new QuadCollection.Builder();
                if (model.geometry()!=null) quads.addAll(model.geometry().bake(slots,baker,state,name));
                var matrix = state.transformation().getMatrix();
                for (var facet : faces) {
                    var p = new Vector3f[4];
                    for (int i=0;i<4;i++) {
                        p[i] = new Vector3f(facet.vertices[Math.min(i,facet.vertices.length-1)]).sub(.5f,.5f,.5f);
                        matrix.transformPosition(p[i]).add(.5f,.5f,.5f);
                    }
                    var normal = new Vector3f(p[1]).sub(p[0]).cross(new Vector3f(p[2]).sub(p[0]));
                    var direction = Direction.getApproximateNearest(normal.x,normal.y,normal.z);
                    var material = baker.materials().resolveSlot(slots,facet.material,name);
                    int light = switch (facet.material) {
                        case "borer_ice", "borer_glass", "pad_lamp", "cyan", "ore_cyan", "ore_ice",
                                "phase_arc_0", "phase_arc_1", "phase_arc_2", "phase_arc_3",
                                "phase_arc_4", "phase_arc_5", "phase_arc_6", "phase_arc_7" -> 15;
                        case "ore_amethyst", "ore_azure", "phase_edge", "heart_cleft" -> 13;
                        case "heart_glint" -> 14;
                        case "heart_violet" -> 12;
                        case "heart_royal" -> 10;
                        case "heart_shadow" -> 6;
                        case "pad_glass" -> 7;
                        case "violet" -> 8;
                        case "borer_crystal" -> 13;
                        case "borer_azure" -> 10;
                        default -> 0;
                    };
                    var transparency=light>0 && (facet.material.startsWith("borer_") || facet.material.startsWith("ore_"))
                            ? Transparency.TRANSLUCENT : Transparency.NONE;
                    var info=baker.interner().materialInfo(BakedQuad.MaterialInfo.of(material,transparency,-1,light>0 ? Direction.UP : null,light));
                    var sprite=material.sprite();
                    long[] uv=new long[4];
                    for(int i=0;i<4;i++){
                        var vertex=p[i];
                        float u=direction.getAxis()==Direction.Axis.X ? vertex.z : vertex.x;
                        float v=direction.getAxis()==Direction.Axis.Y ? vertex.z : 1-vertex.y;
                        uv[i]=UVPair.pack(sprite.getU(Math.clamp(u,.005f,.995f)),sprite.getV(Math.clamp(v,.005f,.995f)));
                    }
                    var quad=new BakedQuad(p[0],p[1],p[2],p[3],uv[0],uv[1],uv[2],uv[3],direction,info);
                    if (facet.cullSide==null) quads.addUnculledFace(quad);
                    else quads.addCulledFace(Direction.rotate(matrix,facet.cullSide),quad);
                }
                return quads.build();
            };
            return new CuboidModel(geometry,model.guiLight(),model.ambientOcclusion(),model.transforms(),model.textureSlots(),model.parent());
        });
    }
}
