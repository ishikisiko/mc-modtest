package com.example.yuanxian.client.combat;

import com.example.yuanxian.client.item.PillCooldownOverlay;
import com.example.yuanxian.combat.CombatMode;
import com.example.yuanxian.quickuse.QuickSlots;
import com.example.yuanxian.quickuse.QuickUseItems;
import com.example.yuanxian.quickuse.QuickUseSnapshot;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.joml.Matrix4f;

@EventBusSubscriber(modid = "yuanxian", value = Dist.CLIENT)
final class QuickUseHud {
    private static final int JADE = 0xFF7FD1B9, GOLD = 0xFFE2C779;
    private static final int INNER = 18, OUTER = 58;
    private static final double SECTOR = Math.TAU / QuickSlots.WHEEL_SIZE;

    private QuickUseHud() {}

    static void bar(GuiGraphics g, float partial) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.player.isAlive() || mc.player.isSpectator()
                || mc.options.hideGui || mc.getCameraEntity() != mc.player) return;
        var slots = ClientQuickUse.slots();
        for (int i = 0; i < QuickSlots.SIZE; i++) {
            if (!ClientQuickUse.quick(mc, i)) continue;
            int x = g.guiWidth() / 2 - 88 + i * 20, y = g.guiHeight() - 19;
            float progress = ClientQuickUse.progress(i, partial);
            g.fill(x - 2, y - 2, x + 3, y - 1, JADE);
            g.fill(x - 2, y - 1, x - 1, y + 3, JADE);
            g.fill(x - 1, y + 16, x + 17, y + 18, progress > 0 ? GOLD : 0xFF479988);
            if (slots.reserved(i) && mc.player.getInventory().getItem(i).isEmpty()) {
                icon(g, BuiltInRegistries.ITEM.get(slots.ghosts().get(i)), x, y, 0, partial, false);
            }
            progress(g, x, y, progress);
        }
        if (!ArtHotbarLayout.fits(g.guiWidth(), g.guiHeight())) return;
        var hotbar = ClientCombatHotbar.latest();
        boolean occupied = ClientCombatState.mode() == CombatMode.CULTIVATION && hotbar != null
                && hotbar.slots().get(6).technique().isPresent();
        var box = ArtHotbarLayout.wheel(g.guiWidth(), g.guiHeight(), occupied);
        var item = QuickUseItems.wheelItem(slots.wheel());
        int x = box.x(), y = box.y(), size = box.size();
        g.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xB5000000);
        g.fill(x, y, x + size, y + size, ClientQuickUse.open() ? JADE : 0xFFBBA77A);
        g.fill(x + 1, y + 1, x + size - 1, y + size - 1, 0xFF15221F);
        icon(g, item, x + 4, y + 4, QuickUseItems.count(mc.player.getInventory(), item), partial, true);
        progress(g, x + 4, y + 4, ClientQuickUse.progress(QuickUseSnapshot.WHEEL, partial));
        g.pose().pushPose();
        g.pose().translate(0, 0, 210);
        CombatHotbarHud.drawKey(g, ClientCombatKeyMappings.QUICK_WHEEL, x, y);
        g.pose().popPose();
    }

    private static void progress(GuiGraphics g, int x, int y, float fraction) {
        if (fraction <= 0) return;
        g.fill(RenderType.guiOverlay(), x, y + 16 - Math.round(16 * fraction), x + 16, y + 16, 175, 0x807FD1B9);
    }

    private static void icon(GuiGraphics g, Item item, int x, int y, int count, float partial, boolean compact) {
        var mc = Minecraft.getInstance();
        if (count == 0) g.setColor(.55F, .55F, .55F, .4F);
        g.renderItem(item.getDefaultInstance(), x, y);
        if (count == 0) g.setColor(1, 1, 1, 1);
        float fraction = mc.player.getCooldowns().getCooldownPercent(item, partial);
        if (fraction > 0) PillCooldownOverlay.render(g, x, y, fraction);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        int ticks = ClientQuickUse.remaining(item, fraction);
        if (ticks > 0) {
            centered(g, ArtHotbarLayout.cooldownText(ticks), x + 8, y + 8, 18, 0xFFFFF1D1);
        } else {
            String label = Integer.toString(count);
            float scale = compact || count > 99 ? .75F : 1;
            g.pose().translate(x + (compact ? 18 : 17) - mc.font.width(label) * scale, y + (compact ? 12 : 9), 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(mc.font, label, 0, 0, count == 0 ? 0xFFA0A0A0 : 0xFFFFFFFF, true);
        }
        g.pose().popPose();
    }

    @SubscribeEvent
    public static void wheel(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (!ClientQuickUse.open() || mc.player == null || mc.screen != null || mc.options.hideGui) return;
        var g = event.getGuiGraphics();
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        int selected = ClientQuickUse.WHEEL.selected();
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x38000000);
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        var matrix = g.pose().last().pose();
        var vertices = g.bufferSource().getBuffer(RenderType.gui());
        arc(vertices, matrix, 0, INNER, 0, Math.TAU, 0xED0D1412);
        for (int i = 0; i < QuickSlots.WHEEL_SIZE; i++) {
            double start = (i - .5) * SECTOR;
            arc(vertices, matrix, INNER, OUTER, start, SECTOR, selected == i ? GOLD : 0xFF0B110F);
            arc(vertices, matrix, INNER + 1, OUTER - 1, start + .013, SECTOR - .026,
                    selected == i ? 0xFF2B5C50 : 0xFF15221F);
        }
        g.flush();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        for (int i = 0; i < QuickSlots.WHEEL_SIZE; i++) {
            Item item = QuickUseItems.wheelItem(i);
            int x = (int) Math.round(Math.sin(i * SECTOR) * QuickWheel.RADIUS) - 8;
            int y = (int) Math.round(-Math.cos(i * SECTOR) * QuickWheel.RADIUS) - 8;
            icon(g, item, x, y, QuickUseItems.count(mc.player.getInventory(), item), partial, false);
            if (i == ClientQuickUse.slots().wheel()) {
                progress(g, x, y, ClientQuickUse.progress(QuickUseSnapshot.WHEEL, partial));
            }
        }
        if (selected >= 0) {
            String name = QuickUseItems.wheelItem(selected).getDescription().getString();
            centered(g, name, 0, 0, 31, 0xFFF2E6CB);
        }
        int px = (int) Math.round(ClientQuickUse.WHEEL.x()), py = (int) Math.round(ClientQuickUse.WHEEL.y());
        g.fill(RenderType.guiOverlay(), px - 1, py - 1, px + 2, py + 2, 215, JADE);
        g.pose().popPose();
    }

    private static void centered(GuiGraphics g, String label, int x, int y, int width, int color) {
        var font = Minecraft.getInstance().font;
        float scale = Math.min(1, width / (float) Math.max(1, font.width(label)));
        g.pose().pushPose();
        g.pose().translate(x - font.width(label) * scale / 2, y - 4 * scale, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, label, 0, 0, color, true);
        g.pose().popPose();
    }

    /** 顶部为零度，沿顺时针绘制，和鼠标选区使用相同的扇区边界。 */
    private static void arc(VertexConsumer out, Matrix4f pose, int inner, int outer,
                            double start, double span, int color) {
        int segments = (int) Math.ceil(80 * span / Math.TAU);
        float x = (float) Math.sin(start), y = (float) -Math.cos(start);
        for (int i = 1; i <= segments; i++) {
            double angle = start + span * i / segments;
            float nx = (float) Math.sin(angle), ny = (float) -Math.cos(angle);
            out.addVertex(pose, x * inner, y * inner, 0).setColor(color);
            out.addVertex(pose, nx * inner, ny * inner, 0).setColor(color);
            out.addVertex(pose, nx * outer, ny * outer, 0).setColor(color);
            out.addVertex(pose, x * outer, y * outer, 0).setColor(color);
            x = nx;
            y = ny;
        }
    }
}
