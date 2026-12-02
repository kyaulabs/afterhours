package net.kyaulabs.hexagens.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.kyaulabs.hexagens.Hex;
import net.kyaulabs.hexagens.Hexagens;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class VectorExhaust {
    private static final Identifier ATLAS=Hexagens.id("textures/entity/equipment/humanoid/hexagen.png");
    private static final HumanoidModel<HumanoidRenderState> core=SuitGeometry.bake(EquipmentSlot.CHEST,SuitGeometry.Pass.EXHAUST_CORE);
    private static final HumanoidModel<HumanoidRenderState> halo=SuitGeometry.bake(EquipmentSlot.CHEST,SuitGeometry.Pass.EXHAUST_HALO);

    public static void submit(PoseStack pose,SubmitNodeCollector collector,HumanoidRenderState state) {
        var frame=AttachmentMotion.frame(state);
        if(frame==null || state.isInvisible || frame.amount(Hex.VECTOR)<=.05f) return;
        float power=frame.amount(Hex.VECTOR);
        float ripple=(float)Math.sin(state.ageInTicks*.73f);
        int innerAlpha=Math.round(power*(148+18*ripple));
        int outerAlpha=Math.round(power*(51-11*ripple));
        var layer=RenderTypes.entityTranslucentCull(ATLAS);
        collector.order(1).submitModel(core,state,pose,layer,LightCoordsUtil.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,
                innerAlpha<<24 | 0xefffff,null,0);
        collector.order(2).submitModel(halo,state,pose,layer,LightCoordsUtil.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,
                outerAlpha<<24 | 0x6eeaff,null,0);
    }

    static void smoke(AbstractClientPlayer p,float power) {
        long tick=p.level().getGameTime();
        if(power<.4f || (tick+p.getId())%4!=0) return;
        float ease=power*power*(3-2*power);
        float pitch=(float)Math.toRadians(15)*ease;
        float yaw=(float)-Math.toRadians(p.yBodyRot);
        for(int side:new int[]{-1,1}) {
            float roll=(float)Math.toRadians(-7*side)*ease;
            // Rotate around each plume so successive puffs originate along its outside rim.
            double phase=(tick+p.getId())*2.39996+side*1.7;
            float rimX=(float)Math.cos(phase),rimZ=(float)Math.sin(phase);
            var local=new Vector3f(1.16f*rimX,5.3f,1.16f*rimZ).rotateX(pitch).rotateZ(roll)
                    .add(side*2.85f,3,4.3f);
            var position=p.position().add(new Vec3(local.x/16,1.5-local.y/16,-local.z/16).yRot(yaw));
            var velocity=new Vec3(side*.014+rimX*.012,-.055,-.024-rimZ*.012).yRot(yaw);
            p.level().addParticle(ParticleTypes.SMOKE,position.x,position.y,position.z,velocity.x,velocity.y,velocity.z);
        }
    }

    private VectorExhaust() {}
}
