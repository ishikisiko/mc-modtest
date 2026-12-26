package com.example.yuanxian.client.entity.beast;

import com.example.yuanxian.entity.beast.DragonSpine;
import com.example.yuanxian.entity.beast.FinalBossEntity;
import com.example.yuanxian.entity.beast.SkyBattleRules;
import com.example.yuanxian.entity.beast.YanDengzhenEntity;
import com.example.yuanxian.entity.beast.ZhuJiuyinEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 躯干使用通用骨骼渲染器。离身的石阶和游动的脊线在世界坐标下实例化原模型的构件。 */
public final class FinalBossRenderer<T extends FinalBossEntity> extends BeastRenderer<T> {
    private static final String[] SEGMENTS = {"seg_0", "seg_1", "seg_2", "seg_3", "seg_0", "seg_3", "seg_2", "seg_1"};
    private static final int[] TILT = {3, -2, 4, -3, 0, 2, -4, 3, -2};
    private static final RenderType ART = RenderType.entityTranslucentEmissive(
            ResourceLocation.parse("yuanxian:textures/entity/human_bosses/art.png"), false);
    private final Map<List<BeastSurfaceMesh.Part>, Map<String, BeastSurfaceMesh.Part>> groups = new IdentityHashMap<>();
    private final RenderType glow;

    private FinalBossRenderer(EntityRendererProvider.Context context, ResourceLocation id) {
        super(context, id);
        glow = RenderType.eyes(eyesTexture(id));
    }

    public static <T extends FinalBossEntity> void registerBoss(EntityRenderersEvent.RegisterRenderers event,
                                                                DeferredHolder<EntityType<?>, EntityType<T>> type) {
        event.registerEntityRenderer(type.get(), context -> new FinalBossRenderer<>(context, type.getId()));
    }

    static void pose(FinalBossEntity boss, Map<String, ModelPart> bones, float partial, float pitch) {
        if (boss instanceof YanDengzhenEntity yan) {
            if (boss.resident()) {
                bones.get("root").y += 26;
                bones.get("leg_left").xRot -= 1.38F;
                bones.get("leg_right").xRot -= 1.38F;
                bones.get("leg_left").yRot -= .7F;
                bones.get("leg_right").yRot += .7F;
                bones.get("head").xRot += .25F;
                bones.get("coat_front").xRot -= 1.15F;
            }
            bones.get("crown").visible = !yan.secondPhase();
            bones.get("loose").visible = yan.secondPhase();
            var shard = bones.get("shard");
            shard.yRot += yan.clipTime(partial) * .035F;
            var move = yan.shownMove().orElse(null);
            float tick = yan.shownMoveTime(partial);
            for (int i = 0; i < 9; i++) {
                bones.get("step_" + i).visible = yan.present(i) && (move == null || yan.stone(move, i, tick) == null);
            }
        } else {
            for (int i = 0; i < 4; i++) bones.get("seg_" + i).visible = false;
            bones.get("bell").visible = false;
            bones.get("flame").visible = false;
            bones.get("whisker").visible = false;
            if (boss.resident()) {
                bones.get("lid_left").yRot = 0;
                bones.get("lid_right").yRot = 0;
                bones.get("jaw").xRot = 0;
            }
            bones.get("head").xRot += pitch * Mth.DEG_TO_RAD;
        }
    }

    @Override protected float getFlipDegrees(T boss) { return 0; }

    @Override public void render(T boss, float yaw, float partial, PoseStack poses, MultiBufferSource buffers, int light) {
        super.render(boss, yaw, partial, poses, buffers, light);
        if (boss.isInvisible()) return;
        Vec3 feet = boss.getPosition(partial);
        var detail = model.detail();
        if (boss instanceof ZhuJiuyinEntity zhu && !zhu.ready()) return;
        int overlay = LivingEntityRenderer.getOverlayCoords(boss, 0);
        renderParts(boss, partial, feet, poses, buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(boss))),
                parts(detail.parts()), light, overlay, false);
        renderParts(boss, partial, feet, poses, buffers.getBuffer(glow),
                parts(detail.glow()), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, true);
        if (boss.isAlive()) {
            var voxels = new ArtVoxels(poses.last(), buffers.getBuffer(ART), feet);
            FinalBossEffects.draw(boss, partial, voxels);
        }
    }

    private Map<String, BeastSurfaceMesh.Part> parts(List<BeastSurfaceMesh.Part> source) {
        return groups.computeIfAbsent(source, list -> {
            var map = new HashMap<String, BeastSurfaceMesh.Part>();
            for (var p : list) map.put(p.bone(), p);
            return map;
        });
    }

    private Vec3 socket(FinalBossEntity boss, float partial, String name) {
        var p = model.socket(name);
        float body = Mth.rotLerp(partial, boss.yBodyRotO, boss.yBodyRot);
        return boss.getPosition(partial).add(new Vec3(-p.x, 1.501 - p.y, p.z)
                .scale(modelScale).yRot((180 - body) * Mth.DEG_TO_RAD));
    }

    private void renderParts(T boss, float partial, Vec3 feet, PoseStack poses, VertexConsumer buffer,
                             Map<String, BeastSurfaceMesh.Part> parts, int light, int overlay, boolean emissive) {
        float tick = boss.shownMoveTime(partial);
        if (boss instanceof YanDengzhenEntity yan) {
            var move = yan.shownMove().orElse(null);
            if (move == null) return;
            for (int i = 0; i < 9; i++) {
                var stone = yan.stone(move, i, tick);
                if (stone == null) continue;
                String name = "step_" + i;
                var piece = parts.get(name);
                if (piece == null) continue;
                double k = stone.blend();
                var center = socket(yan, partial, name).lerp(stone.center(), k).add(0, 6 * k * (1 - k), 0);
                double roll = (stone.upright() ? 90 : 0) - (116 - i * 29 + TILT[i] * .5);
                float size = (float) (modelScale * Mth.lerp(k, 1, stone.scale()));
                poses.pushPose();
                poses.translate(center.x - feet.x, center.y - feet.y, center.z - feet.z);
                poses.mulPose(Axis.YP.rotation((float) stone.yaw()));
                poses.mulPose(Axis.ZP.rotationDegrees((float) (roll * k)));
                poses.scale(size, -size, -size);
                piece.render(poses, buffer, light, overlay, -1);
                poses.popPose();
            }
            return;
        }
        var zhu = (ZhuJiuyinEntity) boss;
        double grip = zhu.grip(tick);
        Vec3 previous = zhu.head(partial);
        Vec3 at = zhu.section(0, partial, grip);
        Vec3 bell = zhu.bell(partial, grip);
        for (int i = 0; i < DragonSpine.COUNT; i++) {
            var next = i + 1 == DragonSpine.COUNT ? bell : zhu.section(i + 1, partial, grip);
            String name = SEGMENTS[i % SEGMENTS.length];
            var segment = parts.getOrDefault(name, parts.get("seg_0"));
            if (segment != null) {
                var direction = previous.subtract(next);
                float size = (float) (DragonSpine.scale(i) * .5);
                place(segment, poses, buffer, at.subtract(feet), direction, size, light, overlay, -1);
            }
            previous = at;
            at = next;
        }
        place(parts.get("bell"), poses, buffer, bell.subtract(feet), previous.subtract(bell),
                modelScale * (float) (.92 + .43 * grip), light, overlay, -1);

        boolean night = zhu.secondPhase() || zhu.shownMove().filter(m -> m.animation().equals("shut")
                && tick < m.activeTicks().last()).isPresent();
        int tint = night ? 0xff65c5ff : 0xffffb84a;
        var flame = parts.get("flame");
        if (flame != null) {
            for (int i = 0; i < SkyBattleRules.get().lamps().size(); i++) {
                if (!zhu.intact(i)) continue;
                float size = modelScale * (float) (1 + .08 * Math.sin(zhu.clipTime(partial) * .52 + i));
                place(flame, poses, buffer, zhu.lamp(i, partial).subtract(feet), ArtVoxels.Z, size,
                        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, tint);
            }
            var candle = socket(zhu, partial, "candle").add(0, .53, 0);
            place(flame, poses, buffer, candle.subtract(feet), ArtVoxels.Z, modelScale * 1.22F,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, tint);
        }
        if (emissive || !parts.containsKey("whisker")) return;
        for (int side = -1; side <= 1; side += 2) {
            var base = zhu.head(partial).add(zhu.oriented(new Vec3(side * .73, .15, 4.73), partial));
            for (int i = 0; i < 14; i++) {
                double k = i / 14.0;
                Vec3 direction = zhu.oriented(new Vec3(side * (1.05 - .5 * k),
                        -.25 + k * .55 + .16 * Math.sin(zhu.clipTime(partial) * .085 - i * .5), .5 - k * 1.9), partial);
                float size = (float) (1 - .5 * k);
                Vec3 next = base.add(direction.scale(.66 * size));
                place(parts.get("whisker"), poses, buffer, base.lerp(next, .5).subtract(feet), direction,
                        size * modelScale, light, overlay, -1);
                base = next;
            }
        }
    }

    private static void place(BeastSurfaceMesh.Part part, PoseStack poses, VertexConsumer out, Vec3 relative,
                              Vec3 direction, float size, int light, int overlay, int color) {
        if (part == null || size <= 0) return;
        poses.pushPose();
        poses.translate(relative.x, relative.y, relative.z);
        poses.mulPose(Axis.YP.rotation((float) Math.atan2(direction.x, direction.z)));
        poses.mulPose(Axis.XP.rotation((float) -Math.atan2(direction.y, direction.horizontalDistance())));
        poses.scale(size, -size, -size);
        part.render(poses, out, light, overlay, color);
        poses.popPose();
    }
}
