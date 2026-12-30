package net.kyaulabs.hexagens.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.google.gson.Gson;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.kyaulabs.hexagens.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.*;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class HuntRenderer extends EntityRenderer<HuntBoss,HuntRenderer.State> {
    private final CreatureMesh.Mesh mesh;
    private final RenderType skin, glow;
    private final boolean wyrm;
    private final int intervals;
    private static final RenderType PAW_SHADOW = RenderTypes.entityTranslucent(
            Identifier.withDefaultNamespace("textures/misc/shadow.png"));
    private record Foot(int[] sole, Segment[] segments) {}
    private record Segment(int first, int[] weights) {}
    private record Neck(int[][] ranges, float[][] pivots) {}
    private static final Neck NECK = readAnimation("wyrm_neck", Neck.class);
    private static final Foot[] FEET = readAnimation("wyrm_feet", Foot[].class);

    private static <T> T readAnimation(String name, Class<T> type) {
        try (var input = new InputStreamReader(Objects.requireNonNull(HuntRenderer.class.getResourceAsStream(
                "/assets/hexagens/animations/" + name + ".json")), StandardCharsets.UTF_8)) {
            return new Gson().fromJson(input, type);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
    static void register(){
        for(var hunt:VoidHunt.values())EntityRendererRegistry.register(hunt.type,ctx->new HuntRenderer(ctx,hunt));
        EntityRendererRegistry.register(HuntLimb.TYPE,NoopRenderer::new);
    }
    private HuntRenderer(EntityRendererProvider.Context ctx,VoidHunt hunt) {
        super(ctx);
        mesh = CreatureMesh.load(hunt.id);
        wyrm = hunt == VoidHunt.WYRM;
        intervals = wyrm ? WyrmClimb.INTERVALS : hunt == VoidHunt.COIL ? 32 : 8;
        if (wyrm) {
            shadowRadius = 3.1f;
            shadowStrength = .67f;
        }
        var texture = Hexagens.id(switch (hunt) {
            case WYRM -> "textures/entity/wyrm_skin.png";
            case COIL -> "textures/entity/hunt_skin.png";
            case FLINT, HART -> "textures/entity/stone_hunts.png";
        });
        skin = RenderTypes.entitySolid(texture);
        glow = RenderTypes.eyes(texture);
    }
    static class State extends EntityRenderState {
        int index,overlay;
        float blend,yaw,pitch,scale,undertowBlend;
        int[] glimpse;
        Vec3 climbOffset = Vec3.ZERO;
        float breathAge = -1;
        Vec3 breathRay = Vec3.ZERO;
        WyrmEffects.Wave wingWave;
        final float[] terrain = new float[FEET.length];
        final float[] pawX = new float[FEET.length], pawZ = new float[FEET.length], pawContact = new float[FEET.length];
    }
    @Override public State createRenderState(){return new State();}
    @Override protected AABB getBoundingBoxForCulling(HuntBoss boss,float partial){
        AABB bounds = boss.getBoundingBox().inflate(9*boss.hunt.scale);
        return boss.motion()==HuntMove.BREATH ? bounds.expandTowards(boss.breathRay()) : bounds;
    }
    @Override public void extractRenderState(HuntBoss boss,State state,float partial){
        super.extractRenderState(boss,state,partial);
        HuntMove move=boss.motion();
        int clip=move.ordinal();
        if(boss.side()<0)clip=switch(move){case ROLL->12;case HOOK->13;case WING->14;default->clip;};
        float age=boss.age()+partial;
        float t=age/move.ticks;
        t=move==HuntMove.WALK||move==HuntMove.REST?t-Mth.floor(t):Mth.clamp(t,0,1);
        state.undertowBlend = 1;
        if (boss.hunt == VoidHunt.COIL) {
            if (move == HuntMove.ARRIVE || move == HuntMove.HAUL || move == HuntMove.WALK) {
                var stroke = boss.coilStroke(move, age);
                // Four directional swims follow the standard clips in the Evercoil bake.
                clip = stroke == HuntBoss.CoilStroke.LIFT ? HuntMove.WALK.ordinal() : 14 + stroke.ordinal();
                if (move != HuntMove.WALK) t = HuntBoss.coilFlightPhase(move, age);
            } else if (move == HuntMove.REST) {
                clip = HuntMove.WALK.ordinal();
                t = 0;
            } else if (move == HuntMove.UNDERTOW) {
                // Ease in and out through the open pose at the end of a flight stroke.
                float edge = Mth.clamp(Math.min(age, move.ticks - age) / 8, 0, 1);
                state.undertowBlend = edge * edge * (3 - 2 * edge);
            }
        }
        float frame=t*intervals;
        int first=Math.min(intervals-1,(int)frame);
        state.index=clip*(intervals+1)+first;state.blend=frame-first;
        state.yaw=boss.getYRot(partial);
        state.scale=boss.hunt.scale;
        state.glimpse=RiftGlimpse.sample(boss);
        if (wyrm) {
            Arrays.fill(state.terrain, 0);
            Arrays.fill(state.pawContact, 0);
            state.climbOffset = Vec3.ZERO;
            if (move == HuntMove.ARRIVE) {
                Vec3 pose = WyrmClimb.renderPosition(boss.mark(), boss.getDirection(), t);
                Vec3 delta = pose.subtract(state.x, state.y, state.z);
                // Use the same phase for the grip and the body, independent of packet interpolation.
                if (delta.lengthSqr() < 9) state.climbOffset = delta;
            } else if (boss.onGround()) {
                plantOnTerrain(boss, state);
            }
        }
        state.breathAge = move==HuntMove.BREATH && wyrm ? age : -1;
        state.pitch = state.breathAge>=0 ? WyrmBreath.pitch(age,boss.aimPitch()) : 0;
        state.breathRay = state.breathAge>=WyrmBreath.FIRE ? boss.breathRay() : Vec3.ZERO;
        state.wingWave = move==HuntMove.WING && wyrm ? WyrmEffects.wave(boss,age,state.yaw,new Vec3(state.x,state.y,state.z)) : null;
        state.overlay=OverlayTexture.pack(0,OverlayTexture.v(boss.hurtTime>0||boss.deathTime>0));
    }

    private void plantOnTerrain(HuntBoss boss, State state) {
        var level = boss.level();
        var a = mesh.poses()[state.index];
        var b = mesh.poses()[state.index+1];
        double sine = Math.sin(Math.toRadians(state.yaw));
        double cosine = Math.cos(Math.toRadians(state.yaw));
        for (int foot = 0; foot < FEET.length; foot++) {
            int[] sole = FEET[foot].sole();
            float localX = 0, localZ = 0, soleY = Float.POSITIVE_INFINITY;
            for (int vertex = sole[0]; vertex < sole[1]; vertex++) {
                localX += Mth.lerp(state.blend,a[vertex*3],b[vertex*3]);
                localZ += Mth.lerp(state.blend,a[vertex*3+2],b[vertex*3+2]);
                soleY = Math.min(soleY, Mth.lerp(state.blend,a[vertex*3+1],b[vertex*3+1]));
            }
            float scale = state.scale / (2048 * (sole[1] - sole[0]));
            double x = state.x + (localX*cosine - localZ*sine)*scale;
            double z = state.z + (localX*sine + localZ*cosine)*scale;
            BlockPos pos = BlockPos.containing(x,state.y+1.2,z);
            if (!level.hasChunkAt(pos)) continue;
            for (int depth = 0; depth < 4; depth++, pos = pos.below()) {
                var shape = level.getBlockState(pos).getCollisionShape(level,pos);
                if (shape.isEmpty()) continue;
                double top = pos.getY() + shape.max(Direction.Axis.Y,x-pos.getX(),z-pos.getZ());
                double difference = top - state.y;
                if (difference > 1.18 || difference < -1.38) continue;
                state.terrain[foot] = (float)(difference/state.scale);
                state.pawX[foot] = localX*scale/state.scale;
                state.pawZ[foot] = localZ*scale/state.scale;
                state.pawContact[foot] = Mth.clamp(1 - soleY/610, 0, 1);
                break;
            }
        }
    }

    @Override public void submit(State s,PoseStack stack,SubmitNodeCollector out,CameraRenderState camera) {
        super.submit(s,stack,out,camera);
        if(s.isInvisible)return;
        stack.pushPose();
        stack.translate(s.climbOffset.x,s.climbOffset.y,s.climbOffset.z);
        stack.rotateDegrees(Axis.YP,-s.yaw);
        stack.scale(s.scale,s.scale,s.scale);
        var a=mesh.poses()[s.index];var b=mesh.poses()[s.index+1];
        float[] positions=new float[a.length];
        var open = s.undertowBlend < 1 ? mesh.poses()[HuntMove.WALK.ordinal() * (intervals + 1)] : null;
        for (int i = 0; i < a.length; i++) {
            float position = Mth.lerp(s.blend, a[i], b[i]);
            positions[i] = (open == null ? position : Mth.lerp(s.undertowBlend, open[i], position)) / 2048f;
        }
        if (wyrm) {
            for (int foot = 0; foot < FEET.length; foot++) {
                float height = s.terrain[foot]/255;
                if (height == 0) continue;
                for (var segment : FEET[foot].segments())
                    for (int i = 0; i < segment.weights().length; i++)
                        positions[3*(segment.first()+i)+1] += height*segment.weights()[i];
            }
        }
        if(s.pitch!=0) {
            // Pitch the exported neck/head vertices about the first cervical joint.
            double sn=Math.sin(s.pitch),cs=Math.cos(s.pitch);
            float[] base = NECK.pivots()[s.index], next = NECK.pivots()[s.index+1];
            float py = Mth.lerp(s.blend, base[1], next[1]), pz = Mth.lerp(s.blend, base[2], next[2]);
            for(int[] range:NECK.ranges())for(int v=range[0]*3;v<range[1]*3;v+=3) {
                double y=positions[v+1]-py,z=positions[v+2]-pz;
                positions[v+1]=(float)(py+y*cs-z*sn);positions[v+2]=(float)(pz+y*sn+z*cs);
            }
        }
        for (int group = 0; group < mesh.groups().size(); group++) {
            var tris=mesh.groups().get(group);
            if (tris.isEmpty()) continue;
            int light = group == 2 ? LightCoordsUtil.FULL_BRIGHT : LightCoordsUtil.lightCoordsWithEmission(s.lightCoords, 6);
            SubmitNodeCollector.CustomGeometryRenderer draw = (pose, buf) -> {
                for(var tri:tris)tri.draw(positions,pose,buf,light,s.overlay);
            };
            out.submitCustomGeometry(stack,skin,draw);
            if(group==2)out.order(1).submitCustomGeometry(stack,glow,draw);
            else {
                // The Void has no skylight. Let the side planes remain in shadow
                // while the top of the shell, antlers and mantle catch starlight.
                float strength = wyrm ? (group == 1 ? 1.4504f : 1.2284f) : .68f;
                out.order(1).submitCustomGeometry(stack, glow, (pose, buf) -> {
                    for (var tri : tris) tri.draw(positions, pose, buf, LightCoordsUtil.FULL_BRIGHT, s.overlay, strength);
                });
            }
        }
        if (wyrm) drawPawShadows(s,stack,out);
        RiftGlimpse.draw(s.glimpse,stack,out);
        stack.popPose();
        if (wyrm) {
            WyrmEffects.breath(s,stack,out);
            WyrmEffects.drawWave(s.wingWave,stack,out);
        }
    }

    private static void drawPawShadows(State state, PoseStack stack, SubmitNodeCollector out) {
        for (int foot = 0; foot < FEET.length; foot++) {
            if (state.pawContact[foot] == 0) continue;
            float x = state.pawX[foot], z = state.pawZ[foot], y = state.terrain[foot] + .004f;
            int color = Math.round(178 * state.pawContact[foot]) << 24;
            out.order(1).submitCustomGeometry(stack, PAW_SHADOW, (pose, vertices) -> {
                for (int corner = 0; corner < 4; corner++) {
                    float u = corner < 2 ? 0 : 1;
                    float v = corner == 0 || corner == 3 ? 0 : 1;
                    vertices.addVertex(pose, x + (u - .5f)*1.24f,y,z + (v - .5f)*1.34f)
                            .setColor(color).setUv(u,v).setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose,0,1,0);
                }
            });
        }
    }
}
