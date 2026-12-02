package net.kyaulabs.hexagens;

import java.util.EnumMap;
import net.kyaulabs.hexagens.client.SuitGeometry;
import net.minecraft.client.*;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.particles.*;
import static net.kyaulabs.hexagens.SessionProbe.*;

/** Inspect the same submitted avatar state on the wearer and the remote observer. */
public final class AttachmentView {
    private static final EnumMap<EquipmentSlot,HumanoidModel<HumanoidRenderState>> models=new EnumMap<>(EquipmentSlot.class);
    private static String previous="";
    private static int settled;
    private static boolean closing,opening;
    private static AbstractClientPlayer exhaustWearer;
    private static final java.util.Set<Integer> coreAlpha=new java.util.HashSet<>(),haloAlpha=new java.util.HashSet<>();
    private static int leftSmoke,rightSmoke;
    public static void stream(Object state,int color) {
        if(exhaustWearer==null || !(state instanceof AvatarRenderState avatar) || avatar.id!=exhaustWearer.getId()) return;
        int rgb=color & 0xffffff;
        if(rgb==0xefffff || rgb==0x6eeaff) {
            int alpha=color>>>24;
            check(alpha>0 && alpha<255,"Opaque or invisible exhaust pass");
            (rgb==0xefffff ? coreAlpha : haloAlpha).add(alpha);
        }
    }
    public static void smoke(ParticleOptions kind,double x,double y,double z,double vy) {
        if(exhaustWearer==null || kind!=ParticleTypes.SMOKE || vy>=0) return;
        var local=new Vec3(x,y,z).subtract(exhaustWearer.position()).yRot((float)Math.toRadians(exhaustWearer.yBodyRot));
        if(local.y>.7 && local.y<1.3 && local.z<-.1 && local.z>-.7) {
            if(local.x<0) leftSmoke++; else rightSmoke++;
        }
    }
    static void tick(Minecraft game,String name) {
        String pose="";
        for(String candidate:ATTACHMENT_POSES) if(has("pose-"+candidate)) pose=candidate;
        if(pose.isEmpty() || has("view-"+pose+"-"+name)) return;
        boolean owner=name.equals("HexTester");
        var wearer=game.level.players().stream().filter(p->p.getScoreboardName().equals("HexTester")).findFirst().orElse(null);
        if(wearer==null) return;
        if(!previous.equals(pose)) { previous=pose; settled=0; }
        if(owner) {
            game.options.keyShift.setDown(pose.equals("locked"));
            game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            game.options.fov().set(50);
        } else {
            var delta=wearer.position().add(0,.95,0).subtract(game.player.getEyePosition());
            game.player.setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
            game.player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y,Math.hypot(delta.x,delta.z))));
            game.options.fov().set(32);
        }
        if(!game.gui.hud.isHidden()) game.gui.hud.toggle();
        var state=(AvatarRenderState)game.getEntityRenderDispatcher().getRenderer(wearer).createRenderState(wearer,1);
        for(var slot:Hexagens.SUIT.keySet()) models.computeIfAbsent(slot,SuitGeometry::bake).setupAnim(state);
        var legs=models.get(EquipmentSlot.LEGS).leftLeg;
        var chest=models.get(EquipmentSlot.CHEST);
        var head=models.get(EquipmentSlot.HEAD).head;
        var foot=models.get(EquipmentSlot.FEET).leftLeg;
        boolean fitted=!pose.equals("removed");
        for(var part:java.util.List.of(legs.getChild("brace_upper"),legs.getChild("impulse_coil"),head.getChild("assay_loupe"),
                head.getChild("surveyor_vane"),chest.body.getChild("vector_nozzle_left"),chest.body.getChild("vector_nozzle_right"),chest.leftArm.getChild("tether_guide"),
                chest.rightArm.getChild("bore_ram"),foot.getChild("quiet_step_pad"),foot.getChild("brake_housing")))
            if(part.visible!=fitted) return;
        check(legs.getChild("base_rear").visible,"Base rear plate vanished");
        float travel=legs.getChild("brace_upper").y;
        if(pose.equals("locked") && travel>0 && travel<1) closing=true;
        if(pose.equals("reopened") && travel>0 && travel<1) opening=true;
        if(pose.equals("locked") ? travel<.999f : fitted && travel>.001f) return;
        if(pose.equals("locked")) check(closing,"Brace snapped shut on "+name);
        if(pose.equals("reopened")) check(opening,"Brace snapped open on "+name);
        boolean flight=pose.equals("flight");
        exhaustWearer=flight ? wearer : null;
        for(String side:java.util.List.of("left","right")) {
            var nozzle=chest.body.getChild("vector_nozzle_"+side);
            var plume=chest.body.getChild("vector_plume_"+side);
            check(plume.isEmpty(),"Solid plume still present in the armor pass");
            if(plume.visible!=flight || flight && (Math.abs(nozzle.xRot-Math.toRadians(15))>.001
                    || Math.abs(plume.zRot-nozzle.zRot)>.001 || Math.abs(plume.xRot-nozzle.xRot)>.001)) return;
        }
        if(flight) check(chest.body.getChild("vector_nozzle_left").zRot<0 && chest.body.getChild("vector_nozzle_right").zRot>0,"Pods did not hinge apart");
        if(flight && (coreAlpha.size()<2 || haloAlpha.size()<2 || leftSmoke==0 || rightSmoke==0)) return;
        if(++settled!=10) return;
        if(flight)System.out.println("AFTERHOURS_EXHAUST_OK "+name+" alpha samples="+coreAlpha.size()+"/"+haloAlpha.size()+" smoke="+leftSmoke+"/"+rightSmoke);
        // Rendering a second, unequipped player through the same cached armor model must clear all moving parts.
        if(!owner) {
            var witness=(AvatarRenderState)game.getEntityRenderDispatcher().getRenderer(game.player).createRenderState(game.player,1);
            chest.setupAnim(witness);
            check(!chest.body.getChild("vector_nozzle_left").visible && !chest.body.getChild("vector_nozzle_right").visible,"Flight pods leaked onto the witness");
        }
        String captured=pose;
        Screenshot.grab(game.gameDirectory,"attachments-"+pose+".png",game.gameRenderer.mainRenderTarget(),1,c->mark("view-"+captured+"-"+name));
    }
    private AttachmentView() {}
}
