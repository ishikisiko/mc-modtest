package com.example.yuanxian.client.forging.jei;

import com.example.yuanxian.qiankun.QiankunShape;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.inputs.IJeiGuiEventListener;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

import static com.example.yuanxian.client.forging.jei.AssemblyJeiCategory.*;

/** Per-layout camera and layer selection; no mutable state is shared by recipe lookups. */
final class AssemblyJeiView implements IRecipeWidget, IJeiGuiEventListener {
    private static final int INK = 0xff353b37, JADE = 0xff246750;
    private static final int PANEL = 154, GRID_X = 161, GRID_Y = 35, PITCH = 6;
    private final AssemblyJeiRecipe initial;
    private AssemblyJeiRecipe recipe;
    private AssemblyModel model;
    private int layer;
    private float yaw = -32, pitch = 30;

    AssemblyJeiView(AssemblyJeiRecipe recipe) {
        initial = recipe;
        show(recipe);
    }

    private void show(AssemblyJeiRecipe recipe) {
        this.recipe = recipe;
        model = new AssemblyModel(recipe);
        layer = 0;
    }

    @Override public ScreenPosition getPosition() { return new ScreenPosition(0, 0); }
    @Override public ScreenRectangle getArea() { return new ScreenRectangle(0, 0, WIDTH, 92); }

    @Override public void drawWidget(GuiGraphics g, double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        g.drawString(font, recipe.title(), 1, 1, INK, false);
        String totals = model.dimensions() + "  共 " + model.total() + " 块";
        g.drawString(font, totals, WIDTH - 1 - font.width(totals), 1, INK, false);
        Item focused = null;
        for (int i = 0; i < initial.materials().size(); i++) {
            var material = initial.materials().get(i);
            int x = x(i), y = y(i);
            if (mouseX >= x && mouseX < x + 40 && mouseY >= y && mouseY < y + 17) focused = material.item();
            String count = (material.optional() ? "≤" : "") + recipe.count(material.item());
            g.drawString(font, count, x + 17, y + 4, material.optional() ? JADE : INK, false);
        }
        model.draw(g, 0, 12, PANEL, 79, yaw, pitch, layer, focused);
        button(g, PANEL + 2, 13, 13, "<", mouseX, mouseY);
        button(g, WIDTH - 14, 13, 13, ">", mouseX, mouseY);
        String level = layer == 0 ? "全层" : layer + "层";
        g.drawString(font, level, 182 - font.width(level) / 2, 16, INK, false);
        if (initial.parcels() != 0) {
            for (int i = 0; i < QiankunShape.SIDE * QiankunShape.SIDE; i++) {
                int x = GRID_X + i % QiankunShape.SIDE * PITCH;
                int y = GRID_Y + i / QiankunShape.SIDE * PITCH;
                long bit = 1L << i;
                int color = bit == QiankunShape.CORE ? 0xffa86428 : (bit & recipe.parcels()) != 0 ? JADE : 0xff98958a;
                g.fill(x, y, x + PITCH - 1, y + PITCH - 1, color);
            }
            button(g, 156, 78, 25, "铺满", mouseX, mouseY);
            button(g, 183, 78, 25, "复位", mouseX, mouseY);
        } else {
            button(g, 157, 35, 50, "俯视", mouseX, mouseY);
            button(g, 157, 52, 50, "复位", mouseX, mouseY);
            if (!recipe.note().isEmpty()) g.drawString(font, "场地要求", 162, 75, JADE, false);
            else if (initial.materials().stream().anyMatch(AssemblyJeiRecipe.Material::optional)) {
                g.drawString(font, "≤ 可换", 165, 75, JADE, false);
            }
        }
    }

    private static void button(GuiGraphics g, int x, int y, int width, String text, double mx, double my) {
        var font = Minecraft.getInstance().font;
        boolean hover = mx >= x && mx < x + width && my >= y && my < y + 13;
        g.fill(x, y, x + width, y + 13, hover ? 0xff97c8b5 : 0xffd4d5c9);
        g.renderOutline(x, y, width, 13, 0xff777b70);
        g.drawString(font, text, x + (width - font.width(text)) / 2, y + 3, INK, false);
    }

    @Override public void getTooltip(ITooltipBuilder tooltip, double x, double y) {
        if (y >= 92) return;
        if (x < PANEL && y >= 12) {
            tooltip.add(Component.literal("拖动旋转，滚轮逐层查看，右键复位"));
        } else if (x >= PANEL && y >= 30 && recipe.parcels() != 0) {
            tooltip.add(Component.literal("点击增减阵段。各段须与中央核心连通。"));
        }
        if (!recipe.note().isEmpty()) tooltip.add(Component.literal(recipe.note()));
    }

    private void cycle(int delta) { layer = Math.floorMod(layer + delta, model.height() + 1); }

    private void reset() {
        yaw = -32;
        pitch = 30;
        layer = 0;
        if (recipe != initial) show(initial);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (y < 12 || y >= 92) return false;
        if (button == 1) { reset(); return true; }
        if (button != 0) return false;
        if (x < PANEL) return true;
        if (y >= 13 && y < 26) {
            if (x < 169) cycle(-1);
            else if (x >= WIDTH - 14) cycle(1);
            else layer = 0;
            return true;
        }
        if (initial.parcels() == 0) {
            if (y >= 35 && y < 48) { pitch = 90; yaw = 0; }
            else if (y >= 52 && y < 65) reset();
            else return false;
        } else if (y >= 78) {
            if (x < 182) show(AssemblyJeiRecipe.qiankun(QiankunShape.FULL));
            else reset();
        } else if (x >= GRID_X && y >= GRID_Y) {
            int column = (int) (x - GRID_X) / PITCH, row = (int) (y - GRID_Y) / PITCH;
            if (column >= QiankunShape.SIDE || row >= QiankunShape.SIDE) return false;
            long next = recipe.parcels() ^ (1L << (row * QiankunShape.SIDE + column));
            if (QiankunShape.valid(next)) show(AssemblyJeiRecipe.qiankun(next));
        }
        return true;
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (button != 0 || x >= PANEL) return false;
        yaw += (float) dx * 1.6f;
        pitch = Math.clamp(pitch + (float) dy, -80f, 90f);
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (x >= PANEL || y < 12 || vertical == 0) return false;
        cycle(vertical > 0 ? 1 : -1);
        return true;
    }
}
