package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.NascentBossEntity;
import com.example.yuanxian.entity.beast.NascentRules;
import com.example.yuanxian.entity.beast.PeiShoudengEntity;
import com.example.yuanxian.entity.beast.ZhaopoPeacockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 飞灯和落翎直接复用角色图集与两档网格，离身后在服务器锁定的世界坐标绘制。 */
public final class NascentBossRenderer<T extends NascentBossEntity> extends BeastRenderer<T> {
    private static final NascentRules.Plume PLUME = NascentRules.get().plume();
    private static final RenderType ART = RenderType.entityTranslucentEmissive(
            ResourceLocation.parse("yuanxian:textures/entity/human_bosses/art.png"), false);
    private final RenderType glow;

    private NascentBossRenderer(EntityRendererProvider.Context context, ResourceLocation id) {
        super(context, id);
        glow = RenderType.eyes(eyesTexture(id));
    }

    public static <T extends NascentBossEntity> void registerBoss(EntityRenderersEvent.RegisterRenderers event,
                                                                 DeferredHolder<EntityType<?>, EntityType<T>> type) {
        event.registerEntityRenderer(type.get(), context -> new NascentBossRenderer<>(context, type.getId()));
    }

    static void pose(NascentBossEntity boss, Map<String, ModelPart> bones, float partial) {
        var body = bones.get("body");
        if (boss instanceof PeiShoudengEntity pei) {
            body.visible = !pei.spirit();
            bones.get("leg_l").visible = body.visible;
            bones.get("leg_r").visible = body.visible;
            bones.get("lantern").visible = false;
            bones.get("spirit").visible = pei.spirit();
            if (pei.spirit()) bones.get("spirit").y -= (float) Math.sin(pei.clipTime(partial) * .3) * 1.7F;
            if (boss.down()) {
                body.xRot += .62F;
                bones.get("head").xRot += .44F;
                bones.get("arm_r").xRot += .5F;
            }
            return;
        }
        var bird = (ZhaopoPeacockEntity) boss;
        float tick = boss.shownMoveTime(partial);
        var move = boss.shownMove().orElse(null);
        var fan = bones.get("fan");
        fan.visible = bird.displaying();
        bones.get("train").visible = !fan.visible;
        bones.get("spike").visible = false;
        if (fan.visible) {
            float open = Mth.clamp(Math.min(tick / move.turnLockTick(), (move.totalTicks() - tick) / 15), .04F, 1);
            fan.xScale *= open;
            fan.xRot -= (1 - open) * 1.65F;
        }
        for (int i = 0; i < 3; i++) {
            bones.get("spot_" + i).visible = fan.visible && i < bird.marks().size() && tick < PLUME.pullAt(i);
        }
        if (bird.resident()) {
            float flap = .46F + .46F * (float) Math.sin(bird.clipTime(partial) * .39);
            bones.get("span_l").zRot += flap;
            bones.get("span_r").zRot -= flap;
        }
        boolean spread = bird.resident() || fan.visible && tick >= PLUME.slideAt() - 4 && tick < PLUME.recallAt() + 2
                || move != null && move.animation().equals("sweep") && tick > 4 && tick < move.totalTicks() - 4;
        bones.get("span_l").visible = spread;
        bones.get("span_r").visible = spread;
        bones.get("wing_l").visible = !spread;
        bones.get("wing_r").visible = !spread;
        if (boss.down()) {
            body.y += 20;
            bones.get("leg_r").xRot += 1.2F;
            bones.get("leg_l").xRot += 1.2F;
            bones.get("neck").xRot += 1.14F;
            bones.get("head").zRot += .71F;
        }
    }

    @Override protected float getFlipDegrees(T boss) { return 0; }

    @Override public void render(T boss, float yaw, float partial, PoseStack poses, MultiBufferSource buffers, int light) {
        super.render(boss, yaw, partial, poses, buffers, light);
        if (boss.isInvisible() || !boss.isAlive()) return;
        Vec3 feet = boss.getPosition(partial);
        float tick = boss.shownMoveTime(partial);
        if (!boss.marks().isEmpty()) {
            var detail = model.detail();
            detached(boss, tick, feet, poses, buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(boss))),
                    detail.parts(), light);
            detached(boss, tick, feet, poses, buffers.getBuffer(glow), detail.glow(), LightTexture.FULL_BRIGHT);
        }
        var voxels = new ArtVoxels(poses.last(), buffers.getBuffer(ART), feet);
        if (boss instanceof PeiShoudengEntity pei) NascentEffects.summoner(pei, partial, tick, voxels);
        if (boss instanceof ZhaopoPeacockEntity bird && bird.displaying()) NascentEffects.fan(bird, tick, voxels);
    }

    private static void detached(NascentBossEntity boss, double tick, Vec3 feet, PoseStack poses,
                                 VertexConsumer out, List<BeastSurfaceMesh.Part> parts, int light) {
        if (boss instanceof PeiShoudengEntity) {
            var move = boss.shownMove().orElse(null);
            if (move == null || !move.animation().equals("lamp") || tick > move.activeTicks().first()) return;
            var point = boss.marks().getFirst().between(tick / move.turnLockTick());
            for (var part : parts) if (part.bone().equals("lantern"))
                draw(part, poses, out, point.subtract(feet), (float) tick * .1F, 1, light);
            return;
        }
        var bird = (ZhaopoPeacockEntity) boss;
        if (!bird.displaying()) return;
        for (var part : parts) {
            if (!part.bone().equals("spike")) continue;
            for (int i = 0; i < bird.marks().size(); i++) {
                var mark = bird.marks().get(i);
                if (tick < mark.tick() - PLUME.fallTicks() || tick >= PLUME.pullAt(i) + PLUME.recallTravel()) continue;
                // 落地后只留落点提示，收翎时再画飞回的羽片。
                if (tick >= mark.tick() && (tick < PLUME.pullAt(i) || !bird.unique(i))) continue;
                Vec3 point = tick < mark.tick() ? mark.at().add(0, 11, 0).lerp(mark.end(),
                        Mth.clamp(1 - (mark.tick() - tick) / 8, 0, 1)) : bird.feather(i, tick);
                // 初次落翎可以命中脚下。镜头在羽片内部时保留地面提示，不让近裁面遮满屏幕。
                var eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(point);
                if (eye.horizontalDistanceSqr() < .64 && eye.y > -.3 && eye.y < PLUME.height() + .25) continue;
                float angle = (float) Math.atan2(bird.getX() - point.x, bird.getZ() - point.z);
                draw(part, poses, out, point.subtract(feet), angle, 1, light);
            }
        }
    }

    private static void draw(BeastSurfaceMesh.Part part, PoseStack poses, VertexConsumer out,
                             Vec3 at, float yaw, float size, int light) {
        poses.pushPose();
        poses.translate(at.x, at.y, at.z);
        poses.mulPose(Axis.YP.rotation(yaw));
        poses.scale(size, -size, -size);
        part.render(poses, out, light, OverlayTexture.NO_OVERLAY, -1);
        poses.popPose();
    }
}
