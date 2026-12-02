package net.kyaulabs.hexagens.client;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.fabricmc.fabric.api.client.model.loading.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.kyaulabs.hexagens.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.dispatch.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** The block atlas supplies the same light, metal and glass finishes as the cutting model. */
final class BorerDeploymentRenderer implements BlockEntityRenderer<DeployingBorer.Hinges,BorerDeploymentRenderer.State> {
    private record Joint(String name, float[] pivot, float[][] samples, ExtraModelKey<BlockStateModel> key) {}
    private static final List<Joint> RIG = readRig();
    private final Map<BlockStateModel,List<BlockStateModelPart>> baked = new IdentityHashMap<>();

    static void register() {
        ModelLoadingPlugin.register(ctx -> {
            for (var joint:RIG) ctx.addModel(joint.key,SimpleUnbakedExtraModel.blockStateModel(Hexagens.id("block/borer_deploy/"+joint.name)));
        });
        BlockEntityRendererRegistry.register(Hexagens.BORER_HINGES,context -> new BorerDeploymentRenderer());
    }

    private static float[] numbers(JsonArray values) {
        float[] result=new float[values.size()];
        for (int i=0;i<result.length;i++) result[i]=values.get(i).getAsFloat();
        return result;
    }
    private static List<Joint> readRig() {
        var stream=BorerDeploymentRenderer.class.getResourceAsStream("/assets/hexagens/borer_deployment.json");
        if (stream==null) throw new IllegalStateException("Missing Borer deployment rig");
        try (var input=new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var joints=new ArrayList<Joint>();
            for (var entry:JsonParser.parseReader(input).getAsJsonObject().entrySet()) {
                var data=entry.getValue().getAsJsonObject();
                var samples=data.getAsJsonArray("samples");
                if (samples.size()!=DeployingBorer.DURATION+1) throw new IllegalStateException("Borer action length");
                float[][] poses=new float[samples.size()][];
                for (int i=0;i<poses.length;i++) poses[i]=numbers(samples.get(i).getAsJsonArray());
                joints.add(new Joint(entry.getKey(),numbers(data.getAsJsonArray("pivot")),poses,ExtraModelKey.create(entry::getKey)));
            }
            return List.copyOf(joints);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    static final class State extends BlockEntityRenderState { float tick; }
    @Override public State createRenderState() { return new State(); }
    @Override public void extractRenderState(DeployingBorer.Hinges hinges, State state,float partial,Vec3 camera,
            ModelFeatureRenderer.CrumblingOverlay damage) {
        BlockEntityRenderer.super.extractRenderState(hinges,state,partial,camera,damage);
        state.tick=hinges.animationTick(partial);
    }
    @Override public void submit(State state,PoseStack poses,SubmitNodeCollector collector,CameraRenderState camera) {
        var models=(FabricModelManager)Minecraft.getInstance().getModelManager();
        int first=Math.min((int)state.tick,DeployingBorer.DURATION-1);
        float phase=state.tick-first;
        for (var joint:RIG) {
            var model=models.getModel(joint.key);
            var parts=baked.computeIfAbsent(model,m->{
                var list=new ArrayList<BlockStateModelPart>();
                m.collectParts(RandomSource.create(0),list);
                return List.copyOf(list);
            });
            float[] a=joint.samples[first], b=joint.samples[first+1], pivot=joint.pivot;
            poses.pushPose();
            poses.translate(Mth.lerp(phase,a[0],b[0])/16,Mth.lerp(phase,a[1],b[1])/16,Mth.lerp(phase,a[2],b[2])/16);
            poses.rotateDegrees(Axis.ZP,Mth.lerp(phase,a[4],b[4]));
            poses.rotateDegrees(Axis.XP,Mth.lerp(phase,a[3],b[3]));
            poses.scale(1,Mth.lerp(phase,a[5],b[5]),1);
            poses.translate(-pivot[0]/16,-pivot[1]/16,-pivot[2]/16);
            var layer=joint.name.equals("optics") ? RenderTypes.translucentMovingBlock() : RenderTypes.solidMovingBlock();
            collector.submitBlockModel(poses,layer,parts,BlockModelRenderState.EMPTY_TINTS,state.lightCoords,OverlayTexture.NO_OVERLAY,0);
            poses.popPose();
        }
    }
}
