package com.example.yuanxian.client.immortal;

import com.example.yuanxian.client.immortal.ImmortalMeshRenderer.Motion;
import com.example.yuanxian.client.immortal.ImmortalMeshRenderer.Rig;
import com.example.yuanxian.client.immortal.ImmortalMeshRenderer.Wearing;
import com.example.yuanxian.equipment.immortal.ImmortalMeshData.Emit;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/** 飘离衣甲的像素碎片。位置由时间和编号直接算出，不生成世界粒子，也不留历史。 */
final class ImmortalModelEffects {
    /** 尺寸 1 对应的边长（模型像素），图样为 8×8。 */
    private static final float UNIT = 4;
    /** 走动时才出现的碎片留在身后的速度（模型像素每秒）。 */
    private static final float TRAIL = 14;

    static void draw(List<Wearing> pieces, Rig rig, PoseStack poses, MultiBufferSource buffers, Vector3f up, Motion motion) {
        // 世界里姿势栈是世界朝向，界面里是屏幕朝向且上下颠倒；两处都让图样正对画面、上端朝上。
        var view = new Matrix3f(RenderSystem.getModelViewMatrix()).invert();
        Vector3f right = view.transform(new Vector3f(1, 0, 0)).normalize(), top = view.transform(new Vector3f(0, 1, 0)).normalize();
        if (top.dot(up) < 0) top.negate();
        int left = motion.sprites();
        VertexConsumer out = null;
        for (var w : pieces) {
            var emits = w.mesh().data().emits();
            for (int index = 0; index < emits.size(); index++) {
                var emit = emits.get(index);
                float strength = emit.opacity() * (emit.walk() ? Math.min(1, motion.amount() * 1.2f) : 1);
                if (!emit.slot().equals(w.slot()) || !rig.includes(emit.bone()) || strength < .01f) continue;
                if (out == null) out = buffers.getBuffer(ImmortalRenderTypes.SPRITES);
                poses.pushPose();
                rig.bind(poses, emit.bone());
                var pose = poses.last().pose();
                float size = emit.size() * UNIT / 32 * pose.getScale(new Vector3f()).x;
                var warp = rig.warp(emit.bone());
                for (int i = 0; i < emit.count() && left > 0; i++) {
                    double cycle = motion.seconds() / emit.every() + (double) i / emit.count() + index * .37;
                    double turn = Math.floor(cycle), part = (cycle - turn) * emit.every() / emit.life();
                    if (part >= 1) continue;
                    left--;
                    float age = (float) part * emit.life(), fade = (float) Math.min(1, Math.min(part, 1 - part) / emit.fade());
                    Vector3f point = position(emit, i, turn % 997, index, age);
                    if (warp != null) point = warp.position(point.x, point.y, point.z);
                    pose.transformPosition(point.div(16));
                    double angle = Math.toRadians(emit.spin()) * (age + random(i, turn % 997, index, 5) * 3)
                            * (random(i, turn % 997, index, 6) > .5f ? 1 : -1);
                    sprite(out, point, right, top, size, (float) angle, emit.sprite(), w.mesh().data().sprites(),
                            Math.round(strength * fade * 255) << 24 | 0xffffff, up);
                }
                poses.popPose();
            }
        }
    }

    static Vector3f position(Emit e, int i, double turn, int index, float age) {
        float wobble = (float) (e.wobble() * Math.sin(2 * Math.PI * (e.wobbleRate() * age + random(i, turn, index, 4))));
        return new Vector3f(
                mix(e.from().x(), e.to().x(), random(i, turn, index, 1)) + e.velocity().x() * age + wobble,
                mix(e.from().y(), e.to().y(), random(i, turn, index, 2)) + e.velocity().y() * age,
                mix(e.from().z(), e.to().z(), random(i, turn, index, 3)) + e.velocity().z() * age + wobble / 2 + (e.walk() ? TRAIL * age : 0));
    }

    private static void sprite(VertexConsumer out, Vector3f at, Vector3f right, Vector3f top, float size, float angle,
            int sprite, int sprites, int color, Vector3f up) {
        float cos = (float) Math.cos(angle) * size, sin = (float) Math.sin(angle) * size;
        for (int[] corner : CORNERS) {
            float x = corner[0] * cos - corner[1] * sin, y = corner[0] * sin + corner[1] * cos;
            // 向内收 1/50 个图样，免得取到相邻图样。
            float u = (sprite + .5f + corner[0] * .49f) / sprites, v = .5f - corner[1] * .49f;
            out.addVertex(at.x + right.x * x + top.x * y, at.y + right.y * x + top.y * y, at.z + right.z * x + top.z * y,
                    color, u, v, OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, up.x, up.y, up.z);
        }
    }
    private static final int[][] CORNERS = {{-1, 1}, {-1, -1}, {1, -1}, {1, 1}};

    /** 与作者预览相同的散列，同一编号、同一轮总得到同样的位置。 */
    private static float random(int i, double turn, int index, int channel) {
        double value = Math.sin((i + 1) * 127.1 + turn * 311.7 + (index + 1) * 74.7 + channel * 19.19) * 43758.5453;
        return (float) (value - Math.floor(value));
    }
    private static float mix(float a, float b, float t) { return a + (b - a) * t; }
    private ImmortalModelEffects() { }
}
