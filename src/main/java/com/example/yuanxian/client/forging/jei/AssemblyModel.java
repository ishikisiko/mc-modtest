package com.example.yuanxian.client.forging.jei;

import com.example.yuanxian.arrayterminal.ArrayBlueprint.Cell;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Vector3f;

/** Bake loose component geometry once per visible recipe, not once per block per frame.
 * Empty model data intentionally omits the in-world masks of formed machines. */
final class AssemblyModel {
    private final BoundingBox bounds;
    private final List<Cell> cells;
    private final HashMap<BlockState, List<BakedQuad>> meshes = new HashMap<>();
    private final int total;

    AssemblyModel(AssemblyJeiRecipe recipe) {
        cells = recipe.cells();
        bounds = BoundingBox.encapsulatingPositions(cells.stream().map(Cell::pos).toList()).orElseThrow();
        total = recipe.materials().stream().filter(m -> !m.optional()).mapToInt(AssemblyJeiRecipe.Material::count).sum();
    }

    int total() { return total; }
    int height() { return bounds.getYSpan(); }
    String dimensions() { return bounds.getXSpan() + "×" + bounds.getZSpan() + "×" + height(); }

    private static List<BakedQuad> mesh(BlockState state) {
        var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        var random = RandomSource.create(42);
        var faces = new ArrayList<>(model.getQuads(state, null, random, ModelData.EMPTY, null));
        for (var side : Direction.values()) {
            random.setSeed(42);
            faces.addAll(model.getQuads(state, side, random, ModelData.EMPTY, null));
        }
        return faces;
    }

    void draw(GuiGraphics g, int x, int y, int width, int height, float yaw, float pitch, int layer, Item focus) {
        double a = Math.toRadians(yaw), b = Math.toRadians(pitch);
        int w = bounds.getXSpan(), d = bounds.getZSpan(), h = layer == 0 ? height() : 1;
        double spanX = w * Math.abs(Math.cos(a)) + d * Math.abs(Math.sin(a));
        double spanZ = d * Math.abs(Math.cos(a)) + w * Math.abs(Math.sin(a));
        double spanY = h * Math.abs(Math.cos(b)) + spanZ * Math.abs(Math.sin(b));
        float scale = (float) Math.min((width - 6) / spanX, (height - 6) / spanY);
        g.fill(x, y, x + width, y + height, 0xff344340);
        g.flush();
        var pose = g.pose();
        // JEI 用姿态矩阵定位配方卡片，1.21.1 的裁剪框直接读取屏幕 GUI 坐标。
        var widgetToScreen = pose.last().pose();
        var topLeft = widgetToScreen.transformPosition(new Vector3f(x, y, 0));
        var bottomRight = widgetToScreen.transformPosition(new Vector3f(x + width, y + height, 0));
        g.enableScissor(Mth.floor(topLeft.x), Mth.floor(topLeft.y), Mth.ceil(bottomRight.x), Mth.ceil(bottomRight.y));
        pose.pushPose();
        try {
            pose.translate(x + width / 2f, y + height / 2f, 92);
            pose.scale(scale, -scale, scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.translate(-bounds.minX() - w / 2f, -bounds.minY() - (layer == 0 ? h / 2f : layer - .5f),
                    -bounds.minZ() - d / 2f);
            var sheet = Sheets.cutoutBlockSheet();
            var out = g.bufferSource().getBuffer(sheet);
            for (var cell : cells) {
                var pos = cell.pos();
                if (layer != 0 && pos.getY() - bounds.minY() + 1 != layer) continue;
                if (focus != null && !AssemblyJeiRecipe.highlight(cell, focus)) continue;
                var quads = meshes.computeIfAbsent(cell.state(), AssemblyModel::mesh);
                pose.pushPose();
                pose.translate(pos.getX(), pos.getY(), pos.getZ());
                for (var quad : quads) {
                    float light = switch (quad.getDirection()) {
                        case UP -> 1f;
                        case DOWN -> .56f;
                        case NORTH, SOUTH -> .86f;
                        case WEST, EAST -> .72f;
                    };
                    out.putBulkData(pose.last(), quad, light, light, light, 1f, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                }
                pose.popPose();
            }
            g.bufferSource().endBatch(sheet);
        } finally {
            pose.popPose();
            g.disableScissor();
        }
    }
}
