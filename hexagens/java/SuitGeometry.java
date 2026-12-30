package net.kyaulabs.hexagens.client;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.kyaulabs.hexagens.Hex;
import net.kyaulabs.hexagens.HexSuit;
import net.kyaulabs.hexagens.Hexagens;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EquipmentSlot;
import org.joml.Vector3f;

/** Bake the Blender lofts into the same joint hierarchy used by vanilla equipment and trims. */
public final class SuitGeometry {
    private record Shell(float[][] p, com.google.gson.JsonArray f) {}
    private static final Map<String,PartPose> pivots=Map.of("head",PartPose.ZERO,"body",PartPose.ZERO,
            "left_arm",PartPose.offset(5,2,0),"right_arm",PartPose.offset(-5,2,0),
            "left_leg",PartPose.offset(1.9f,12,0),"right_leg",PartPose.offset(-1.9f,12,0));
    private static final Gson gson=new Gson();
    private static final com.google.gson.JsonObject meshes=load("/hexagen_geometry.json");
    private static final com.google.gson.JsonObject fittings=load("/hexagen_attachments.json");

    private static com.google.gson.JsonObject load(String resource) {
        try (var in=new InputStreamReader(Objects.requireNonNull(SuitGeometry.class.getResourceAsStream(resource)),StandardCharsets.UTF_8)){
            return gson.fromJson(in,com.google.gson.JsonObject.class);
        } catch(IOException e){throw new UncheckedIOException(e);}
    }

    public static HumanoidModel<HumanoidRenderState> bake(EquipmentSlot slot) {
        return bake(slot,Pass.ARMOR);
    }

    enum Pass { ARMOR, FACEPLATE, EXHAUST_CORE, EXHAUST_HALO }
    private static final int SMOKED_GLASS=17;
    private static final HumanoidModel<HumanoidRenderState> faceplate=bake(EquipmentSlot.HEAD,Pass.FACEPLATE);

    public static void submitFaceplate(PoseStack pose,SubmitNodeCollector collector,HumanoidRenderState state,int light) {
        if ((HexSuit.get(state.headEquipment,"installed") & Hex.LIFE_SUPPORT.bit())==0) return;
        var texture=Hexagens.id("textures/entity/equipment/humanoid/hexagen.png");
        collector.order(1).submitModel(faceplate,state,pose,RenderTypes.entityTranslucentCull(texture),light,
                OverlayTexture.NO_OVERLAY,0xd1ffffff,null,0);
    }
    static HumanoidModel<HumanoidRenderState> bake(EquipmentSlot slot, Pass pass) {
        var group=meshes.getAsJsonObject(slot.getName());
        var extras=fittings.getAsJsonObject(slot.getName());
        var moving=new ArrayList<Fitting>();
        Map<String,ModelPart> children=new HashMap<>();
        for(var entry:pivots.entrySet()){
            var cubes=new ArrayList<ModelPart.Cube>();
            if(pass==Pass.ARMOR && group.has(entry.getKey())) for(var element:group.getAsJsonArray(entry.getKey()))
                cubes.addAll(bakeShell(gson.fromJson(element,Shell.class),pass));
            Map<String,ModelPart> attachments=new HashMap<>();
            if(entry.getKey().equals("head"))attachments.put("hat",new ModelPart(List.of(),Map.of()));
            if(extras.has(entry.getKey())) for(var e:extras.getAsJsonObject(entry.getKey()).entrySet()) {
                String name=e.getKey();
                boolean plume=name.startsWith("vector_plume_");
                if(pass==Pass.FACEPLATE && !name.equals("life_support_shell")) continue;
                if((pass==Pass.EXHAUST_CORE || pass==Pass.EXHAUST_HALO) && !plume) continue;
                var spec=e.getValue().getAsJsonObject();
                // Leave only the plume joint in the opaque armor pass. The exhaust has its own blend state.
                var child=new ModelPart(plume && pass==Pass.ARMOR ? List.of() : bakeShell(gson.fromJson(spec,Shell.class),pass),Map.of());
                var p=gson.fromJson(spec.get("pivot"),float[].class);
                child.setInitialPose(PartPose.offset(p[0],p[1],p[2]));
                child.resetPose();
                if(!name.startsWith("base_")) {
                    Hex hex=Arrays.stream(Hex.values()).filter(h->name.startsWith(h.key()+"_")).findFirst().orElseThrow();
                    moving.add(new Fitting(name,hex,child,pass));
                }
                attachments.put(name,child);
            }
            var part=new ModelPart(cubes,attachments);
            part.setInitialPose(entry.getValue());part.resetPose();
            children.put(entry.getKey(),part);
        }
        return new HumanoidModel<>(new ModelPart(List.of(),children)) {
            @Override public void setupAnim(HumanoidRenderState state) {
                super.setupAnim(state);
                var frame=AttachmentMotion.frame(state);
                var stack=switch(slot) {
                    case HEAD -> state.headEquipment; case CHEST -> state.chestEquipment;
                    case LEGS -> state.legsEquipment; case FEET -> state.feetEquipment;
                    default -> throw new IllegalArgumentException();
                };
                int mask=slot==EquipmentSlot.HEAD || frame==null ? HexSuit.get(stack,"installed") : frame.installed();
                for(var fitting:moving) fitting.pose(mask,frame,state.ageInTicks);
            }
        };
    }

    private record Fitting(String name,Hex hex,ModelPart part,Pass pass) {
        void pose(int installed,AttachmentMotion.Frame frame,float age) {
            part.visible=(installed & hex.bit())!=0;
            if(!part.visible) return;
            float t=frame==null ? 0 : frame.amount(hex);
            float ease=t*t*(3-2*t);
            if((installed & Hex.LIFE_SUPPORT.bit())!=0 && hex==Hex.SURVEYOR) part.y-=1.33f;
            switch(name) {
                case "life_support_jaw" -> part.y+=(1-(frame==null ? 1 : ease))*1.35f;
                case "brace_upper" -> part.y+=ease;
                case "impulse_coil" -> part.yScale=1-.28f*ease;
                case "impulse_follower" -> part.y-=1.12f*ease;
                case "brake_louver0","brake_louver1","brake_louver2" -> part.xRot=.9f*ease;
                case "brake_jet" -> { part.visible=t>.02f; part.yScale=.5f+.5f*t; }
                case "bore_ram" -> part.y-=ease;
                case "assay_loupe" -> part.yRot=(ease-1)*(float)Math.PI/2;
                case "surveyor_vane" -> {
                    part.y-=ease;
                    part.yRot=frame==null ? 0 : frame.bearing()*ease;
                }
                case "vector_nozzle_left","vector_nozzle_right","vector_plume_left","vector_plume_right",
                        "vector_cover_a_left","vector_cover_b_left","vector_cover_a_right","vector_cover_b_right" -> {
                    // +X rotation directs local down (+Y) toward the wearer's back (+Z).
                    part.xRot=(float)Math.toRadians(15)*ease;
                    part.zRot=(name.endsWith("_left") ? -1 : 1)*(float)Math.toRadians(7)*ease;
                    if(name.startsWith("vector_plume")) {
                        part.visible=t>.05f;
                        float climb=frame==null ? 0 : frame.climb();
                        float phase=name.endsWith("_left") ? .7f : 2.4f;
                        float flutter=(float)Math.sin(age*.91f+phase);
                        boolean core=pass==Pass.EXHAUST_CORE;
                        part.yScale=ease*((core ? .79f : 1.12f)+.54f*climb+.12f*flutter);
                        part.xScale=part.zScale=core ? .64f : 1.12f+.09f*flutter;
                        // Keep the flame seated at the outlet as it lengthens during ascent.
                        shiftLocal(0,4.64f*(1-part.yScale),0);
                    } else if(name.startsWith("vector_cover")) {
                        shiftLocal((name.contains("_a_") ? -1 : 1)*ease,0,0);
                    }
                }
            }
        }
        private void shiftLocal(float x,float y,float z) {
            var shift=new Vector3f(x,y,z).rotateX(part.xRot).rotateZ(part.zRot);
            part.x+=shift.x; part.y+=shift.y; part.z+=shift.z;
        }
    }

    private static List<ModelPart.Cube> bakeShell(Shell shell,Pass pass) {
        var metal=new ArrayList<ModelPart.Polygon>();
        var glass=new ArrayList<ModelPart.Polygon>();
        var wool=new ArrayList<ModelPart.Polygon>();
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
            if((material==SMOKED_GLASS)!=(pass==Pass.FACEPLATE)) continue;
            var corners=polygon.get(1).getAsJsonArray();
            var indices=new int[corners.size()];
            for(int i=0;i<indices.length;i++) indices[i]=corners.get(i).getAsInt();
            if(material==SMOKED_GLASS) appendFace(metal,shell,indices,10,center); // Carbon tile, naturally lit.
            else if(material==16) appendFace(wool,shell,indices,9,center);
            else appendFace(material>=12 ? glass : metal,shell,indices,material,center);
        }
        var cubes=new ArrayList<ModelPart.Cube>();
        if(!metal.isEmpty())cubes.add(new PlateMesh(metal,false,-1));
        if(!glass.isEmpty())cubes.add(new PlateMesh(glass,true,-1));
        if(!wool.isEmpty())cubes.add(new PlateMesh(wool,false,0xff347d80));
        return cubes;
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
        private final int tint;
        private final ModelPart.Polygon[] plates;
        PlateMesh(List<ModelPart.Polygon> plates,boolean glass,int tint){
            this(plates,glass,tint,bounds(plates));
        }
        private PlateMesh(List<ModelPart.Polygon> plates,boolean glass,int tint,float[] box){
            super(0,0,box[0],box[1],box[2],box[3]-box[0],box[4]-box[1],box[5]-box[2],
                    0,0,0,false,192,192,EnumSet.noneOf(Direction.class));
            this.plates=plates.toArray(ModelPart.Polygon[]::new);
            this.glass=glass;
            this.tint=tint;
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
            if(tint!=-1) color=net.minecraft.util.ARGB.multiply(color,tint);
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
