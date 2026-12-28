package com.example.yuanxian.client.combat;

import com.example.yuanxian.resources.AppearanceResources;
import com.example.yuanxian.combat.art.RealmArtTimeline;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** Render-side samples from the PAL authoring poses, used by the viewmodel and NPC bones. */
public final class RealmArtPoses {
    private RealmArtPoses() {}

    public record Pose(float right, float left, float rightRoll, float leftRoll, float lean, float crouch,
                       float rightLeg, float leftLeg, float twist) {}

    private static volatile Map<String, float[][]> curves;
    private static volatile Map<String, float[][]> basicCurves;

    static void reload() {
        curves = load("/assets/yuanxian/realm_art_poses.json");
        basicCurves = load("/assets/yuanxian/basic_combat_poses.json");
    }

    public static Pose at(String id, float tick) {
        if (curves == null) reload();
        return at(curves, id, tick);
    }

    static Pose basicPose(String id, float tick) {
        if (basicCurves == null) reload();
        return at(basicCurves, id, tick);
    }

    static FirstPersonSwing.Pose basicGrip(String id, float tick, boolean spear, FirstPersonSwing.Pose neutral) {
        var pose = basicPose(id, tick);
        return pose == null ? neutral : grip(pose, spear, neutral);
    }

    private static Pose at(Map<String, float[][]> source, String id, float tick) {
        var curve = source.get(id);
        if (curve == null) return null;
        float time = Math.clamp(tick, 0, curve.length - 1);
        int index = (int) time;
        var a = curve[index];
        var b = curve[Math.min(curve.length - 1, index + 1)];
        float f = time - index;
        return new Pose(Mth.lerp(f,a[0],b[0]), Mth.lerp(f,a[1],b[1]), Mth.lerp(f,a[2],b[2]), Mth.lerp(f,a[3],b[3]),
                Mth.lerp(f,a[4],b[4]), Mth.lerp(f,a[5],b[5]), Mth.lerp(f,a[6],b[6]), Mth.lerp(f,a[7],b[7]),
                Mth.lerp(f,a[11],b[11]));
    }

    static FirstPersonSwing.Pose grip(RealmArtTimeline art, float tick, FirstPersonSwing.Pose neutral) {
        return grip(Objects.requireNonNull(at(art.id().getPath(), tick)), art.route().equals("spear"), neutral);
    }

    private static FirstPersonSwing.Pose grip(Pose p, boolean spear, FirstPersonSwing.Pose neutral) {
        float arm = -(p.right() + 11);
        float off = -(p.left() + 7);
        float ready = Math.clamp(arm / 117, -.25F, 1.4F);
        float spread = (p.rightRoll() - 6) * .73F;
        float turning = (float) Math.sin(Math.toRadians(p.twist()));
        var pose = new FirstPersonSwing.Pose(
                neutral.plane() - spread * .92F,
                neutral.sweep() + spread * .69F + turning * 30 + arm * .28F,
                Math.clamp(neutral.reach() + ready * .16F, .17F, .68F),
                neutral.lead() - spread * .55F + turning * 25,
                Math.clamp(neutral.lift() + arm * .73F - p.lean() * .32F, -65F, 135F),
                neutral.twist() + spread * .88F,
                neutral.x() + p.crouch() * .0012F,
                neutral.y() + ready * .128F - p.crouch() * .0033F,
                neutral.z() - ready * .135F,
                neutral.gripRoll() - spread * .5F,
                neutral.elbow() + spread * .35F - p.lean() * .32F,
                neutral.offHandSlide(), neutral.offHandRoll() + p.leftRoll() * .32F,
                neutral.offHandElbow() + p.leftRoll() * .3F,
                spear ? 1.0F : neutral.offHandHold());
        return pose.withOffHandRest(new Vector3f(.08F + p.leftRoll() * .008F, -.4F + off * .0095F, -1),
                Math.clamp(.6F + off * .0023F, .48F, .92F));
    }

    private static Map<String, float[][]> load(String path) {
        try (var in = AppearanceResources.open(path);
             var reader = new InputStreamReader(Objects.requireNonNull(in, path), StandardCharsets.UTF_8)) {
            var data = JsonParser.parseReader(reader).getAsJsonObject();
            var result = new HashMap<String, float[][]>();
            for (var entry : data.entrySet()) {
                var samples = entry.getValue().getAsJsonArray();
                var curve = new float[samples.size()][12];
                for (int i = 0; i < samples.size(); i++) {
                    var sample = samples.get(i).getAsJsonArray();
                    if (sample.size() != 12) throw new IllegalArgumentException("Invalid pose " + entry.getKey());
                    for (int k = 0; k < 12; k++) curve[i][k] = sample.get(k).getAsFloat();
                }
                result.put(entry.getKey(), curve);
            }
            return Map.copyOf(result);
        } catch (Exception e) {
            throw new IllegalStateException("无法载入绝技姿态", e);
        }
    }
}
