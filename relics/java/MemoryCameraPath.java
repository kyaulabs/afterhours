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

/** Keyframes are local to the site: forward, up, right. Time is a fraction of this memory's duration. */
public final class MemoryCameraPath {
    record Key(double at, Vec3 eye, Vec3 target, boolean cut) {}
    record Caption(double at, String text) {}
    public record Shot(Vec3 eye, Vec3 target) {}
    private final List<Key> keys;
    final Vec3 wideOffset;
    private final List<Caption> captions;
    record Apparition(double at, String subject, Vec3 start, Vec3 end, float scale, float yaw, Identifier sound) {}
    private final List<Apparition> subjects;

    private MemoryCameraPath(List<Key> keys, Vec3 wideOffset, List<Caption> captions, List<Apparition> subjects) {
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
        try (var reader = game.getResourceManager().getResourceOrThrow(path).openAsReader()) {
            var data = JsonParser.parseReader(reader).getAsJsonObject();
            if (data.has("subjects")) for (var entry : data.getAsJsonArray("subjects")) {
                var s = entry.getAsJsonObject();
                subjects.add(new Apparition(s.get("at").getAsDouble(), s.get("subject").getAsString(),
                        vector(s.get("from")), vector(s.get("to")), s.get("scale").getAsFloat(), s.get("yaw").getAsFloat(),
                        Identifier.parse(s.get("sound").getAsString())));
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
        return new MemoryCameraPath(keys, wide, captions, subjects);
    }

    Apparition subject(double fraction) {
        for (var subject : subjects.reversed()) if (fraction >= subject.at()) return subject;
        return null;
    }

    double subjectEnd(Apparition subject) {
        int next = subjects.indexOf(subject) + 1;
        return next == subjects.size() ? 1 : subjects.get(next).at();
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
