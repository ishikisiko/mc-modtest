package com.example.yuanxian.client.immortal;

import static com.example.yuanxian.equipment.immortal.ImmortalMeshData.STRIDE;

import com.example.yuanxian.client.cultivation.motion.MeditationSurface;
import com.example.yuanxian.client.cultivation.motion.MeditationWarp;
import com.example.yuanxian.client.immortal.ImmortalMeshResources.Layers;
import com.example.yuanxian.client.immortal.ImmortalMeshResources.Loaded;
import com.example.yuanxian.client.immortal.ImmortalMeshResources.Mesh;
import com.example.yuanxian.equipment.immortal.ImmortalMeshData.Material;
import com.example.yuanxian.equipment.immortal.ImmortalMeshData.Move;
import com.example.yuanxian.equipment.immortal.ImmortalMeshData.MoveKind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Vector3f;

/** 护甲穿戴外观的绘制。所有动效只取决于时间和当前姿势，不保存实体历史。 */
final class ImmortalMeshRenderer {
    /** 骨骼姿势的来源：人形模型、修士骨架或第一人称袖臂。 */
    interface Rig {
        boolean includes(String bone);
        void bind(PoseStack poses, String bone);
        @Nullable default MeditationWarp warp(String bone) { return null; }
    }
    record Wearing(Loaded mesh, boolean slim, String slot, boolean foil) {
        Layers layers() { return mesh.layers(slot, slim); }
    }
    /** {@code swing}、{@code amount} 是步态；{@code sprites} 是本次最多画的飘散物数量。 */
    record Motion(double seconds, boolean effects, int sprites, float swing, float amount) {
        static final Motion STILL = new Motion(0, false, 0, 0, 0);
    }

    /** 发光面统一使用的法线：人物站立时的正上方，趴下或游泳时退回世界上方，避免随朝向变暗。 */
    static Vector3f up(PoseStack poses) {
        Vector3f up = poses.last().transformNormal(0, -1, 0, new Vector3f());
        return Math.abs(up.y) < .5f ? new Vector3f(0, 1, 0) : up;
    }

    static void draw(List<Wearing> pieces, Rig rig, PoseStack poses, MultiBufferSource buffers, int light, Vector3f up, Motion motion) {
        if (pieces.isEmpty()) return;
        var pass = new Pass(rig, poses, buffers, light, up, motion);
        for (var w : pieces) pass.draw(w.layers().opaque(), w.mesh().cutout(), false);
        if (motion.effects()) for (var w : pieces) pass.draw(w.layers().lights(), w.mesh().light(), false);
        for (var w : pieces) pass.draw(w.layers().glass(), w.mesh().glass(), false);
        if (motion.effects()) for (var w : pieces) pass.draw(w.layers().glassLights(), w.mesh().light(), false);
        for (var w : pieces) if (w.foil()) pass.draw(w.layers().opaque(), ImmortalRenderTypes.GLINT, true);
        if (motion.effects() && motion.sprites() > 0) ImmortalModelEffects.draw(pieces, rig, poses, buffers, up, motion);
    }

    private static final class Pass {
        private final Rig rig;
        @Nullable private final ImmortalArmDraw arms;
        private final PoseStack poses;
        private final MultiBufferSource buffers;
        private final Function<VertexConsumer, VertexConsumer> space;
        private final int light;
        private final Vector3f up;
        private final Motion motion;

        Pass(Rig rig, PoseStack poses, MultiBufferSource buffers, int light, Vector3f up, Motion motion) {
            this.rig = rig; this.buffers = buffers; this.light = light; this.up = up; this.motion = motion;
            // 弯折袖臂先在骨骼局部坐标里摆动，写入顶点时才变形到画面位置。
            this.arms = rig instanceof ImmortalArmDraw draw ? draw : null;
            this.poses = arms == null ? poses : new PoseStack();
            var outer = poses.last();
            this.space = arms == null ? Function.identity() : out -> ImmortalFirstPersonArm.consumer(out, arms, outer);
        }

        void draw(List<Mesh> meshes, RenderType type, boolean glint) {
            VertexConsumer shaded = null, even = null;
            for (var mesh : meshes) {
                var surface = mesh.surface();
                if (!rig.includes(surface.bone())) continue;
                float strength = surface.light() == null ? 1 : surface.light().at(motion.seconds());
                if (strength < .01f) continue;
                if (shaded == null) {
                    var target = buffers.getBuffer(type);
                    shaded = space.apply(target);
                    even = space.apply(even(target, up));
                }
                boolean bright = surface.light() != null || surface.material() == Material.GLOW;
                var out = bright ? even : shaded;
                int glow = bright ? LightTexture.FULL_BRIGHT : light, color = Math.round(strength * 255) << 24 | 0xffffff;
                poses.pushPose();
                rig.bind(poses, surface.bone());
                if (motion.effects()) for (var move : surface.moves()) move(poses, move, motion);
                var warp = arms == null ? rig.warp(surface.bone()) : null;
                if (warp != null) {
                    MeditationSurface.draw(mesh.meditation(), poses.last(), out, warp, glow, OverlayTexture.NO_OVERLAY, color, glint);
                } else {
                    quads(poses.last(), out, arms == null ? mesh.quads() : mesh.arm(), glow, color, glint);
                }
                poses.popPose();
            }
        }
    }

    private static void move(PoseStack poses, Move move, Motion motion) {
        double turn = motion.seconds() / move.period();
        float wave = (float) Math.sin(2 * Math.PI * (turn + move.offset()));
        var pivot = move.pivot();
        var lift = move.lift();
        poses.translate((pivot.x() + lift.x() * wave) / 16, (pivot.y() + lift.y() * wave) / 16, (pivot.z() + lift.z() * wave) / 16);
        if (move.kind() == MoveKind.GROW) {
            float scale = 1 + move.angle() * (.5f + .5f * wave);
            poses.scale(scale, scale, 1);
        } else {
            double angle = move.kind() == MoveKind.SPIN ? Math.signum(move.angle()) * 2 * Math.PI * (turn % 1)
                    : Math.toRadians(move.angle() * wave
                            + move.walk() * motion.amount() * Math.sin(motion.swing() * .6662 + move.offset() * 4 * Math.PI));
            poses.mulPose((move.axis() == 'x' ? Axis.XP : move.axis() == 'y' ? Axis.YP : Axis.ZP).rotation((float) angle));
        }
        poses.translate(-pivot.x() / 16, -pivot.y() / 16, -pivot.z() / 16);
    }

    static void quads(PoseStack.Pose pose, VertexConsumer out, float[] quads, int light, int color, boolean glint) {
        Vector3f point = new Vector3f(), normal = new Vector3f();
        for (int at = 0; at < quads.length; at += STRIDE) {
            pose.transformNormal(quads[at], quads[at + 1], quads[at + 2], normal);
            for (int k = at + 3; k < at + STRIDE; k += 5) {
                pose.pose().transformPosition(quads[k] / 16, quads[k + 1] / 16, quads[k + 2] / 16, point);
                if (glint) out.addVertex(point.x, point.y, point.z).setUv(quads[k + 3], quads[k + 4]);
                else out.addVertex(point.x, point.y, point.z, color, quads[k + 3], quads[k + 4],
                        OverlayTexture.NO_OVERLAY, light, normal.x, normal.y, normal.z);
            }
        }
    }

    /** 把法线换成固定方向，其余原样写入。 */
    private static VertexConsumer even(VertexConsumer target, Vector3f up) {
        return new VertexConsumer() {
            @Override public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                    float nx, float ny, float nz) { target.addVertex(x, y, z, color, u, v, overlay, light, up.x, up.y, up.z); }
            @Override public VertexConsumer addVertex(float x, float y, float z) { target.addVertex(x, y, z); return this; }
            @Override public VertexConsumer setColor(int r, int g, int b, int a) { target.setColor(r, g, b, a); return this; }
            @Override public VertexConsumer setUv(float u, float v) { target.setUv(u, v); return this; }
            @Override public VertexConsumer setUv1(int u, int v) { target.setUv1(u, v); return this; }
            @Override public VertexConsumer setUv2(int u, int v) { target.setUv2(u, v); return this; }
            @Override public VertexConsumer setNormal(float x, float y, float z) { target.setNormal(up.x, up.y, up.z); return this; }
        };
    }
    private ImmortalMeshRenderer() { }
}
