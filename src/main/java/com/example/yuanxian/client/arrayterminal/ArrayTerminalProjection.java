package com.example.yuanxian.client.arrayterminal;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules;
import com.example.yuanxian.arrayterminal.ArrayBlueprint.Mark;
import com.example.yuanxian.arrayterminal.ArrayTerminalMenu;
import com.example.yuanxian.client.alchemy.array.AlchemyArrayRenderer;
import com.example.yuanxian.client.forging.array.ForgingArrayRenderer;
import com.example.yuanxian.forging.array.ForgingArrayRules;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class ArrayTerminalProjection {
    private static final RenderType LINES = ProjectionState.lines();

    private static final class ProjectionState extends RenderStateShard {
        private ProjectionState() {
            super("yuanxian_array_terminal_lines", () -> { }, () -> { });
        }

        static RenderType lines() {
            return RenderType.create("yuanxian_array_terminal_lines",
                    DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 4096, false, false,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_LINES_SHADER)
                            .setLineState(new LineStateShard(OptionalDouble.empty()))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setDepthTestState(NO_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false));
        }
    }

    private record Hit(Item item, double x, double y, float distance) { }

    private static ArrayTerminalScreen hitOwner;
    private static List<Hit> hits = List.of();

    private ArrayTerminalProjection() { }

    public static boolean showingOtherForm(BlockPos root) {
        return Minecraft.getInstance().screen instanceof ArrayTerminalScreen screen
                && screen.getMenu().site().root().equals(root) && screen.showAppearance();
    }

    static void pick(ArrayTerminalScreen screen, double x, double y) {
        if (screen != hitOwner || screen.showAppearance()) return;
        Hit chosen = null;
        double closest = 12 * 12;
        for (var hit : hits) {
            double d = (hit.x() - x) * (hit.x() - x) + (hit.y() - y) * (hit.y() - y);
            if (d < closest || (d == closest && chosen != null && hit.distance() < chosen.distance())) {
                closest = d;
                chosen = hit;
            }
        }
        if (chosen != null) screen.chooseProjectedPart(chosen.item());
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc = Minecraft.getInstance();
        if (mc.screen == null && mc.player != null && mc.level != null
                && mc.player.getMainHandItem().getItem() instanceof com.example.yuanxian.industry.WorkshopBlueprint) {
            renderWorkshop(event, mc);
            return;
        }
        if (mc.screen instanceof QiankunTerminalScreen qiankun) {
            hitOwner = null;
            hits = List.of();
            renderQiankun(event, qiankun);
            return;
        }
        if (!(mc.screen instanceof ArrayTerminalScreen screen) || screen.getMenu().status() == ArrayTerminalMenu.Status.LOADING) {
            hitOwner = null;
            hits = List.of();
            return;
        }

        var menu = screen.getMenu();
        var site = menu.site();
        var pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        Vec3 camera = event.getCamera().getPosition();

        pose.pushPose();
        try {
            pose.translate(-camera.x, -camera.y, -camera.z);
            if (screen.showAppearance()) {
                var root = site.root();
                pose.translate(root.getX(), root.getY(), root.getZ());
                switch (site.family()) {
                    case TALISMAN -> com.example.yuanxian.client.talisman.array.TalismanArrayRenderer
                            .renderTerminalPreview(pose, buffers, site.front(), menu.selected());
                    case ALCHEMY -> AlchemyArrayRenderer.renderTerminalPreview(pose, buffers, site.front(),
                            AlchemyArrayRules.Tier.values()[menu.selected()]);
                    case FORGING -> ForgingArrayRenderer.renderTerminalPreview(pose, buffers, site.front(),
                            ForgingArrayRules.Tier.byIndex(menu.selected()));
                }
                hitOwner = null;
                hits = List.of();
                return;
            }

            var out = buffers.getBuffer(LINES);
            Item selected = screen.chosenPart();
            boolean shortage = selected != null && screen.shortStock(selected);
            var center = site.center(menu.selected());
            footprint(pose, out, center, site.front(), site.radius(menu.selected()), site.depth(menu.selected()));
            var projection = new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
            int guiWidth = mc.getWindow().getGuiScaledWidth(), guiHeight = mc.getWindow().getGuiScaledHeight();
            var points = new ArrayList<Hit>();
            var cells = menu.cells();
            for (int i = 0; i < cells.size(); i++) {
                var cell = cells.get(i);
                var mark = menu.mark(i);
                boolean blocked = mark == Mark.BLOCKED || mark == Mark.UNAVAILABLE;
                boolean focused = !cell.air() && cell.item() == selected && (screen.showInstalled() || mark != Mark.INSTALLED);
                if (blocked) box(pose, out, cell.pos(), 1f, .34f, .22f, focused ? .96f : .55f);
                else if (focused) box(pose, out, cell.pos(), shortage ? 1f : .58f, shortage ? .66f : 1f,
                        shortage ? .31f : .78f, .92f);
                else if (mark == Mark.OPEN && !cell.air())
                    corner(pose, out, cell.pos(), .60f, .88f, .78f);
                if (!cell.air() && (focused || mark != Mark.INSTALLED)) {
                    Hit hit = project(projection, cell.pos(), camera, cell.item(), guiWidth, guiHeight);
                    if (hit != null) points.add(hit);
                }
            }
            buffers.endBatch(LINES);
            hitOwner = screen;
            hits = List.copyOf(points);
        } finally {
            pose.popPose();
        }
    }

    private static void renderWorkshop(RenderLevelStageEvent event, Minecraft mc) {
        var cells = com.example.yuanxian.industry.WorkshopBlueprint.preview(mc.player.getMainHandItem(), mc.level);
        if (cells.isEmpty()) return;
        var pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        var camera = event.getCamera().getPosition();
        pose.pushPose();
        try {
            pose.translate(-camera.x, -camera.y, -camera.z);
            var out = buffers.getBuffer(LINES);
            for (var cell : cells) {
                if (!mc.level.hasChunkAt(cell.pos()) || cell.pos().distSqr(mc.player.blockPosition()) > 96*96) continue;
                var actual = mc.level.getBlockState(cell.pos());
                if (cell.matches(actual)) continue;
                if (!actual.isAir()) box(pose, out, cell.pos(), 1f, .29f, .18f, .82f);
                else if (!cell.air()) corner(pose, out, cell.pos(), .48f, .95f, .75f);
            }
            buffers.endBatch(LINES);
        } finally {
            pose.popPose();
        }
    }

    private static void renderQiankun(RenderLevelStageEvent event, QiankunTerminalScreen screen) {
        var menu = screen.getMenu();
        if (menu.status() == ArrayTerminalMenu.Status.LOADING) return;
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var pose = event.getPoseStack();
        var camera = event.getCamera().getPosition();
        var cells = menu.cells();
        Item focus = screen.focusedMaterial();
        pose.pushPose();
        try {
            pose.translate(-camera.x, -camera.y, -camera.z);
            var out = buffers.getBuffer(LINES);
            for (int i = 0; i < cells.size(); i++) {
                var cell = cells.get(i);
                var mark = menu.mark(i);
                if (mark == Mark.INSTALLED) continue;
                if (mark == Mark.BLOCKED || mark == Mark.UNAVAILABLE)
                    box(pose, out, cell.pos(), 1f, .34f, .22f, .66f);
                else if (focus == cell.item())
                    box(pose, out, cell.pos(), .58f, 1f, .78f, .92f);
                else
                    corner(pose, out, cell.pos(), .60f, .88f, .78f);
            }
            buffers.endBatch(LINES);
        } finally {
            pose.popPose();
        }
    }

    private static Hit project(Matrix4f projection, BlockPos pos, Vec3 camera, Item item, int width, int height) {
        var projected = new Vector4f((float) (pos.getX() + .5 - camera.x), (float) (pos.getY() + .5 - camera.y),
                (float) (pos.getZ() + .5 - camera.z), 1).mul(projection);
        float w = projected.w;
        if (w <= .01f || Math.abs(projected.x) > w || Math.abs(projected.y) > w) return null;
        return new Hit(item, (projected.x / w + 1) * width / 2.0, (1 - projected.y / w) * height / 2.0, w);
    }

    private static void box(PoseStack pose, VertexConsumer out, BlockPos pos, float r, float g, float b, float a) {
        double d = .065;
        LevelRenderer.renderLineBox(pose, out, pos.getX() + d, pos.getY() + d, pos.getZ() + d,
                pos.getX() + 1 - d, pos.getY() + 1 - d, pos.getZ() + 1 - d, r, g, b, a);
    }

    private static void corner(PoseStack pose, VertexConsumer out, BlockPos pos, float r, float g, float b) {
        double x = pos.getX() + .09, y = pos.getY() + .07, z = pos.getZ() + .09;
        line(pose, out, x, y, z, x + .23, z, r, g, b, .37f);
        line(pose, out, x, y, z, x, z + .23, r, g, b, .37f);
    }

    private static void footprint(PoseStack pose, VertexConsumer out, BlockPos center, Direction front, int radius, int depth) {
        double width = radius + .54;
        double length = depth * .5 + .04;
        boolean northSouth = front.getAxis() == Direction.Axis.Z;
        double extentX = northSouth ? width : length;
        double extentZ = northSouth ? length : width;
        for (int dx : new int[]{-1, 1}) for (int dz : new int[]{-1, 1}) {
            double x = center.getX() + .5 + dx * extentX;
            double y = center.getY() + .035;
            double z = center.getZ() + .5 + dz * extentZ;
            line(pose, out, x, y, z, x - dx * .7, z, .53f, .92f, .77f, .8f);
            line(pose, out, x, y, z, x, z - dz * .7, .53f, .92f, .77f, .8f);
        }
    }

    private static void line(PoseStack pose, VertexConsumer out, double x, double y, double z, double toX, double toZ,
                             float r, float g, float b, float a) {
        float nx = (float) Math.signum(toX - x), nz = (float) Math.signum(toZ - z);
        out.addVertex(pose.last(), (float) x, (float) y, (float) z).setColor(r, g, b, a).setNormal(pose.last(), nx, 0, nz);
        out.addVertex(pose.last(), (float) toX, (float) y, (float) toZ).setColor(r, g, b, a).setNormal(pose.last(), nx, 0, nz);
    }
}
