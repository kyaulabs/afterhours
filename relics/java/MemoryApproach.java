package net.kyaulabs.relics.client;

import java.util.ArrayList;
import java.util.List;
import net.kyaulabs.relics.MemoryCue;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Compose an opening shot for the people actually at the site, allowing for walls and trees. */
record MemoryApproach(Vec3 eye, Vec3 group, MemoryCameraPath.Shot entry) {
    static MemoryApproach compose(Minecraft game, MemoryCue cue, MemoryCameraPath path) {
        var wearer = game.player;
        var anchor = Vec3.atCenterOf(cue.origin());
        var people = game.level.players().stream().filter(p -> p == wearer || (!p.isSpectator()
                && !p.isInvisibleTo(wearer) && p.distanceToSqr(anchor) <= 196)).toList();
        var subject = wearer.getEyePosition().add(0, -.55, 0);
        var group = Vec3.ZERO;
        for (var person : people) group = group.add(person.getEyePosition().add(0, -.55, 0));
        group = people.isEmpty() ? subject : group.scale(1.0 / people.size());
        double spread = 0;
        for (var person : people) spread = Math.max(spread, person.position().distanceTo(group));
        var offset = path.wideOffset == null ? new Vec3(-6, 4, 15) : path.wideOffset;
        var preferred = cue.world(offset).subtract(anchor).scale(Math.clamp((spread + 2) / 5.0, 1, 2));
        Vec3 best = subject;
        double bestScore = -1;
        // Keep the wearer in sight. Prefer clear angles that also show the other people.
        for (int angle : new int[]{0, 25, -25, 50, -50, 75, -75, 100, -100, 125, -125, 150, -150, 180}) {
            var side = preferred.yRot((float)Math.toRadians(angle));
            for (double height : new double[]{1, .4, .08}) {
                var wanted = group.add(side.x, side.y * height, side.z);
                var candidate = visibleEye(game, group, visibleEye(game, subject, wanted));
                double distance = candidate.distanceTo(subject);
                double score = composition(game, people, group, candidate) + Math.min(distance, preferred.length()) - Math.abs(angle) * .005;
                if (distance > 1 && score > bestScore) { best = candidate; bestScore = score; }
            }
        }
        return new MemoryApproach(best, group, path.sample(cue, 0));
    }

    private static double composition(Minecraft game, List<? extends Player> people, Vec3 group, Vec3 eye) {
        var forward = group.subtract(eye).normalize();
        var side = forward.cross(new Vec3(0, 1, 0)).normalize();
        var projections = new ArrayList<Double>();
        double score = 0;
        for (var person : people) {
            var head = person.getEyePosition();
            var chest = head.add(0, -.48, 0);
            var shoulder = side.scale(person.getBbWidth() * .52);
            int visible = 0;
            for (var point : List.of(head, chest.add(shoulder), chest.subtract(shoulder), person.position().add(0, .22, 0))) {
                var hit = game.level.clip(new ClipContext(eye, point, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, game.player));
                if (hit.getType() == HitResult.Type.MISS) {
                    visible++;
                    // For a group portrait, a clear face matters more than extra camera distance.
                    if (people.size() > 1 && point == head) score += 750;
                }
            }
            score += visible * 8 + (visible == 4 ? 65 : 0);
            // Project their centers onto the same plane, in blocks at the group's distance.
            var offset = chest.subtract(eye);
            double depth = offset.dot(forward);
            if (depth > 5 && Math.abs(offset.dot(side)) < depth * .65) score += 100;
            projections.add(offset.dot(side) * eye.distanceTo(group) / Math.max(.1, depth));
        }
        projections.sort(Double::compare);
        for (int i = 1; i < projections.size(); i++)
            score += 35 * Math.min(1, (projections.get(i) - projections.get(i - 1)) / 1.2);
        return score;
    }

    static Vec3 visibleEye(Minecraft game, Vec3 subject, Vec3 wanted) {
        var hit = game.level.clip(new ClipContext(subject, wanted, ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE, game.player));
        if (hit.getType() == HitResult.Type.MISS) return wanted;
        var ray = wanted.subtract(subject).normalize();
        return hit.getLocation().subtract(ray.scale(.18));
    }

    // A repaired wall or a hillside can occupy the authored target, even if both keyframes are clear.
    static MemoryCameraPath.Shot clearShot(Minecraft game, MemoryCameraPath.Shot frame) {
        var desired=frame.eye().subtract(frame.target());
        var eye=visibleEye(game,frame.target(),frame.eye());
        if (eye.distanceTo(frame.target())>=1.8) return new MemoryCameraPath.Shot(eye,frame.target());
        for (double rise : new double[]{0,.65,1.4,2.3,3.3}) {
            var target=frame.target().add(0,rise,0);
            for (int angle : new int[]{0,35,-35,70,-70,110,-110,180}) {
                var offset=desired.yRot((float)Math.toRadians(angle));
                var candidate=visibleEye(game,target,target.add(offset));
                if (candidate.distanceTo(target)>=1.8) return new MemoryCameraPath.Shot(candidate,target);
            }
        }
        return new MemoryCameraPath.Shot(eye,frame.target());
    }

    MemoryCameraPath.Shot sample(Minecraft game, double fraction) {
        double t = Math.clamp((fraction - .10) / .90, 0, 1);
        t = t * t * (3 - 2 * t);
        var target = group.lerp(entry.target(), t);
        return new MemoryCameraPath.Shot(visibleEye(game, target, eye.lerp(entry.eye(), t)), target);
    }
}
