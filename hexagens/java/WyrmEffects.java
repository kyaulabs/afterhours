package net.kyaulabs.hexagens.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.kyaulabs.hexagens.Hexagens;
import net.kyaulabs.hexagens.HuntBoss;
import net.kyaulabs.hexagens.WyrmBreath;
import net.kyaulabs.hexagens.WyrmWing;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

final class WyrmEffects {
    private static final Identifier ENERGY_PIXEL = Hexagens.id("textures/entity/wyrm_energy.png");
    private static final RenderType ENERGY = RenderTypes.entityTranslucentEmissive(ENERGY_PIXEL);
    private static final RenderType CORE = RenderTypes.beaconBeam(ENERGY_PIXEL,false);
    private static final Vec3 UP = new Vec3(0,1,0);
    private static final Vec3 SIDE = new Vec3(1,0,0);
    private static final int WAVE_SEGMENTS = 28;
    private static final double WAVE_LIFETIME = 9;
    private static final double HALF_ARC = Math.toDegrees(Math.acos(WyrmWing.ARC_COS));

    record Wave(Vec3[] directions, float[] reaches, double radius, double progress) {}

    private WyrmEffects() {}

    static void breath(HuntRenderer.State state, PoseStack stack, SubmitNodeCollector out) {
        float age = state.breathAge;
        if (age < WyrmBreath.CHARGE || age >= WyrmBreath.END) return;
        Vec3 mouth = WyrmBreath.mouthOffset(age,state.pitch,state.yaw,state.scale);
        float midpoint = (WyrmBreath.FIRE+WyrmBreath.END)*.5f;
        float drain = Mth.clamp((age-midpoint)/8,0,1);
        if (drain < 1) {
            float growth = Math.min(1,(age-WyrmBreath.CHARGE)/(WyrmBreath.FIRE-WyrmBreath.CHARGE));
            double radius = Mth.lerp(growth*(.68+.32*growth),.035,1.1)*(1-drain*drain*(3-2*drain));
            // The beacon pipeline gives the opaque energy full emission over the Void sky.
            out.submitCustomGeometry(stack,CORE,(pose,buf) -> charge(pose,buf,mouth,radius,age));
            out.order(2).submitCustomGeometry(stack,ENERGY,(pose,buf) -> sphere(pose,buf,mouth,radius,age*-.08,0x7738df,.44));
        }
        if (age >= WyrmBreath.FIRE && state.breathRay.lengthSqr() > 1e-4) {
            Vec3 end = mouth.add(state.breathRay);
            out.submitCustomGeometry(stack,CORE,(pose,buf) -> tube(pose,buf,mouth,end,WyrmBreath.RADIUS,8,0xffb637ff,true));
        }
    }

    private static void charge(PoseStack.Pose pose, VertexConsumer buf, Vec3 center, double radius, float age) {
        sphere(pose,buf,center,radius*.83,age*.09,0x8437dc,1);
        for (int arc=0;arc<3;arc++) {
            double tilt = -.93+arc*.87;
            int color = arc==1 ? 0xa64dff : 0x12aadd;
            Vec3 previous = arcPoint(center,radius,tilt,age,arc,0);
            for (int step=1;step<=9;step++) {
                Vec3 next = arcPoint(center,radius,tilt,age,arc,step);
                double width = Math.min(.045,radius*.13)*(.84+.16*Math.sin(age*1.6+step*.86+arc*2));
                tube(pose,buf,previous,next,width,4,tint(color,1),false);
                previous = next;
            }
        }
    }

    private static Vec3 arcPoint(Vec3 center, double radius, double tilt, float age, int arc, int step) {
        double phase = age*(arc==1 ? -.19 : .17)+arc*2.18+step*.32;
        double jitter = .12*Math.sin(step*4.61+age*1.9+arc*8);
        double width = radius*(1.035+jitter*.51);
        return center.add(new Vec3(Math.cos(phase)*width, jitter*radius, Math.sin(phase)*width).xRot((float)tilt));
    }

    private static void sphere(PoseStack.Pose pose, VertexConsumer buf, Vec3 center,
                               double radius, double turn, int rgb, double opacity) {
        for (int row=0;row<6;row++) {
            double low = Math.PI*row/6, high = Math.PI*(row+1)/6;
            for (int col=0;col<12;col++) {
                double left = turn+Math.TAU*col/12, right = turn+Math.TAU*(col+1)/12;
                int color = tint((row+col)%4==0 ? 0xaa58fa : rgb,opacity);
                point(pose,buf,center.add(spherePoint(radius,low,left)),color);
                point(pose,buf,center.add(spherePoint(radius,high,left)),color);
                point(pose,buf,center.add(spherePoint(radius,high,right)),color);
                point(pose,buf,center.add(spherePoint(radius,low,right)),color);
            }
        }
    }

    private static Vec3 spherePoint(double radius, double latitude, double longitude) {
        double radial = radius*Math.sin(latitude);
        return new Vec3(radial*Math.cos(longitude),radius*Math.cos(latitude),radial*Math.sin(longitude));
    }

    private static void tube(PoseStack.Pose pose, VertexConsumer buf, Vec3 start, Vec3 end,
                             double radius, int sides, int color, boolean cap) {
        Vec3 axis = end.subtract(start).normalize();
        if (axis.lengthSqr()<.5) return;
        Vec3 first = axis.cross(Math.abs(axis.y)>.95 ? SIDE : UP).normalize();
        Vec3 second = axis.cross(first);
        Vec3 left = first.scale(radius);
        for (int i=1;i<=sides;i++) {
            double angle = Math.TAU*i/sides;
            Vec3 right = first.scale(radius*Math.cos(angle)).add(second.scale(radius*Math.sin(angle)));
            point(pose,buf,start.add(left),color);
            point(pose,buf,end.add(left),color);
            point(pose,buf,end.add(right),color);
            point(pose,buf,start.add(right),color);
            if (cap) {
                point(pose,buf,end,color);
                point(pose,buf,end.add(right),color);
                point(pose,buf,end.add(left),color);
                point(pose,buf,end.add(left),color);
            }
            left = right;
        }
    }

    static Wave wave(HuntBoss boss, float age, float yaw, Vec3 position) {
        float tick = age >= WyrmWing.SECOND_CLAP ? WyrmWing.SECOND_CLAP : WyrmWing.FIRST_CLAP;
        double progress = (age-tick)/WAVE_LIFETIME;
        if (progress < 0 || progress >= 1) return null;
        double radius = WyrmWing.RANGE*boss.hunt.scale*(1-.86*(1-progress)*(1-progress));
        Vec3 source = position.add(0,.61,0);
        var directions = new Vec3[WAVE_SEGMENTS+1];
        var reaches = new float[directions.length];
        for (int i=0;i<directions.length;i++) {
            float heading = yaw+(float)(HALF_ARC*(2.0*i/WAVE_SEGMENTS-1));
            directions[i] = Vec3.directionFromRotation(0,heading);
            Vec3 end = boss.level().clip(new ClipContext(source,source.add(directions[i].scale(radius)),
                    ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,boss)).getLocation();
            reaches[i] = (float)source.distanceTo(end);
        }
        return new Wave(directions,reaches,radius,progress);
    }

    static void drawWave(Wave wave, PoseStack stack, SubmitNodeCollector out) {
        if (wave == null) return;
        out.order(2).submitCustomGeometry(stack,ENERGY,(pose,buf) -> {
            double fade = 1-wave.progress()*wave.progress();
            for (int i=0;i<WAVE_SEGMENTS;i++) {
                double along = (i+.5)/WAVE_SEGMENTS;
                double taper = Math.sin(Math.PI*along);
                double back = wave.radius()-1.35;
                double peak = wave.radius()-.32;
                if (Math.max(wave.reaches()[i],wave.reaches()[i+1])<=back)continue;
                double height = .29+.35*taper;
                waveStrip(wave,pose,buf,i,back,.10,peak,height,
                        tint(0x6e3bd9,.10*fade*taper),tint(0x9a76ff,.67*fade*taper));
                waveStrip(wave,pose,buf,i,peak,height,wave.radius(),.21,
                        tint(0x84eeff,.88*fade*taper),tint(0x528afa,.25*fade*taper));
            }
        });
    }

    private static void waveStrip(Wave wave, PoseStack.Pose pose, VertexConsumer buf, int i,
                                  double back, double bottom, double front, double crest, int tail, int edge) {
        point(pose,buf,wavePoint(wave,i,back,bottom),tail);
        point(pose,buf,wavePoint(wave,i,front,crest),edge);
        point(pose,buf,wavePoint(wave,i+1,front,crest),edge);
        point(pose,buf,wavePoint(wave,i+1,back,bottom),tail);
    }

    private static Vec3 wavePoint(Wave wave, int i, double radius, double elevation) {
        return wave.directions()[i].scale(Math.max(0,Math.min(wave.reaches()[i],radius))).add(0,elevation,0);
    }

    private static int tint(int rgb, double alpha) {
        return (int)Math.round(Mth.clamp(alpha,0,1)*255)<<24 | rgb;
    }

    private static void point(PoseStack.Pose pose, VertexConsumer buf, Vec3 p, int color) {
        buf.addVertex(pose,(float)p.x,(float)p.y,(float)p.z).setColor(color).setUv(.5f,.5f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose,0,1,0);
    }
}
