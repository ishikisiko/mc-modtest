package com.example.yuanxian.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

/** 枪幡跟随每一把枪的数据化刃根，兽纹跟随双臂骨骼。两者都不占装备栏。 */
final class MartialAdornment {
    private static final RenderType BANNER = RenderType.entityCutoutNoCull(ResourceLocation.parse("yuanxian:textures/combat/muster_banner.png"));
    private static final RenderType MARK = RenderType.entityCutoutNoCull(ResourceLocation.parse("yuanxian:textures/combat/beast_mark.png"));

    private MartialAdornment() {}

    static void banner(ItemStack stack, LivingEntity actor, boolean firstPerson, PoseStack poses, MultiBufferSource buffers) {
        if (!(actor instanceof AbstractClientPlayer player) || player.isInvisible()) return;
        var state = ClientMartialFates.of(player);
        if (state == null || !state.banner()) return;
        var rig = FirstPersonSwingResources.forStack(stack).orElse(null);
        if (rig == null || rig.weapon().family().filter("spear"::equals).isEmpty()) return;
        var base = rig.swing().weapon().headBase();
        var mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.getMainCamera();
        double time = ClientCombatClock.now(mc.getTimer().getGameTimeDeltaPartialTick(false));
        // 只让系带跟着枪杆旋转，幡面始终下垂，避免长枪前刺时布料侧面对着镜头。
        var knot = poses.last().pose().transformPosition(new Vector3f(base.x, base.y - .5f, base.z).div(16));
        var cloth = new PoseStack();
        cloth.translate(knot.x, knot.y, knot.z);
        // 手持渲染的顶点在两个视角下都已转到相机相对的世界坐标。
        cloth.mulPose(camera.rotation());
        float direction = player.getMainArm() == HumanoidArm.RIGHT ? -1 : 1;
        if (firstPerson) {
            float size = Math.min(.85f, knot.length() * .34f);
            cloth.scale(size, size, size);
        } else {
            if (Math.cos(Math.toRadians(player.getYRot() - camera.getYRot())) > 0) direction = -direction;
            cloth.scale(.76f, .76f, .76f);
        }
        VertexConsumer out = buffers.getBuffer(BANNER);
        var pose = cloth.last();
        for (int i = 0; i < 8; i++) {
            float u = i / 8f, v = (i + 1) / 8f;
            cloth(out, pose, direction, u, 0, time);
            cloth(out, pose, direction, u, 1, time);
            cloth(out, pose, direction, v, 1, time);
            cloth(out, pose, direction, v, 0, time);
        }
    }

    private static void cloth(VertexConsumer out, PoseStack.Pose pose, float direction, float u, float v, double time) {
        float flutter = (float) Math.sin(time * .37 - u * 6) * u;
        vertex(out, pose, direction * u, -.5f * v - .16f * u + .07f * flutter, .08f * flutter, u, v);
    }

    /** 输入坐标已对齐肩部枢轴，纹样放在外袖表面。 */
    static void mark(AbstractClientPlayer player, HumanoidArm side, PoseStack poses, MultiBufferSource buffers) {
        var state = ClientMartialFates.of(player);
        if (state == null || state.forms() == 0 || player.isInvisible()) return;
        float sign = side == HumanoidArm.RIGHT ? -1 : 1;
        boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
        var out = buffers.getBuffer(MARK);
        poses.pushPose();
        poses.translate(sign * (slim ? .5f : 1) / 16, 0, -2.28f / 16);
        stamp(out, poses.last(), slim ? .083f : .106f);
        poses.popPose();
        poses.pushPose();
        poses.translate(sign * ((slim ? 2 : 3) + .28f) / 16, 0, 0);
        poses.mulPose(Axis.YP.rotationDegrees(sign * 90));
        stamp(out, poses.last(), .114f);
        poses.popPose();
    }

    private static void stamp(VertexConsumer out, PoseStack.Pose pose, float half) {
        float top = -.10f, bottom = top + 4 * half;
        vertex(out, pose, -half, top, 0, 0, 0);
        vertex(out, pose, -half, bottom, 0, 0, 1);
        vertex(out, pose, half, bottom, 0, 1, 1);
        vertex(out, pose, half, top, 0, 1, 0);
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z, float u, float v) {
        out.addVertex(pose.pose(), x, y, z).setColor(255, 255, 255, 255).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 0, 1);
    }
}
