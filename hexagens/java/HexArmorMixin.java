package net.kyaulabs.hexagens.mixin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import com.google.gson.*;
import net.kyaulabs.hexagens.Hexagens;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HumanoidArmorLayer.class)
abstract class HexArmorMixin {
    @Unique private static final Map<EquipmentSlot,HumanoidModel<HumanoidRenderState>> hexagens$models = new EnumMap<>(EquipmentSlot.class);
    @Inject(method="getArmorModel",at=@At("HEAD"),cancellable=true)
    private void hexagens$armor(HumanoidRenderState state, EquipmentSlot slot, CallbackInfoReturnable<HumanoidModel<HumanoidRenderState>> result) {
        var worn = switch(slot) {case HEAD -> state.headEquipment; case CHEST -> state.chestEquipment;
            case LEGS -> state.legsEquipment; case FEET -> state.feetEquipment; default -> null;};
        if (worn == null || !worn.is(Hexagens.SUIT.get(slot))) return;
        result.setReturnValue(hexagens$models.computeIfAbsent(slot, HexArmorMixin::hexagens$bake));
    }
    @Unique private static HumanoidModel<HumanoidRenderState> hexagens$bake(EquipmentSlot slot) {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        Map<String,PartPose> pivots=Map.of("head",PartPose.ZERO,"hat",PartPose.ZERO,"body",PartPose.ZERO,
                "left_arm",PartPose.offset(5,2,0),"right_arm",PartPose.offset(-5,2,0),
                "left_leg",PartPose.offset(1.9f,12,0),"right_leg",PartPose.offset(-1.9f,12,0));
        try (var stream=Objects.requireNonNull(HexArmorMixin.class.getResourceAsStream("/hexagen_geometry.json"));
             var in=new InputStreamReader(stream,StandardCharsets.UTF_8)) {
            var plates=JsonParser.parseReader(in).getAsJsonObject().getAsJsonArray(slot.getName());
            for(var entry:pivots.entrySet()){
                var cubes=CubeListBuilder.create();
                for(var el:plates){
                    var plate=el.getAsJsonObject();if(!plate.get("bone").getAsString().equals(entry.getKey()))continue;
                    var b=plate.getAsJsonArray("box");
                    cubes.texOffs(plate.get("surface").getAsInt()*48,0).addBox(b.get(0).getAsFloat(),b.get(1).getAsFloat(),
                            b.get(2).getAsFloat(),b.get(3).getAsFloat(),b.get(4).getAsFloat(),b.get(5).getAsFloat());
                }
                root.addOrReplaceChild(entry.getKey(),cubes,entry.getValue());
            }
            root.getChild("head").addOrReplaceChild("hat",CubeListBuilder.create(),PartPose.ZERO);
        } catch(IOException e){throw new UncheckedIOException(e);}
        return new HumanoidModel<>(LayerDefinition.create(mesh,512,32).bakeRoot());
    }
}
