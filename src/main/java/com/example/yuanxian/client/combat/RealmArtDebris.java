package com.example.yuanxian.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 绝技砸起的碎块和溅开的小方块。碎块直接用落点处方块的模型，落地弹一下后缩小消失。 */
final class RealmArtDebris {
    private static final int MAX_STONES = 160;
    private static final int MAX_BITS = 600;
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("yuanxian", "textures/effect/realm_art/bit.png");
    private static final ArrayDeque<Piece> STONES = new ArrayDeque<>();
    private static final ArrayDeque<Piece> BITS = new ArrayDeque<>();

    private static final class Piece {
        Vec3 at;
        Vec3 before;
        Vec3 speed;
        double size;
        double gravity;
        float turn;
        float spin;
        int age;
        int life;
        int color;
        boolean glow;
        BlockState block;
        int light;

        Vec3 at(float partial) {
            return before.lerp(at, partial);
        }
        /** 快消失时缩小，碎块不变透明。 */
        double size(float partial) {
            return size * Mth.clamp((life - age - partial) / Math.min(8, life * .4), 0, 1);
        }
    }

    private RealmArtDebris() {}

    static void clear() {
        STONES.clear();
        BITS.clear();
    }

    /** 从落点取一两格深的方块飞起来。 */
    static void stones(ClientLevel level, Vec3 point, int count, double speed, double size) {
        for (int i = 0; i < count; i++) {
            var under = BlockPos.containing(point.x, point.y - .1 - level.random.nextInt(2), point.z);
            var state = level.getBlockState(under);
            if (state.getRenderShape() != RenderShape.MODEL || state.getCollisionShape(level, under).isEmpty()) continue;
            var piece = piece(level, point.add(0, .2, 0), speed, speed * .9, size);
            piece.block = state;
            piece.gravity = .045;
            piece.life = 26 + level.random.nextInt(16);
            add(STONES, piece, MAX_STONES);
        }
    }

    static void bits(ClientLevel level, Vec3 point, RealmArtScene.Burst burst) {
        for (int i = 0; i < burst.count; i++) {
            var piece = piece(level, point, burst.speed, burst.speed * .5, burst.size);
            piece.speed = piece.speed.add(0, burst.up, 0);
            piece.gravity = burst.gravity;
            piece.life = Math.max(4, burst.life + level.random.nextInt(7) - 3);
            piece.color = 0xff000000 | Integer.parseInt(burst.colors[level.random.nextInt(burst.colors.length)].substring(1), 16);
            piece.glow = burst.glow;
            add(BITS, piece, MAX_BITS);
        }
    }

    private static void add(ArrayDeque<Piece> pieces, Piece piece, int limit) {
        if (pieces.size() >= limit) pieces.removeFirst();
        pieces.addLast(piece);
    }

    private static Piece piece(ClientLevel level, Vec3 point, double speed, double rise, double size) {
        var random = level.random;
        var piece = new Piece();
        double angle = random.nextDouble() * Math.PI * 2, out = speed * (.35 + random.nextDouble() * .65);
        piece.at = piece.before = point;
        piece.speed = new Vec3(Math.cos(angle) * out, rise * (.5 + random.nextDouble()), Math.sin(angle) * out);
        piece.size = size * (.6 + random.nextDouble() * .7);
        piece.turn = random.nextFloat() * 360;
        piece.spin = (random.nextFloat() - .5F) * 34;
        piece.light = LevelRenderer.getLightColor(level, BlockPos.containing(point.x, point.y + .3, point.z));
        return piece;
    }

    static void tick(ClientLevel level) {
        for (var pieces : List.of(STONES, BITS)) {
            for (var piece : pieces) move(level, piece);
            pieces.removeIf(piece -> piece.age >= piece.life);
        }
    }

    private static void move(ClientLevel level, Piece piece) {
        piece.age++;
        piece.before = piece.at;
        piece.speed = piece.speed.scale(piece.block == null ? .93 : .97).add(0, -piece.gravity, 0);
        Vec3 next = piece.at.add(piece.speed);
        var cell = BlockPos.containing(next);
        if (piece.speed.y < 0 && level.hasChunkAt(cell)) {
            var shape = level.getBlockState(cell).getCollisionShape(level, cell);
            double top = shape.isEmpty() ? Double.NEGATIVE_INFINITY : cell.getY() + shape.max(Direction.Axis.Y);
            if (next.y < top && piece.at.y >= top - .3) {
                next = new Vec3(next.x, top + .01, next.z);
                piece.speed = new Vec3(piece.speed.x * .55, -piece.speed.y * .28, piece.speed.z * .55);
                piece.spin *= .45F;
            }
        }
        piece.at = next;
        piece.turn += piece.spin;
        if ((piece.age & 3) == 0) piece.light = LevelRenderer.getLightColor(level, BlockPos.containing(next.x, next.y + .3, next.z));
    }

    static void render(MultiBufferSource.BufferSource buffers, Vec3 camera, Frustum frustum, float partial) {
        if (STONES.isEmpty() && BITS.isEmpty()) return;
        var poses = new PoseStack();
        var blocks = Minecraft.getInstance().getBlockRenderer();
        for (var piece : STONES) {
            if (!place(poses, piece, camera, frustum, partial)) continue;
            poses.translate(-.5, -.5, -.5);
            blocks.renderSingleBlock(piece.block, poses, buffers, piece.light, OverlayTexture.NO_OVERLAY);
            poses.popPose();
        }
        if (!STONES.isEmpty()) {
            buffers.endBatch(Sheets.cutoutBlockSheet());
            buffers.endBatch(Sheets.translucentCullBlockSheet());
        }
        if (BITS.isEmpty()) return;
        var layer = RenderType.entityCutoutNoCull(WHITE);
        var out = buffers.getBuffer(layer);
        for (var piece : BITS) {
            if (!place(poses, piece, camera, frustum, partial)) continue;
            var pose = poses.last();
            int light = piece.glow ? LightTexture.FULL_BRIGHT : piece.light;
            for (var face : Direction.values()) {
                var n = face.getNormal();
                // 两条边取另外两个轴，六个面共用一套写法
                float ax = n.getX() == 0 ? .5F : 0, ay = n.getX() == 0 ? 0 : .5F, by = n.getZ() == 0 ? 0 : .5F, bz = n.getZ() == 0 ? .5F : 0;
                for (int k = 0; k < 4; k++) {
                    float a = k == 1 || k == 2 ? 1 : -1, b = k > 1 ? 1 : -1;
                    out.addVertex(pose, n.getX() * .5F + ax * a, n.getY() * .5F + ay * a + by * b, n.getZ() * .5F + bz * b)
                            .setColor(piece.color).setUv(a * .5F + .5F, b * .5F + .5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light);
                    if (piece.glow) out.setNormal(0, 1, 0);
                    else out.setNormal(pose, n.getX(), n.getY(), n.getZ());
                }
            }
            poses.popPose();
        }
        buffers.endBatch(layer);
    }

    private static boolean place(PoseStack poses, Piece piece, Vec3 camera, Frustum frustum, float partial) {
        Vec3 at = piece.at(partial);
        float size = (float) piece.size(partial);
        if (size < .005 || !frustum.isVisible(AABB.ofSize(at, size * 2, size * 2, size * 2))) return false;
        poses.pushPose();
        poses.translate(at.x - camera.x, at.y - camera.y + size * .4, at.z - camera.z);
        float turn = piece.turn + piece.spin * partial;
        poses.mulPose(Axis.YP.rotationDegrees(turn));
        poses.mulPose(Axis.XP.rotationDegrees(turn * .7F));
        poses.scale(size, size, size);
        return true;
    }
}
