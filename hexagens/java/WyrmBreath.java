package net.kyaulabs.hexagens;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The charge and hit ray share the mouth and neck pivot sampled from the baked Wyrm. */
public final class WyrmBreath {
    public static final int CHARGE = 6, FIRE = 56, END = 80;
    public static final double RADIUS = .125;
    private static final double[][] POSES = load();

    private WyrmBreath() {}

    public static float pitch(float age, float aimDegrees) {
        float weight = Math.min(Mth.clamp(age / 15, 0, 1),
                Mth.clamp((HuntMove.BREATH.ticks - age) / (HuntMove.BREATH.ticks - END), 0, 1));
        return (float)Math.toRadians(aimDegrees) * weight;
    }

    public static Vec3 mouthOffset(float age, float pitch, float yaw, float scale) {
        double frame = Mth.clamp(age / (double)HuntMove.BREATH.ticks, 0, 1) * (POSES.length - 1);
        int key = Math.min(POSES.length - 2, (int)frame);
        double f = frame - key;
        double[] a = POSES[key], b = POSES[key + 1];
        Vec3 pivot = new Vec3(Mth.lerp(f,a[0],b[0]),Mth.lerp(f,a[1],b[1]),Mth.lerp(f,a[2],b[2]));
        Vec3 mouth = new Vec3(Mth.lerp(f,a[3],b[3]),Mth.lerp(f,a[4],b[4]),Mth.lerp(f,a[5],b[5]));
        return mouth.subtract(pivot).xRot(-pitch).add(pivot).scale(scale).yRot((float)-Math.toRadians(yaw));
    }

    private static double[][] load() {
        try (var stream = Objects.requireNonNull(WyrmBreath.class.getResourceAsStream(
                "/assets/hexagens/animations/wyrm_breath.json"));
             var input = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return new Gson().fromJson(input, double[][].class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
