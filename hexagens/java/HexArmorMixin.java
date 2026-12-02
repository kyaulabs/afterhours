package net.kyaulabs.hexagens.mixin;

import java.util.*;
import net.kyaulabs.hexagens.Hexagens;
import net.kyaulabs.hexagens.client.SuitGeometry;
import net.minecraft.client.model.HumanoidModel;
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
        result.setReturnValue(hexagens$models.computeIfAbsent(slot, SuitGeometry::bake));
    }
}
