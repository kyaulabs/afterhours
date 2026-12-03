package net.kyaulabs.relics.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.kyaulabs.relics.MemoryCue;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.BlockState;

/** Keyframes are local to the site: forward, up, right. Time is a fraction of this memory's duration. */
public final class MemoryCameraPath {
    record Key(double at, Vec3 eye, Vec3 target, boolean cut) {}
    record Caption(double at, String text) {}
    public record Shot(Vec3 eye, Vec3 target) {}
    record Worker(Vec3 start, Vec3 end, int beat) {}
    final List<MemoryScenery.Cell> scenery;
    final Worker worker;
    private final List<Key> keys;
    final Vec3 wideOffset;
    private final List<Caption> captions;
    record Apparition(double at, String subject, Vec3 start, Vec3 end, Vec3 via, float scale, float yaw,
                      Identifier sound, Identifier itemTexture, BlockState before, BlockState after, double switchAt) {
        BlockState blockAt(double fraction) {
            return fraction >= switchAt ? after : before;
        }

        Vec3 position(double t) {
            if (via==null) return start.lerp(end,t);
            double a=start.distanceTo(via), b=via.distanceTo(end), distance=t*(a+b);
            return distance<a ? start.lerp(via,distance/a) : b>0 ? via.lerp(end,(distance-a)/b) : end;
        }
    }
    final List<Apparition> subjects;

    private MemoryCameraPath(List<Key> keys, Vec3 wideOffset, List<Caption> captions, List<Apparition> subjects,
                             List<MemoryScenery.Cell> scenery, Worker worker) {
        this.scenery=List.copyOf(scenery);
        this.worker=worker;
        this.keys = List.copyOf(keys);
        this.wideOffset = wideOffset;
        this.captions = List.copyOf(captions);
        this.subjects = List.copyOf(subjects);
    }

    public static MemoryCameraPath load(Minecraft game, Identifier id) throws IOException {
        var path = Identifier.fromNamespaceAndPath(id.getNamespace(), "memories/" + id.getPath() + ".json");
        var keys = new ArrayList<Key>();
        var captions = new ArrayList<Caption>();
        var subjects = new ArrayList<Apparition>();
        Vec3 wide = null;
        Worker worker=null;
        List<MemoryScenery.Cell> scenery;
        try (var reader = game.getResourceManager().getResourceOrThrow(path).openAsReader()) {
            var data = JsonParser.parseReader(reader).getAsJsonObject();
            scenery=MemoryScenery.load(data);
            if (data.has("worker")) {
                var w=data.getAsJsonObject("worker");
                worker=new Worker(vector(w.get("from")),vector(w.get("to")),w.get("beat").getAsInt()-1);
            }
            if (data.has("subjects")) for (var entry : data.getAsJsonArray("subjects")) {
                var s = entry.getAsJsonObject();
                Identifier texture=null;
                if (s.has("kind") && s.get("kind").getAsString().equals("item")) {
                    var item=Identifier.parse(s.get("subject").getAsString());
                    texture=Identifier.fromNamespaceAndPath(item.getNamespace(),"textures/item/"+item.getPath()+".png");
                }
                String subject=s.get("subject").getAsString();
                BlockState before=null, after=null;
                double switchAt=1;
                if (texture==null && !subject.equals("villager")) {
                    before=MemoryScenery.state(s.has("state") ? s.get("state").getAsString() : subject);
                    after=before;
                    if (s.has("switch")) {
                        var change=s.getAsJsonObject("switch");
                        switchAt=change.get("at").getAsDouble();
                        after=MemoryScenery.state(change.get("state").getAsString());
                        if (!(switchAt>=0 && switchAt<=1) || !after.is(before.getBlock()))
                            throw new IOException("Invalid block transition for "+subject+" in "+id);
                    }
                }
                subjects.add(new Apparition(s.get("at").getAsDouble(), subject,
                        vector(s.get("from")), vector(s.get("to")), s.has("via") ? vector(s.get("via")) : null, s.get("scale").getAsFloat(), s.get("yaw").getAsFloat(),
                        Identifier.parse(s.get("sound").getAsString()),texture,before,after,switchAt));
            }
            if (data.has("wideOffset")) wide = vector(data.get("wideOffset"));
            if (data.has("captions")) for (var entry : data.getAsJsonArray("captions")) {
                var c = entry.getAsJsonObject();
                var at = c.get("at").getAsDouble();
                String text = c.get("text").getAsString();
                if (!Double.isFinite(at) || at < 0 || at >= 1 || text.isBlank()
                        || !captions.isEmpty() && at <= captions.getLast().at())
                    throw new IllegalArgumentException("Invalid memory caption in " + id);
                captions.add(new Caption(at, text));
            }
            var frames = data.getAsJsonArray("camera");
            for (var frame : frames) {
                var k = frame.getAsJsonObject();
                double at = k.get("at").getAsDouble();
                var eye = vector(k.get("eye"));
                var target = vector(k.get("target"));
                if (!Double.isFinite(at) || at < 0 || at > 1 || eye.distanceToSqr(target) < .0001
                        || !keys.isEmpty() && at <= keys.getLast().at())
                    throw new IllegalArgumentException("Invalid camera key in " + id);
                keys.add(new Key(at, eye, target, k.has("cut") && k.get("cut").getAsBoolean()));
            }
        }
        if (keys.size() < 2 || keys.getFirst().at() != 0 || keys.getLast().at() != 1)
            throw new IllegalArgumentException("Camera track must cover the full memory: " + id);
        return new MemoryCameraPath(keys, wide, captions, subjects,scenery,worker);
    }

    Apparition subject(double fraction) {
        for (var subject : subjects.reversed()) if (fraction >= subject.at()) return subject;
        return null;
    }

    double subjectEnd(Apparition subject) {
        int next = subjects.indexOf(subject) + 1;
        return next == subjects.size() ? 1 : subjects.get(next).at();
    }

    double actionProgress(Apparition part, double fraction, int duration) {
        double start = Math.max(part.at(), MemoryGhosts.REVEAL_TICKS / (double) duration);
        return Math.clamp((fraction - start) / (subjectEnd(part) - start), 0, 1);
    }

    /** Choose one unobstructed angle for a whole beat so a wall cannot push the eye inside its subject. */
    MemoryCameraPath fitToSite(Minecraft game, MemoryCue cue) {
        if (subjects.isEmpty()) return this;
        var fitted = new ArrayList<Key>();
        for (var subject : subjects) {
            double end = subjectEnd(subject);
            var beat = keys.stream().filter(k -> k.at >= subject.at && (k.at < end || end == 1)).toList();
            double best = -1;
            var choice = beat;
            search:
            for (double angle : new double[]{0, 35, -35, 70, -70, 110, -110, 180}) {
                for (double up : new double[]{0, 1.2, 2.6}) {
                    var candidate = new ArrayList<Key>();
                    double clearance = 1;
                    for (var key : beat) {
                        var offset = key.eye.subtract(key.target).yRot((float)Math.toRadians(angle)).add(0, up, 0);
                        var eye = key.target.add(offset);
                        candidate.add(new Key(key.at, eye, key.target, key.cut));
                        var current = candidate.getLast();
                        var previous = candidate.size()>1 ? candidate.get(candidate.size()-2)
                                : fitted.isEmpty() ? current : fitted.getLast();
                        int steps = key.cut || previous==current ? 1 : 6;
                        for (int step=1; step<=steps; step++) {
                            double t=step/(double)steps;
                            var worldEye=cue.world(previous.eye.lerp(eye,t));
                            var center=cue.world(previous.target.lerp(key.target,t));
                            var shoulder=worldEye.subtract(center).cross(new Vec3(0,1,0)).normalize().scale(.32);
                            for (var aim : List.of(center,center.add(shoulder),center.subtract(shoulder),center.add(0,.28,0))) {
                                var visible=MemoryApproach.visibleEye(game,aim,worldEye);
                                clearance=Math.min(clearance,visible.distanceTo(aim)/worldEye.distanceTo(aim));
                            }
                        }
                    }
                    if (clearance > best) {
                        best = clearance;
                        choice = candidate;
                    }
                    if (best > .999) break search;
                }
            }
            fitted.addAll(choice);
        }
        return new MemoryCameraPath(fitted, wideOffset, captions, subjects,MemoryScenery.missing(game,cue,scenery),worker);
    }

    String caption(double fraction) {
        for (int i = captions.size() - 1; i >= 0; i--) {
            var c = captions.get(i);
            if (fraction >= c.at) return c.text;
        }
        return null;
    }

    private static Vec3 vector(JsonElement value) {
        var xyz = value.getAsJsonArray();
        if (xyz.size() != 3) throw new IllegalArgumentException("Camera points have three coordinates");
        var point = new Vec3(xyz.get(0).getAsDouble(), xyz.get(1).getAsDouble(), xyz.get(2).getAsDouble());
        if (!Double.isFinite(point.lengthSqr())) throw new IllegalArgumentException("Non-finite camera point");
        return point;
    }

    public Shot sample(MemoryCue cue, double time) {
        double fraction = Math.clamp(time / cue.ticks(), 0, 1);
        Key previous = keys.getFirst();
        for (int i = 1; i < keys.size(); i++) {
            Key next = keys.get(i);
            if (fraction < next.at()) {
                double u = next.cut() ? 0 : (fraction - previous.at()) / (next.at() - previous.at());
                u = u * u * (3 - 2 * u);
                return new Shot(cue.world(previous.eye().lerp(next.eye(), u)),
                        cue.world(previous.target().lerp(next.target(), u)));
            }
            previous = next;
        }
        return new Shot(cue.world(previous.eye()), cue.world(previous.target()));
    }
}
