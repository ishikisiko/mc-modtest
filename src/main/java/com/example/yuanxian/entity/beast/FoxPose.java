package com.example.yuanxian.entity.beast;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 同一姿态提供命中挂点和逐顶点蒙皮。原稿沿 -X 前进，+Y 向上，+Z 为近侧；
 * 整个演员到世界空间仅在这里旋转一次。矩阵平移相对脚底，远离世界原点也保留眼睑精度。
 */
public final class FoxPose {
    private static final FoxRig RIG = FoxRig.INSTANCE;
    private static final FoxRules RULES = FoxRules.get();
    private static final Vec3 SIZE = new Vec3(RULES.scale(), RULES.scale(), RULES.scale());
    private static final Vec3 GIANT = SkyBattleRules.vector(RULES.avatar().scale());
    private final String clip;
    private final double time;
    private final Vec3 feet;
    private final float yaw;
    private final float pitch;
    private final double alpha;
    private final Vec3 pull;
    private final Vec3 forward;
    private final Vec3 side;
    private final Vec3 x;
    private final Vec3 y;
    private final Vec3 z;
    private float[] bones;

    FoxPose(String clip, double time, Vec3 feet, float yaw, float pitch, double alpha, Vec3 pull) {
        this.clip = clip;
        this.time = time;
        this.feet = feet;
        this.yaw = yaw;
        this.pitch = pitch;
        this.alpha = alpha;
        this.pull = pull;
        forward = BeastGeometry.forward(yaw);
        side = new Vec3(forward.z, 0, -forward.x);
        Vec3 scale = switch (clip) {
            case "descent", "palm", "skyTails", "ray" -> GIANT;
            default -> SIZE;
        };
        double sine = Math.sin(Math.toRadians(pitch)), cos = Math.cos(Math.toRadians(pitch));
        x = forward.scale(-cos * scale.x).add(0, -sine * scale.x, 0);
        y = forward.scale(-sine * scale.y).add(0, cos * scale.y, 0);
        z = side.scale(scale.z);
    }

    public static FoxPose body(String clip, double time, Vec3 feet, float yaw) {
        return new FoxPose(clip, time, feet, yaw, 0, 1, Vec3.ZERO);
    }

    public String clip() { return clip; }
    public double time() { return time; }
    public Vec3 feet() { return feet; }
    public float yaw() { return yaw; }
    public float pitch() { return pitch; }
    public double alpha() { return alpha; }
    Vec3 pull() { return pull; }
    public Vec3 forward() { return forward; }
    public Vec3 side() { return side; }
    public static double duration(String clip) { return RIG.track(clip).duration(); }
    public static int joints() { return RIG.joints; }

    public Vec3 point(double a, double b, double c) {
        return feet.add(x.scale(a)).add(y.scale(b)).add(z.scale(c));
    }

    public FoxPose between(FoxPose next, double fraction) {
        if (next == null) return this;
        if (!clip.equals(next.clip) || time > next.time || feet.distanceToSqr(next.feet) > 400) return next;
        return new FoxPose(clip, Mth.lerp(fraction, time, next.time), feet.lerp(next.feet, fraction),
                Mth.rotLerp((float) fraction, yaw, next.yaw), Mth.lerp((float) fraction, pitch, next.pitch),
                Mth.lerp(fraction, alpha, next.alpha), pull.lerp(next.pull, fraction));
    }

    /** 只写入调用者持有的渲染缓存，不把动态姿势保存在共享模型内。 */
    public void writeTransforms(float[] target) {
        System.arraycopy(transforms(), 0, target, 0, RIG.joints * 12);
    }

    private float[] transforms() {
        if (bones != null) return bones;
        float[] frame = new float[12 * RIG.joints];
        RIG.track(clip).sample(time, frame);
        for (int bone = 0; bone < frame.length; bone += 12) {
            for (int i = bone; i < bone + 4; i++) {
                float a = frame[i], b = frame[i + 4], c = frame[i + 8];
                frame[i] = (float) (a * x.x + b * y.x + c * z.x);
                frame[i + 4] = (float) (a * x.y + b * y.y + c * z.y);
                frame[i + 8] = (float) (a * x.z + b * y.z + c * z.z);
            }
        }
        if (pull.lengthSqr() > 1.e-9) {
            // 尾根不动；尾干沿三次曲线分配位移，末端缠绕的整圈保持原有截面。
            for (int j = 1; j < FoxRig.NODES; j++) {
                var node = RIG.tails[5][j];
                int i = node.bone() * 12 + 3;
                double f = Math.min(1, j / 9.0);
                double weight = f * f * (3 - 2 * f);
                frame[i] += (float) (pull.x * weight);
                frame[i + 4] += (float) (pull.y * weight);
                frame[i + 8] += (float) (pull.z * weight);
            }
        }
        bones = frame;
        return frame;
    }

    private Vec3 socket(FoxRig.Socket socket) {
        var r = socket.rest();
        var m = transforms();
        int i = socket.bone() * 12;
        return feet.add(
                m[i] * r.x + m[i + 1] * r.y + m[i + 2] * r.z + m[i + 3],
                m[i + 4] * r.x + m[i + 5] * r.y + m[i + 6] * r.z + m[i + 7],
                m[i + 8] * r.x + m[i + 9] * r.y + m[i + 10] * r.z + m[i + 11]);
    }

    public Vec3 chest() { return socket(RIG.socket("chest")); }
    public Vec3 hip() { return socket(RIG.socket("hip")); }
    public Vec3 near() { return socket(RIG.socket("near")); }
    public Vec3 far() { return socket(RIG.socket("far")); }
    public Vec3 mouth() { return socket(RIG.socket("mouth")); }
    public Vec3 brow() { return socket(RIG.socket("brow")); }
    public Vec3 eye(int index) { return socket(RIG.socket(index == 0 ? "eye0" : "eye1")); }
    public Vec3 tip(int index) { return socket(RIG.tails[index][FoxRig.NODES - 1]); }

    public Vec3 headAxis() {
        int i = RIG.socket("mouth").bone() * 12;
        var m = transforms();
        return new Vec3(m[i + 2], m[i + 6], m[i + 10]).normalize();
    }

    public Vec3 tail(int index, double u) {
        double node = Mth.clamp(u, 0, 1) * (FoxRig.NODES - 1);
        int left = Math.min(FoxRig.NODES - 2, (int) node);
        var tail = RIG.tails[index];
        return socket(tail[left]).lerp(socket(tail[left + 1]), node - left);
    }
}
