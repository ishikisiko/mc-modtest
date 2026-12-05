package com.example.yuanxian.client.forging.array;

import com.example.yuanxian.forging.array.ForgingArrayBlock;
import com.example.yuanxian.forging.array.ForgingArrayBlockEntity;
import com.example.yuanxian.forging.array.ForgingArrayRules;
import com.example.yuanxian.client.arrayterminal.ArrayTerminalProjection;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;

/** 只读取同步状态；鼎体、法环、炉火和实际器物均不驱动生产。 */
public final class ForgingArrayRenderer implements BlockEntityRenderer<ForgingArrayBlockEntity> {
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int COLD_RUNE_LIGHT = 0x500050;
    private final ItemRenderer itemRenderer;
    private final Map<ForgingArrayBlockEntity, Long> particleTicks = new WeakHashMap<>();

    public ForgingArrayRenderer(BlockEntityRendererProvider.Context context) {
        itemRenderer = context.getItemRenderer();
    }

    @Override public void render(ForgingArrayBlockEntity block, float partialTick, PoseStack pose,
                                  MultiBufferSource buffers, int light, int overlay) {
        var level = block.getLevel();
        var tier = block.tier();
        var appearance = ForgingArrayMesh.INSTANCE.get(tier);
        if (level == null || appearance == null || block.isRemoved()) return;
        if (ArrayTerminalProjection.showingOtherForm(block.getBlockPos())) return;
        var rules = ForgingArrayRules.get();
        Direction facing = block.getBlockState().getValue(ForgingArrayBlock.FACING);
        Direction back = facing.getOpposite();
        int offset = ForgingArrayRules.CENTER_Z;
        float cx = .5f + back.getStepX() * offset, cz = .5f + back.getStepZ() * offset;
        boolean running = block.running();
        double time = level.getGameTime() + (double) partialTick;
        float spin = running ? (float) ((time * rules.ringSpeed()) % 360) : 0f;
        // 从鼎口上方取环境光，避免控制器被鼎壁包围而使整座鼎漆黑。
        light = LevelRenderer.getLightColor(level, block.getBlockPos().relative(back, offset).above(rules.layout(tier).top() + 1));

        com.example.yuanxian.client.machine.ChamberRenderer.drawApron(block, pose, buffers, light, overlay);
        pose.pushPose();
        pose.translate(cx, -1, cz);
        // 北向为网格原朝向：局部 +x 为右，+z 为后。
        pose.mulPose(Axis.YP.rotationDegrees(180f - facing.toYRot()));
        VertexConsumer mesh = buffers.getBuffer(RenderType.entityCutoutNoCull(appearance.texture()));
        drawGroup(pose, mesh, appearance, ForgingArrayMesh.Group.BODY, running, light, overlay, time, 255);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        drawGroup(pose, mesh, appearance, ForgingArrayMesh.Group.RING, running, light, overlay, time, 255);
        pose.popPose();
        if (running) drawGroup(pose, mesh, appearance, ForgingArrayMesh.Group.FIRE, true, light, overlay, time, 255);

        // 所有网格顶点先写完。ItemRenderer 会切换 RenderType，之后不能复用 mesh。
        var display = block.displayItem();
        if (!display.isEmpty()) {
            pose.pushPose();
            double bob = running ? Math.sin(time * .06) * rules.bob() : 0;
            pose.translate(0, appearance.displayY() + bob, 0);
            float itemSpin = running ? (float) ((time * rules.ringSpeed() * .35) % 360) : 0f;
            pose.mulPose(Axis.YP.rotationDegrees(20f + itemSpin));
            pose.scale(.95f, .95f, .95f);
            // 不施加剑专用翻转；NONE 保留每件实际模型的自然方向和组件覆盖。
            itemRenderer.renderStatic(display, ItemDisplayContext.NONE, running ? FULL_BRIGHT : light,
                    overlay, pose, buffers, level, block.getBlockPos().hashCode());
            pose.popPose();
        }
        pose.popPose();
        if (running) emitParticles(block, back, appearance.displayY());
    }

    /** The target tier only changes what the viewing client draws at this location. */
    public static void renderTerminalPreview(PoseStack pose, MultiBufferSource.BufferSource buffers,
                                             Direction facing, ForgingArrayRules.Tier tier) {
        var appearance = ForgingArrayMesh.INSTANCE.get(tier);
        if (appearance == null) return;
        com.example.yuanxian.client.machine.ChamberRenderer.previewApron(facing, tier, pose, buffers, FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY);
        var back = facing.getOpposite();
        int offset = ForgingArrayRules.CENTER_Z;
        pose.pushPose();
        pose.translate(.5 + back.getStepX() * offset, -1, .5 + back.getStepZ() * offset);
        pose.mulPose(Axis.YP.rotationDegrees(180f - facing.toYRot()));
        var type = RenderType.entityTranslucent(appearance.texture());
        var out = buffers.getBuffer(type);
        drawGroup(pose, out, appearance, ForgingArrayMesh.Group.BODY, false, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0, 174);
        drawGroup(pose, out, appearance, ForgingArrayMesh.Group.RING, false, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0, 174);
        buffers.endBatch(type);
        pose.popPose();
    }

    private static void drawGroup(PoseStack pose, VertexConsumer out, ForgingArrayMesh.Appearance appearance,
                                  ForgingArrayMesh.Group group, boolean running, int light, int overlay, double time, int alpha) {
        int grid = appearance.grid();
        float step = 1f / grid;
        for (var face : appearance.faces().get(group)) {
            float[] normal = face.normal();
            float shade = Math.max(.56f, .78f + .18f * normal[1] - .10f * normal[2] + .06f * Math.abs(normal[0]));
            int faceLight = light;
            if (group == ForgingArrayMesh.Group.FIRE) {
                // 冷态仍可见深暗煤床，不能呈现常燃橙色炉火。
                shade = running ? .90f + .10f * (float) Math.sin(time * .17) : .065f;
                faceLight = running ? FULL_BRIGHT : light;
            } else if (face.glow()) {
                shade = running ? 1f : .38f;
                faceLight = running ? FULL_BRIGHT : COLD_RUNE_LIGHT;
            }
            int channel = Mth.clamp((int) (255 * shade), 0, 255);
            int color = alpha << 24 | channel << 16 | channel << 8 | channel;
            int column = face.material() % grid, row = face.material() / grid;
            float u0 = column * step + .001f, u1 = (column + 1) * step - .001f;
            float v0 = row * step + .001f, v1 = (row + 1) * step - .001f;
            for (int i = 0; i < 4; i++) {
                float[] point = face.points()[i];
                out.addVertex(pose.last(), point[0], point[1], point[2])
                        .setColor(color).setUv(i == 1 || i == 2 ? u1 : u0, i >= 2 ? v1 : v0)
                        .setOverlay(overlay).setLight(faceLight)
                        .setNormal(pose.last(), normal[0], normal[1], normal[2]);
            }
        }
    }

    private void emitParticles(ForgingArrayBlockEntity block, Direction back, double displayY) {
        var level = block.getLevel();
        if (level == null) return;
        long tick = level.getGameTime();
        if (tick % ForgingArrayRules.get().particleInterval() != 0
                || particleTicks.getOrDefault(block, Long.MIN_VALUE) == tick) return;
        particleTicks.put(block, tick);
        double cx = block.getBlockPos().getX() + .5 + back.getStepX() * ForgingArrayRules.CENTER_Z;
        double cz = block.getBlockPos().getZ() + .5 + back.getStepZ() * ForgingArrayRules.CENTER_Z;
        double bottom = block.getBlockPos().getY() - 1;
        level.addParticle(ParticleTypes.SMALL_FLAME,
                cx + (level.random.nextDouble() - .5) * 1.2, bottom + displayY - .9,
                cz + (level.random.nextDouble() - .5) * 1.2, 0, .025, 0);
        double angle = tick * .055;
        level.addParticle(ParticleTypes.ENCHANT,
                cx + Math.cos(angle) * .8, bottom + displayY, cz + Math.sin(angle) * .8,
                -Math.cos(angle) * .08, -.02, -Math.sin(angle) * .08);
    }

    /** 包围当前鼎体与炉口上方的器坯。 */
    @Override public AABB getRenderBoundingBox(ForgingArrayBlockEntity block) {
        var pos = block.getBlockPos();
        Direction back = block.getBlockState().getValue(ForgingArrayBlock.FACING).getOpposite();
        double cx = pos.getX() + .5 + back.getStepX() * ForgingArrayRules.CENTER_Z;
        double cz = pos.getZ() + .5 + back.getStepZ() * ForgingArrayRules.CENTER_Z;
        var tier = block.formed() ? block.tier() : ForgingArrayRules.Tier.BASE;
        var layout = ForgingArrayRules.get().layout(tier);
        double extent = layout.radius() + .55;
        return new AABB(cx - extent, pos.getY() - 1.05, cz - extent,
                cx + extent, pos.getY() + layout.top() + 1, cz + extent);
    }

    @Override public boolean shouldRenderOffScreen(ForgingArrayBlockEntity block) { return false; }
    @Override public int getViewDistance() { return 72; }
}
