package net.kyaulabs.hexagens.client;

import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.kyaulabs.hexagens.*;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Tick each wearer separately, then freeze the interpolated pose for the submitted render state. */
public final class AttachmentMotion {
    private static final Map<AbstractClientPlayer,AttachmentMotion> wearers=new WeakHashMap<>();
    private static final Map<HumanoidRenderState,Frame> frames=new WeakHashMap<>();
    private static final HumanoidModel<AvatarRenderState> cableJoints=new HumanoidModel<>(
            LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE,0),64,64).bakeRoot());
    private static final List<Hex> modules=List.of(Hex.SURVEYOR,Hex.ASSAY,Hex.VECTOR,Hex.BORE,
            Hex.TETHER,Hex.IMPULSE,Hex.BRACE,Hex.BRAKE,Hex.QUIET_STEP,Hex.LIFE_SUPPORT);
    private final float[] last=new float[Hex.values().length], next=last.clone();
    private int installed;
    private Vec3 island,anchor;

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(game->{
            if(game.level==null) { wearers.clear(); return; }
            for(var player:game.level.players()) {
                boolean equipped=Hexagens.SUIT.keySet().stream().anyMatch(slot->player.getItemBySlot(slot).is(Hexagens.SUIT.get(slot)));
                if(equipped) wearers.computeIfAbsent(player,key->new AttachmentMotion()).tick(player);
                else wearers.remove(player);
            }
        });
    }

    private void tick(AbstractClientPlayer p) {
        System.arraycopy(next,0,last,0,next.length);
        installed=0; island=null; anchor=null;
        long now=p.level().getGameTime();
        for(var slot:Hexagens.SUIT.keySet()) {
            var part=HexSuit.piece(p,slot);
            var data=HexSuit.data(part);
            int mask=data.getIntOr("installed",0);
            int enabled=data.getIntOr("enabled",0) & mask;
            installed|=mask;
            var cues=data.getCompoundOrEmpty(HexVisuals.KEY);
            for(var hex:modules) {
                if(hex.slot!=slot) continue;
                int i=hex.ordinal();
                if((mask & hex.bit())==0) { last[i]=next[i]=0; continue; }
                if(hex==Hex.LIFE_SUPPORT) {
                    next[i]=Mth.approach(next[i],1,.12f);
                    continue;
                }
                boolean active=(enabled & hex.bit())!=0 && (hex==Hex.BRACE && p.isCreative()
                        || HexVisuals.active(cues,hex,p.getId(),now));
                float target=0;
                if(active) {
                    target=switch(hex) {
                        case BRACE, ASSAY -> p.isShiftKeyDown() ? 1 : 0;
                        case SURVEYOR -> p.isShiftKeyDown() && p.level().dimension().equals(Hexagens.VOID) ? 1 : 0;
                        case BRAKE -> !p.onGround() && p.getY()<p.yo ? 1 : 0;
                        case IMPULSE -> p.onGround() ? (p.isShiftKeyDown() ? 1 : .65f) : 0;
                        case BORE -> Math.clamp((cues.getLongOr("bore",0)-now)/7f,0,1);
                        default -> 1;
                    };
                    if(hex==Hex.TETHER) {
                        var point=target(cues,"tether");
                        if(p.position().distanceToSqr(point)<=32*32) anchor=point;
                    }
                    if(hex==Hex.SURVEYOR) island=target(cues,"surveyor");
                }
                next[i]=Mth.approach(next[i],target,hex==Hex.BORE ? .6f : .2f);
                if(hex==Hex.VECTOR && active && !p.isInvisible()) VectorExhaust.smoke(p,next[i]);
            }
        }
    }
    private static Vec3 target(CompoundTag data,String key) {
        return new Vec3(data.getDoubleOr(key+"_x",0),data.getDoubleOr(key+"_y",0),data.getDoubleOr(key+"_z",0));
    }

    public record Frame(int installed,float[] travel,float bearing,float climb) {
        float amount(Hex hex) { return travel[hex.ordinal()]; }
    }
    public static Frame frame(HumanoidRenderState state) { return frames.get(state); }

    public static void extract(AbstractClientPlayer p,AvatarRenderState state,float partial) {
        var motion=wearers.get(p);
        if(motion==null || motion.installed==0) { frames.remove(state); return; }
        float[] travel=new float[motion.next.length];
        for(var hex:modules) {
            int i=hex.ordinal();
            travel[i]=Mth.lerp(partial,motion.last[i],motion.next[i]);
        }
        float bearing=0;
        if(motion.island!=null) {
            var delta=motion.island.subtract(p.getPosition(partial));
            double yaw=Math.atan2(-delta.x,delta.z);
            bearing=(float)Math.toRadians(Mth.wrapDegrees(Math.toDegrees(yaw)-Mth.rotLerp(partial,p.yHeadRotO,p.yHeadRot)));
        }
        float climb=(float)Math.clamp((p.getY()-p.yo)*4,0,1);
        frames.put(state,new Frame(motion.installed,travel,bearing,climb));
        if((motion.installed & Hex.TETHER.bit())!=0 && !state.isInvisible) {
            cableJoints.setupAnim(state);
            var wrist=offset(cableJoints.leftArm,1.3f,8.9f,-2.6f,state.bodyRot);
            var spool=offset(cableJoints.body,5.55f,8.12f,.75f,state.bodyRot);
            var origin=p.getPosition(partial);
            cable(state,origin,spool,origin.add(wrist),true);
            if(motion.anchor!=null) cable(state,origin,wrist,motion.anchor,false);
        }
    }
    private static Vec3 offset(ModelPart joint,float x,float y,float z,float bodyYaw) {
        var local=new Vector3f(x,y,z).rotateX(joint.xRot).rotateY(joint.yRot).rotateZ(joint.zRot)
                .add(joint.x,joint.y,joint.z);
        return new Vec3(local.x/16,1.5-local.y/16,-local.z/16).yRot((float)-Math.toRadians(bodyYaw));
    }
    private static void cable(AvatarRenderState state,Vec3 origin,Vec3 mount,Vec3 end,boolean slack) {
        var line=new EntityRenderState.LeashState();
        line.offset=mount; line.start=origin.add(mount); line.end=end; line.slack=slack;
        line.startSkyLight=line.endSkyLight=(state.lightCoords>>20)&15;
        line.startBlockLight=line.endBlockLight=(state.lightCoords>>4)&15;
        if(state.leashStates==null) state.leashStates=new ArrayList<>();
        state.leashStates.add(line);
    }
    private AttachmentMotion() {}
}
