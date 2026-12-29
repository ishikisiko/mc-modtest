package com.example.yuanxian.client.immortal;

import com.example.yuanxian.client.cultivation.motion.MeditationPart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 四块裙片的挂点和角度。裙片挂在腰线上，前片跟最靠前的大腿，后片跟最靠后的大腿，
 * 不继承上身的前倾；下蹲时腿向后移，前后片随之让开。静止时与作者模型的摆放完全一致。
 */
record ImmortalSkirt(Vector3f waist, float yaw, float roll, float legY, float legZ, float right, float left, float width, float height) {
    /** 腰线在躯干上的高度，以及它到大腿根的距离（作者模型像素）。 */
    static final float WAIST = 10.6f;
    static final float HIP = 1.4f;
    private static final float DEPTH = 2.55f;
    private static final float LIMIT = (float) Math.toRadians(95);

    /** {@code waistY} 是腰线在躯干部件里的高度；{@code width}、{@code height} 把作者像素换算成该骨架的长度。 */
    static ImmortalSkirt of(ModelPart body, float waistY, ModelPart rightLeg, ModelPart leftLeg, float width, float height) {
        Vector3f waist = turn(body).transform(new Vector3f(0, waistY, 0)).add(body.x, body.y, body.z);
        Vector3f legs = new Vector3f(rightLeg.x + leftLeg.x, rightLeg.y + leftLeg.y, rightLeg.z + leftLeg.z).mul(.5f);
        var facing = Axis.YP.rotation(-body.yRot);
        float legZ = facing.transform(new Vector3f(legs).sub(waist)).z;
        return new ImmortalSkirt(waist, body.yRot, body.zRot, legs.y, legZ, pitch(rightLeg, facing), pitch(leftLeg, facing), width, height);
    }

    void apply(PoseStack poses, String bone) {
        float angle = Math.clamp(angle(bone), -LIMIT, LIMIT);
        float depth = DEPTH * width, y = Math.min(waist.y, legY - HIP * height) - 1.1f * height * Math.abs((float) Math.sin(angle));
        poses.translate(waist.x / 16, y / 16, waist.z / 16);
        poses.mulPose(new Quaternionf().rotationZYX(roll, yaw, 0));
        poses.translate(0, 0, (bone.equals("skirt_back") ? Math.max(depth, legZ + depth) : Math.min(-depth, legZ - depth)) / 16);
        poses.mulPose(Axis.XP.rotation(angle));
        poses.scale(width, height, width);
    }

    private float angle(String bone) {
        return switch (bone) {
            case "skirt_front" -> Math.min(0, Math.min(right, left));
            case "skirt_front_r" -> Math.min(0, right);
            case "skirt_front_l" -> Math.min(0, left);
            case "skirt_back" -> {
                // 盘坐或骑乘时两腿都向前抬起，后片向后铺开，不往地面或坐骑里扎。
                float raised = -Math.max(right, left), open = Math.clamp((raised - .6f) / .5f, 0, 1);
                yield Math.max(Math.max(0, raised * open * .9f), Math.max(right, left));
            }
            default -> throw new IllegalArgumentException("未知裙片 " + bone);
        };
    }

    /** 大腿相对竖直方向的前后角，向前为负。 */
    private static float pitch(ModelPart leg, Quaternionf facing) {
        var warp = ((Object) leg) instanceof MeditationPart posed ? posed.yuanxian$meditationWarp() : null;
        Vector3f thigh = warp == null ? new Vector3f(0, 1, 0) : warp.position(0, 5, 0).sub(warp.position(0, 1, 0));
        facing.transform(turn(leg).transform(thigh));
        return (float) Math.atan2(thigh.z, thigh.y);
    }
    private static Quaternionf turn(ModelPart part) { return new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot); }
}
