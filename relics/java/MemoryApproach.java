package net.kyaulabs.relics.client;

import net.kyaulabs.relics.MemoryCue;
import net.minecraft.client.Minecraft;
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
        for (int angle : new int[]{0, 35, -35, 70, -70, 115, -115, 180}) {
            var side = preferred.yRot((float)Math.toRadians(angle));
            for (double height : new double[]{1, .4, .08}) {
                var wanted = group.add(side.x, side.y * height, side.z);
                var candidate = visibleEye(game, subject, wanted);
                double distance = candidate.distanceTo(subject);
                int visible = 0;
                for (var person : people) {
                    var center = person.getEyePosition().add(0, -.55, 0);
                    if (visibleEye(game, center, candidate).distanceToSqr(candidate) < .05) visible++;
                }
                double score = visible * 40 + distance - Math.abs(angle) * .005;
                if (distance > 1 && score > bestScore) { best = candidate; bestScore = score; }
            }
        }
        return new MemoryApproach(best, group, path.sample(cue, 0));
    }

    private static Vec3 visibleEye(Minecraft game, Vec3 subject, Vec3 wanted) {
        var hit = game.level.clip(new ClipContext(subject, wanted, ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE, game.player));
        if (hit.getType() == HitResult.Type.MISS) return wanted;
        var ray = wanted.subtract(subject).normalize();
        return hit.getLocation().subtract(ray.scale(.18));
    }

    MemoryCameraPath.Shot sample(Minecraft game, double fraction) {
        double t = Math.clamp((fraction - .10) / .90, 0, 1);
        t = t * t * (3 - 2 * t);
        var target = group.lerp(entry.target(), t);
        return new MemoryCameraPath.Shot(visibleEye(game, target, eye.lerp(entry.eye(), t)), target);
    }
}
