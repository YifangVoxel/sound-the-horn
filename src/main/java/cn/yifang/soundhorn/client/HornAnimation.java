package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.SoundHorn;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;

final class HornAnimation {
    record Key(float time, Vector3f value, boolean smooth) {}

    record Track(List<Key> keys, Vector3f fallback, boolean loop) {
        Vector3f sample(float time) {
            if (keys.isEmpty()) return new Vector3f(fallback);
            for (int i = 1; i < keys.size(); i++) {
                Key right = keys.get(i);
                if (time >= right.time) continue;
                Key left = keys.get(i - 1);
                float fraction = Mth.clamp((time - left.time) / (right.time - left.time), 0, 1);
                if (!left.smooth && !right.smooth) return new Vector3f(left.value).lerp(right.value, fraction);
                Key before = keys.get(i > 1 ? i - 2 : loop ? keys.size() - 2 : 0);
                Key after = keys.get(i + 1 < keys.size() ? i + 1 : loop ? 1 : i);
                return new Vector3f(
                        Mth.catmullrom(fraction, before.value.x, left.value.x, right.value.x, after.value.x),
                        Mth.catmullrom(fraction, before.value.y, left.value.y, right.value.y, after.value.y),
                        Mth.catmullrom(fraction, before.value.z, left.value.z, right.value.z, after.value.z));
            }
            return new Vector3f(keys.get(keys.size() - 1).value);
        }
    }

    record Pose(Vector3f position, Vector3f rotation, Vector3f scale) {
        Pose blend(Pose next, float weight) {
            return new Pose(new Vector3f(position).lerp(next.position, weight),
                    new Vector3f(rotation).lerp(next.rotation, weight), new Vector3f(scale).lerp(next.scale, weight));
        }
    }

    record Bone(Track position, Track rotation, Track scale) {
        Pose sample(float time) {
            return new Pose(position.sample(time), rotation.sample(time), scale.sample(time));
        }
    }

    record Clip(float duration, Bone horn, Bone arm) {}

    record Sequence(Clip idle, Clip raise, Clip charge, Clip release, Clip draw) {}

    static Sequence load(ResourceManager resources, String view) throws IOException {
        try (var reader = resources.openAsReader(SoundHorn.id("animations/horn_" + view + ".animation.json"))) {
            JsonObject animations = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("animations");
            String prefix = "animation.soundhorn." + view + ".";
            return new Sequence(parse(animations, prefix + "idle"), parse(animations, prefix + "raise"),
                    parse(animations, prefix + "charge"), parse(animations, prefix + "release"),
                    animations.has(prefix + "draw") ? parse(animations, prefix + "draw") : null);
        }
    }

    private static Clip parse(JsonObject animations, String name) {
        JsonObject clip = animations.getAsJsonObject(name);
        float duration = clip.get("animation_length").getAsFloat();
        JsonObject bones = clip.getAsJsonObject("bones");
        boolean loop = name.endsWith(".charge");
        return new Clip(duration, bone(bones.getAsJsonObject("horn"), loop),
                bone(bones.getAsJsonObject("right_arm"), loop));
    }

    private static Bone bone(JsonObject data, boolean loop) {
        return new Bone(track(data, "position", 0, loop), track(data, "rotation", 0, loop),
                track(data, "scale", 1, loop));
    }

    private static Track track(JsonObject bone, String channel, float fallback, boolean loop) {
        JsonObject frames = bone == null ? null : bone.getAsJsonObject(channel);
        List<Key> keys = frames == null ? List.of() : frames.entrySet().stream().map(entry -> {
            var frame = entry.getValue();
            var values = frame.isJsonObject() ? frame.getAsJsonObject().getAsJsonArray("post") : frame.getAsJsonArray();
            return new Key(Float.parseFloat(entry.getKey()),
                    new Vector3f(values.get(0).getAsFloat(), values.get(1).getAsFloat(), values.get(2).getAsFloat()),
                    frame.isJsonObject());
        }).sorted(Comparator.comparingDouble(Key::time)).toList();
        return new Track(keys, new Vector3f(fallback), loop);
    }
}
