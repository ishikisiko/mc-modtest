package com.example.yuanxian.client.alchemy.array;

import com.example.yuanxian.alchemy.array.AlchemyArrayBlock;
import com.example.yuanxian.alchemy.array.AlchemyArrayBlockEntity;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Tier;
import com.example.yuanxian.client.arrayterminal.ArrayTerminalProjection;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** The formed rendering and the terminal preview share the same castings and world anchor. */
public final class AlchemyArrayRenderer implements BlockEntityRenderer<AlchemyArrayBlockEntity> {
    private static final int FIRE_MATERIAL = 7;
    static final int WHITE_TILE = 63;
    private static final float[][] UV = new float[64][4];

    static {
        for (int i = 0; i < UV.length; i++) {
            float x = i % 8 * 16, y = i / 8 * 16;
            UV[i] = new float[]{(x + .5f) / 128, (y + .5f) / 128, (x + 15.5f) / 128, (y + 15.5f) / 128};
        }
    }

    private static final class Assembly {
        Tier tier;
        long started;
    }

    private final Map<AlchemyArrayBlockEntity, Assembly> assemblies = new WeakHashMap<>();

    public AlchemyArrayRenderer(BlockEntityRendererProvider.Context context) { }

    @Override
    public void render(AlchemyArrayBlockEntity block, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light, int overlay) {
        var level = block.getLevel();
        if (level == null || ArrayTerminalProjection.showingOtherForm(block.getBlockPos())) return;
        Tier tier = block.tier();
        long now = level.getGameTime();
        int assemblyTicks = AlchemyArrayRules.get().assemblyTicks();
        var assembly = assemblies.computeIfAbsent(block, ignored -> new Assembly());
        if (tier != assembly.tier) {
            assembly.started = assembly.tier == Tier.NONE ? now : now - assemblyTicks;
            assembly.tier = tier;
        }
        var mesh = AlchemyArrayMesh.INSTANCE.geometry(tier);
        if (mesh == null) return;

        Direction facing = block.getBlockState().getValue(AlchemyArrayBlock.FACING);
        int radius = AlchemyArrayRules.get().radius(tier);
        var above = block.getBlockPos().relative(facing.getOpposite(), radius).above(Mth.ceil(mesh.height()) + 1);
        light = LevelRenderer.getLightColor(level, above);
        boolean running = block.running();
        float t = Mth.clamp((now - assembly.started + partialTick) / assemblyTicks, 0f, 1f);
        float scale = Mth.lerp(t * t * (3f - 2f * t), .90f, 1f);
        double seconds = (now + (double) partialTick) / 20;

        pose.pushPose();
        moveToCasting(pose, facing, tier);
        pose.scale(scale, 1, scale);
        var solid = buffers.getBuffer(RenderType.entityCutoutNoCull(mesh.texture()));
        drawCasting(pose.last(), solid, mesh, block.fittedBays(), light, overlay, 255, running);
        if (running) {
            pose.pushPose();
            pose.translate(0, mesh.fireFloor(), 0);
            pose.scale(1 + .046f * (float) Math.sin(seconds * 9 + .5), fireScale(seconds), 1);
            pose.translate(0, -mesh.fireFloor(), 0);
            for (var face : mesh.fire()) drawFace(pose.last(), solid, face, -1, LightTexture.FULL_BRIGHT, overlay);
            pose.popPose();

            var flight = AlchemyArrayMesh.INSTANCE.flight();
            if (flight != null && !mesh.orbits().isEmpty()) {
                var glow = buffers.getBuffer(RenderType.entityTranslucent(mesh.texture()));
                for (var orbit : mesh.orbits()) AlchemyArrayFlight.draw(pose, glow, orbit, flight, seconds, overlay);
            }
        }
        pose.popPose();
    }

    private static float fireScale(double seconds) {
        return (float) (.91 + .10 * Math.sin(seconds * 11) + .042 * Math.sin(seconds * 21 + .4));
    }

    /** Draw the requested blueprint with its recommended bay fittings. */
    public static void renderTerminalPreview(PoseStack pose, MultiBufferSource.BufferSource buffers,
                                             Direction facing, Tier tier) {
        var mesh = AlchemyArrayMesh.INSTANCE.geometry(tier);
        if (mesh == null) return;
        var type = RenderType.entityTranslucent(mesh.texture());
        pose.pushPose();
        moveToCasting(pose, facing, tier);
        drawCasting(pose.last(), buffers.getBuffer(type), mesh, -1, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 174, false);
        pose.popPose();
        buffers.endBatch(type);
    }

    private static void moveToCasting(PoseStack pose, Direction facing, Tier tier) {
        var back = facing.getOpposite();
        int radius = AlchemyArrayRules.get().radius(tier);
        pose.translate(.5 + radius * back.getStepX(), 0, .5 + radius * back.getStepZ());
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
    }

    private static void drawCasting(PoseStack.Pose pose, VertexConsumer out, AlchemyArrayMesh.Geometry mesh,
                                    int fittedBays, int light, int overlay, int alpha, boolean running) {
        drawMetal(pose, out, mesh.body(), light, overlay, alpha, running);
        for (int i = 0; i < mesh.bays().size(); i++) {
            var bay = mesh.bays().get(i);
            drawMetal(pose, out, (fittedBays & 1 << i) != 0 ? bay.fitted() : bay.cover(), light, overlay, alpha, false);
        }
    }

    private static void drawMetal(PoseStack.Pose pose, VertexConsumer out, List<AlchemyArrayMesh.Face> faces,
                                  int light, int overlay, int alpha, boolean running) {
        for (var face : faces) {
            boolean hot = face.material() == FIRE_MATERIAL;
            float shade = hot ? (running ? 1f : .36f)
                    : Math.max(.54f, .82f + .16f * face.ny() + .07f * face.nz() + .08f * Math.abs(face.nx()));
            int value = (int) (255 * shade);
            int color = alpha << 24 | value << 16 | value << 8 | value;
            drawFace(pose, out, face, color, hot && running ? LightTexture.FULL_BRIGHT : light, overlay);
        }
    }

    private static void drawFace(PoseStack.Pose pose, VertexConsumer out, AlchemyArrayMesh.Face face,
                                 int color, int light, int overlay) {
        drawFace(pose, out, face, face.material(), color, light, overlay);
    }

    static void drawFace(PoseStack.Pose pose, VertexConsumer out, AlchemyArrayMesh.Face face,
                         int material, int color, int light, int overlay) {
        var xyz = face.xyz();
        for (int i = 0; i < 4; i++) {
            int n = i * 3;
            vertex(pose, out, xyz[n], xyz[n + 1], xyz[n + 2], face.nx(), face.ny(), face.nz(),
                    i, material, color, light, overlay);
        }
    }

    static void vertex(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z,
                       float nx, float ny, float nz, int corner, int material, int color, int light, int overlay) {
        float[] uv = UV[material];
        out.addVertex(pose, x, y, z).setColor(color)
                .setUv(corner == 1 || corner == 2 ? uv[2] : uv[0], corner >= 2 ? uv[3] : uv[1])
                .setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }

    @Override
    public AABB getRenderBoundingBox(AlchemyArrayBlockEntity block) {
        var origin = block.getBlockPos();
        Tier tier = block.tier();
        if (tier == Tier.NONE) return new AABB(origin);
        Direction back = block.getBlockState().getValue(AlchemyArrayBlock.FACING).getOpposite();
        int radius = AlchemyArrayRules.get().radius(tier);
        var center = origin.relative(back, radius);
        double span = radius + 1.5;
        return new AABB(center.getX() + .5 - span, center.getY() - 1, center.getZ() + .5 - span,
                center.getX() + .5 + span, center.getY() + AlchemyArrayRules.get().height(tier) + 1.5,
                center.getZ() + .5 + span);
    }

    @Override public int getViewDistance() { return 96; }
}
