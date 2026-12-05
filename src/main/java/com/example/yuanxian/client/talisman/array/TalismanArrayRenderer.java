package com.example.yuanxian.client.talisman.array;

import com.example.yuanxian.client.arrayterminal.ArrayTerminalProjection;
import com.example.yuanxian.talisman.array.TalismanArrayEntity;
import com.example.yuanxian.talisman.array.TalismanArrayLayout;
import com.example.yuanxian.talisman.array.TalismanArrayPattern;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

public final class TalismanArrayRenderer implements BlockEntityRenderer<TalismanArrayEntity> {
    private static final ResourceLocation ATLAS = ResourceLocation.parse("yuanxian:textures/block/talisman_array.png");
    private static final RenderType OPAQUE = RenderType.entityCutoutNoCull(ATLAS);
    private static final RenderType PREVIEW = RenderType.entityTranslucent(ATLAS);
    private static final int SIZE = 1024;
    private static final int NO_SOCKET = 127;

    private record Vertex(float x, float y, float z, float u, float v) {}
    private record Face(Vertex[] vertices, Vector3f normal, BlockPos socket, int material) {}
    private static volatile List<List<Face>> forms = List.of();

    static final SimplePreparableReloadListener<List<List<Face>>> RELOAD = new SimplePreparableReloadListener<>() {
        @Override protected List<List<Face>> prepare(ResourceManager resources, ProfilerFiller profiler) {
            var result = new ArrayList<List<Face>>();
            for (int tier = 1; tier <= TalismanArrayLayout.TIERS; tier++) {
                var location = ResourceLocation.parse("yuanxian:talisman_array/form_" + tier + ".bin");
                try (var in = new DataInputStream(resources.open(location))) {
                    if (in.readInt() != 0x59585441) throw new IOException("Invalid talisman array format");
                    int count = in.readInt();
                    if (count < 1 || count > 100_000) throw new IOException("Invalid talisman array face count");
                    var faces = new ArrayList<Face>(count);
                    for (int i = 0; i < count; i++) faces.add(readFace(in));
                    if (in.read() != -1) throw new IOException("Extra data in talisman array model");
                    result.add(List.copyOf(faces));
                } catch (IOException error) {
                    throw new IllegalStateException("Cannot load " + location, error);
                }
            }
            return List.copyOf(result);
        }

        @Override protected void apply(List<List<Face>> loaded, ResourceManager resources, ProfilerFiller profiler) { forms = loaded; }
    };

    public TalismanArrayRenderer(BlockEntityRendererProvider.Context context) {}

    private static Face readFace(DataInputStream in) throws IOException {
        int material = in.readUnsignedByte();
        if (material >= 16) throw new IOException("Invalid talisman array material");
        int x = in.readByte(), z = in.readByte();
        var socket = x == NO_SOCKET ? null : new BlockPos(x, 1, z);
        float[][] points = new float[3][3];
        for (float[] point : points) for (int axis = 0; axis < 3; axis++) point[axis] = in.readShort() / (float) SIZE;
        var vertices = new Vertex[3];
        for (int i = 0; i < vertices.length; i++) {
            float u = (material % 4 + in.readUnsignedByte() / 255f) / 4f;
            float v = (material / 4 + in.readUnsignedByte() / 255f) / 4f;
            vertices[i] = new Vertex(points[i][0], points[i][1], points[i][2], u, v);
        }
        var one = new Vector3f(points[1]).sub(points[0][0], points[0][1], points[0][2]);
        var two = new Vector3f(points[2]).sub(points[0][0], points[0][1], points[0][2]);
        var normal = one.cross(two);
        if (normal.lengthSquared() < 1e-9f) normal.set(0, 1, 0);
        else normal.normalize();
        return new Face(vertices, normal, socket, material);
    }

    @Override public void render(TalismanArrayEntity core, float delta, PoseStack pose, MultiBufferSource buffers,
                                 int light, int overlay) {
        int tier = core.tier();
        var level = core.getLevel();
        if (tier == 0 || level == null || ArrayTerminalProjection.showingOtherForm(core.getBlockPos())) return;
        var ports = new HashSet<BlockPos>();
        var fitted = new HashSet<BlockPos>();
        for (var cell : TalismanArrayLayout.form(tier).sockets()) {
            var at = TalismanArrayLayout.world(core.getBlockPos(), core.front(), cell.local());
            var state = level.getBlockState(at);
            if (!TalismanArrayPattern.matchesPort(state, cell.outward(core.front()))) continue;
            if (state.getBlock() instanceof com.example.yuanxian.machine.ChamberBlock) fitted.add(cell.local());
            else ports.add(cell.local());
        }
        draw(pose, buffers.getBuffer(OPAQUE), core.front(), tier, ports, fitted, light, overlay, 255);
    }

    public static void renderTerminalPreview(PoseStack pose, MultiBufferSource.BufferSource buffers, Direction front, int tier) {
        draw(pose, buffers.getBuffer(PREVIEW), front, tier, Set.of(), Set.of(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 174);
        buffers.endBatch(PREVIEW);
    }

    private static void draw(PoseStack pose, VertexConsumer out, Direction front, int tier, Set<BlockPos> ports, Set<BlockPos> fitted,
                             int light, int overlay, int alpha) {
        var meshes = forms;
        if (tier < 1 || tier > meshes.size()) return;
        var right = front.getCounterClockWise();
        int rx = right.getStepX(), rz = right.getStepZ(), fx = front.getStepX(), fz = front.getStepZ();
        for (var face : meshes.get(tier - 1)) {
            if (face.socket() != null && (ports.contains(face.socket()) || fitted.contains(face.socket())
                    && face.material() != 1 && face.material() != 2 && face.material() != 6)) continue;
            var n = face.normal();
            int shade = (int) (255 * Math.clamp(.83f + .14f * n.y() - .06f * n.z(), .62f, 1f));
            int packedLight = face.material() >= 8 && face.material() <= 10 ? Math.max(light, 0xB000B0) : light;
            for (int i = 0; i < 4; i++) {
                var v = face.vertices()[Math.min(i, 2)];
                float z = v.z() - TalismanArrayLayout.CORE_Z;
                out.addVertex(pose.last(), .5f + v.x() * rx + z * fx, v.y() - TalismanArrayLayout.CORE_Y,
                                .5f + v.x() * rz + z * fz)
                        .setColor(shade, shade, shade, alpha).setUv(v.u(), v.v())
                        .setOverlay(overlay).setLight(packedLight)
                        .setNormal(pose.last(), n.x() * rx + n.z() * fx, n.y(), n.x() * rz + n.z() * fz);
            }
        }
    }

    @Override public AABB getRenderBoundingBox(TalismanArrayEntity core) {
        return new AABB(core.getBlockPos()).inflate(13, 6, 13);
    }
    @Override public int getViewDistance() { return 96; }
}
