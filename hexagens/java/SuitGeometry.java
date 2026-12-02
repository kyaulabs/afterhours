package net.kyaulabs.hexagens.client;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EquipmentSlot;
import org.joml.Vector3f;

/** Bake the Blender lofts into the same joint hierarchy used by vanilla equipment and trims. */
public final class SuitGeometry {
    private record Shell(float[][] p, com.google.gson.JsonArray f, int uv) {}
    private static final Map<String,PartPose> pivots=Map.of("head",PartPose.ZERO,"body",PartPose.ZERO,
            "left_arm",PartPose.offset(5,2,0),"right_arm",PartPose.offset(-5,2,0),
            "left_leg",PartPose.offset(1.9f,12,0),"right_leg",PartPose.offset(-1.9f,12,0));
    private static final Gson gson=new Gson();
    private static final com.google.gson.JsonObject meshes=load();

    private static com.google.gson.JsonObject load() {
        try (var in=new InputStreamReader(Objects.requireNonNull(SuitGeometry.class.getResourceAsStream("/hexagen_geometry.json")),StandardCharsets.UTF_8)){
            return gson.fromJson(in,com.google.gson.JsonObject.class);
        } catch(IOException e){throw new UncheckedIOException(e);}
    }

    public static HumanoidModel<HumanoidRenderState> bake(EquipmentSlot slot) {
        var group=meshes.getAsJsonObject(slot.getName());
        Map<String,ModelPart> children=new HashMap<>();
        for(var entry:pivots.entrySet()){
            var cubes=new ArrayList<ModelPart.Cube>();
            if(group.has(entry.getKey())) {
                var metal=new ArrayList<ModelPart.Polygon>();
                var glass=new ArrayList<ModelPart.Polygon>();
                for(var element:group.getAsJsonArray(entry.getKey())){
                    var shell=gson.fromJson(element,Shell.class);
                    var low=new Vector3f(Float.POSITIVE_INFINITY);
                    var high=new Vector3f(Float.NEGATIVE_INFINITY);
                    for (var point:shell.p()) {
                        var vertex=new Vector3f(point);
                        low.min(vertex); high.max(vertex);
                    }
                    var center=low.add(high).mul(.5f);
                    for(var face:shell.f()){
                        var polygon=face.getAsJsonArray();
                        int material=polygon.get(0).getAsInt();
                        var indices=gson.fromJson(polygon.get(1),int[].class);
                        appendFace(material>=12 ? glass : metal,shell,indices,material,center);
                    }
                }
                if(!metal.isEmpty())cubes.add(new PlateMesh(metal,false));
                if(!glass.isEmpty())cubes.add(new PlateMesh(glass,true));
            }
            Map<String,ModelPart> attachments=new HashMap<>();
            if(entry.getKey().equals("head"))attachments.put("hat",new ModelPart(List.of(),Map.of()));
            var part=new ModelPart(cubes,attachments);
            part.setInitialPose(entry.getValue());part.resetPose();
            children.put(entry.getKey(),part);
        }
        return new HumanoidModel<>(new ModelPart(List.of(),children));
    }

    private static void appendFace(List<ModelPart.Polygon> dest,Shell shell,int[] corners,int material,Vector3f center) {
        var positions=shell.p();
        var a=new Vector3f(positions[corners[0]]);
        var b=new Vector3f(positions[corners[1]]).sub(a);
        var c=new Vector3f(positions[corners[2]]).sub(a);
        var normal=b.cross(c).normalize();
        int axis=normal.maxComponent(); // Drop the normal axis for planar UVs.
        var vertices=new ModelPart.Vertex[corners.length];
        int ox=(material%4)*48, oy=(material/4)*48;
        for(int i=0;i<corners.length;i++){
            float[] v=positions[corners[i]];
            float tx=ox+24+3*(axis==0 ? v[2]-center.z : v[0]-center.x);
            float ty=oy+24+3*(axis==1 ? v[2]-center.z : v[1]-center.y);
            vertices[i]=new ModelPart.Vertex(v[0],v[1],v[2],Math.clamp(tx,ox+.5f,ox+47.5f)/192,
                    Math.clamp(ty,oy+.5f,oy+47.5f)/192);
        }
        if(corners.length==4){dest.add(new ModelPart.Polygon(vertices,normal));return;}
        // The entity pipeline takes quads. A repeated vertex represents a triangle in an end cap.
        for(int i=1;i<corners.length-1;i++)
            dest.add(new ModelPart.Polygon(new ModelPart.Vertex[]{vertices[0],vertices[i],vertices[i+1],vertices[i+1]},normal));
    }

    private static final class PlateMesh extends ModelPart.Cube {
        private final boolean glass;
        private final ModelPart.Polygon[] plates;
        PlateMesh(List<ModelPart.Polygon> plates,boolean glass){
            this(plates,glass,bounds(plates));
        }
        private PlateMesh(List<ModelPart.Polygon> plates,boolean glass,float[] box){
            super(0,0,box[0],box[1],box[2],box[3]-box[0],box[4]-box[1],box[5]-box[2],
                    0,0,0,false,256,256,EnumSet.noneOf(Direction.class));
            this.plates=plates.toArray(ModelPart.Polygon[]::new);
            this.glass=glass;
        }
        private static float[] bounds(List<ModelPart.Polygon> plates){
            float[] box={Float.MAX_VALUE,Float.MAX_VALUE,Float.MAX_VALUE,-Float.MAX_VALUE,-Float.MAX_VALUE,-Float.MAX_VALUE};
            for(var plate:plates)for(var v:plate.vertices()){
                box[0]=Math.min(box[0],v.x());box[3]=Math.max(box[3],v.x());
                box[1]=Math.min(box[1],v.y());box[4]=Math.max(box[4],v.y());
                box[2]=Math.min(box[2],v.z());box[5]=Math.max(box[5],v.z());
            }
            return box;
        }
        @Override public void compile(PoseStack.Pose pose,VertexConsumer sink,int light,int overlay,int color){
            // Submit the authored faces directly. Sodium caches vanilla cuboids from constructor bounds.
            var normal=new Vector3f();
            var position=new Vector3f();
            int packedLight=glass ? 0x00f000f0 : light;
            for(var plate:plates){
                pose.transformNormal(plate.normal(),normal);
                for(var v:plate.vertices()){
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),position);
                    sink.addVertex(position.x,position.y,position.z,color,v.u(),v.v(),overlay,packedLight,
                            normal.x,normal.y,normal.z);
                }
            }
        }
    }

    private SuitGeometry() {}
}
