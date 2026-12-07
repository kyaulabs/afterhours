package net.kyaulabs.hexagens;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The entity and the baked paw placements use the same ledge-relative path. */
public record WyrmClimb(Vec3 lip, Direction inward) {
    private static final double SCALE = VoidHunt.WYRM.scale;
    private static final double[][] PATH = path();
    public static final int INTERVALS = PATH.length - 1;

    private static double[][] path() {
        try (var input = new InputStreamReader(Objects.requireNonNull(WyrmClimb.class.getResourceAsStream(
                "/assets/hexagens/animations/wyrm_climb.json")), StandardCharsets.UTF_8)) {
            return new Gson().fromJson(input, double[][].class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    static WyrmClimb find(ServerLevel level, HuntBoss boss, BlockPos floor, Direction preferred) {
        for (var outward : List.of(preferred, preferred.getClockWise(), preferred.getCounterClockWise(), preferred.getOpposite())) {
            Direction across = outward.getClockWise();
            for (int side : new int[]{0, 2, -2, 4, -4, 6, -6}) {
                BlockPos line = floor.relative(across, side);
                for (int distance = 1; distance <= 38; distance++) {
                    BlockPos outside = line.relative(outward, distance);
                    if (HuntBoss.floorAt(level, outside.above(5), 15) != null) continue;
                    Direction inward = outward.getOpposite();
                    Vec3 top = HuntBoss.floorAt(level, outside.relative(inward).above(7), 18);
                    if (top == null) continue;
                    var climb = new WyrmClimb(top.relative(outward, .5), inward);
                    if (climb.fits(level, boss)) return climb;
                    break;
                }
            }
        }
        return null;
    }

    Vec3 position(double phase) {
        return lip.add(offset(inward, phase));
    }

    public static Vec3 renderPosition(BlockPos landing, Direction inward, double phase) {
        return Vec3.atBottomCenterOf(landing).add(offset(inward, phase)).subtract(offset(inward, 1));
    }

    private static Vec3 offset(Direction inward, double phase) {
        double frame = Mth.clamp(phase, 0, 1) * INTERVALS;
        int key = Math.min(INTERVALS - 1, (int) frame);
        double fraction = frame - key;
        return Vec3.ZERO.relative(inward, SCALE * Mth.lerp(fraction, PATH[key][0], PATH[key+1][0]))
                .add(0, SCALE * Mth.lerp(fraction, PATH[key][1], PATH[key+1][1]), 0);
    }

    private boolean fits(ServerLevel level, HuntBoss boss) {
        if (!hasGrip(level) || !landingSupported(level) || !boss.fits(level, position(1))) return false;
        for (int i = 0; i <= INTERVALS; i++)
            if (!bodyClear(level, boss, position(i / (double) INTERVALS))) return false;
        return true;
    }

    boolean hasGrip(ServerLevel level) {
        var across = inward.getClockWise();
        return supported(level, lip.relative(inward,.28).relative(across,1.60*SCALE), 1)
                && supported(level, lip.relative(inward,.28).relative(across,-1.60*SCALE), 1);
    }

    boolean landingSupported(ServerLevel level) {
        var center = position(1);
        var across = inward.getClockWise();
        for (int side : new int[]{-1, 1}) {
            if (!supported(level, center.relative(inward,1.63*SCALE).relative(across,side*1.60*SCALE), 2)
                    || !supported(level, center.relative(inward,-1.71*SCALE).relative(across,side*1.55*SCALE), 2))
                return false;
        }
        return true;
    }

    private static boolean supported(ServerLevel level, Vec3 sole, int depth) {
        var top = HuntBoss.floorAt(level, BlockPos.containing(sole.add(0,-.04,0)), depth);
        return top != null;
    }

    boolean bodyClear(ServerLevel level, HuntBoss boss, Vec3 root) {
        // Test the hanging torso. The encounter's broad combat box overlaps the lip
        // while the smaller torso is still clear and the claws bear the weight.
        Vec3 center = root.relative(inward, -.24 * SCALE);
        boolean northSouth = inward.getAxis() == Direction.Axis.Z;
        double x = SCALE * (northSouth ? 1.35 : 1.22);
        double z = SCALE * (northSouth ? 1.22 : 1.35);
        var body = new AABB(center.x-x,root.y+.94*SCALE,center.z-z,center.x+x,root.y+4.13*SCALE,center.z+z);
        return level.getWorldBorder().isWithinBounds(body) && level.noCollision(boss, body);
    }
}
