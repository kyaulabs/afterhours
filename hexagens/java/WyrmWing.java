package net.kyaulabs.hexagens;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Impact times and baked contact points for the Wyrm's two forward claps. */
public final class WyrmWing {
    // Both wings are at the forward limit at these ticks of the 80-tick clip.
    public static final int FIRST_CLAP = 35, SECOND_CLAP = 53, RECOVERY = 63;
    public static final double RANGE = 7, ARC_COS = .64;
    private static final double[][][] KNUCKLES = loadKnuckles();

    private WyrmWing() {}

    static Vec3 knuckle(int tick, int wing) {
        double frame = Mth.clamp(tick / (double) HuntMove.WING.ticks, 0, 1) * (KNUCKLES.length - 1);
        int key = Math.min(KNUCKLES.length - 2, (int) frame);
        double[] a = KNUCKLES[key][wing], b = KNUCKLES[key + 1][wing];
        double blend = frame - key;
        return new Vec3(Mth.lerp(blend, a[0], b[0]), Mth.lerp(blend, a[1], b[1]), Mth.lerp(blend, a[2], b[2]));
    }

    private static double[][][] loadKnuckles() {
        try (var stream = Objects.requireNonNull(WyrmWing.class.getResourceAsStream(
                "/assets/hexagens/animations/wyrm_wing.json"));
             var input = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return new Gson().fromJson(input, double[][][].class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
