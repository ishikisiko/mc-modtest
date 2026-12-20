package com.example.yuanxian.client.arrayterminal;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.arrayterminal.ArrayTerminalMenu.Status;
import com.example.yuanxian.arrayterminal.QiankunTerminalMenu;
import com.example.yuanxian.qiankun.QiankunShape;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class QiankunTerminalScreen extends AbstractContainerScreen<QiankunTerminalMenu> {
    private static final ResourceLocation CASE = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "array_terminal/case");
    private static final int SIDE = QiankunShape.SIDE, TILE = 11, TOP = 52;
    private static final int WARM = 0xFFFFE3B4, JADE = 0xFFA9DABC, QUIET = 0xFFBCD1C7, AMBER = 0xFFFFAF68;

    private final List<ParcelButton> parcels = new ArrayList<>();
    private final List<SizeButton> sizes = new ArrayList<>();
    private final List<MaterialButton> materialButtons = new ArrayList<>();
    private Button build, fill;
    private Item focus;
    private boolean looking;
    private long lastTarget = -1, lastInstalled = -1;
    private boolean lastEditable;

    public QiankunTerminalScreen(QiankunTerminalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 162;
    }

    @Override
    protected void init() {
        imageWidth = Math.min(250, width - 14);
        super.init();
        leftPos = 7;
        topPos = Math.max(6, height - imageHeight - 11);
        parcels.clear();
        sizes.clear();
        materialButtons.clear();

        for (int i = 0; i < SIDE * SIDE; i++) {
            int x = leftPos + 9 + i % SIDE * TILE, y = topPos + TOP + i / SIDE * TILE;
            parcels.add(addRenderableWidget(new ParcelButton(x, y, i)));
        }
        sizes.add(addRenderableWidget(new SizeButton(leftPos + 24, -1, 0)));
        sizes.add(addRenderableWidget(new SizeButton(leftPos + 51, 1, 0)));
        sizes.add(addRenderableWidget(new SizeButton(leftPos + 96, 0, -1)));
        sizes.add(addRenderableWidget(new SizeButton(leftPos + 123, 0, 1)));
        fill = addRenderableWidget(Button.builder(text("fill"), button -> {
            var target = QiankunShape.bounds(menu.selected());
            choose(target.width(), target.depth());
        }).bounds(leftPos + 142, topPos + 25, 33, 15).build());

        for (int i = 0; i < menu.materials().size(); i++)
            materialButtons.add(addRenderableWidget(new MaterialButton(leftPos + 96, topPos + TOP + i * 19, i)));
        build = addRenderableWidget(Button.builder(text("build"), button -> send(QiankunTerminalMenu.BUILD))
                .bounds(leftPos + imageWidth - 61, topPos + 138, 53, 16).build());
        lastTarget = -1;
        refresh();
    }

    private static Component text(String key, Object... args) {
        return Component.translatable(QiankunTerminalMenu.TEXT + key, args);
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private void choose(int width, int depth) {
        send(QiankunTerminalMenu.RECTANGLE + (width - 1) * SIDE + depth - 1);
    }

    Item focusedMaterial() { return focus; }

    @Override
    protected void containerTick() {
        super.containerTick();
        refresh();
    }

    private void refresh() {
        long target = menu.selected(), installed = menu.installed();
        boolean editable = menu.canExtend();
        if (target != lastTarget || installed != lastInstalled || editable != lastEditable) {
            lastTarget = target;
            lastInstalled = installed;
            lastEditable = editable;
            var dimensions = QiankunShape.bounds(target);
            for (var button : sizes) button.update(dimensions, editable, installed);
            for (var button : parcels) button.update(target, installed, editable);
            fill.active = editable;
        }
        for (var button : materialButtons) button.refresh();
        build.active = menu.status() == Status.READY;
        build.setMessage(text(menu.batch() == target ? target == installed ? "repair" : "build" : "build_stage"));
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.blitSprite(CASE, leftPos, topPos, imageWidth, imageHeight);
        int right = leftPos + imageWidth;
        var size = QiankunShape.bounds(menu.selected());
        var built = QiankunShape.bounds(menu.installed());
        g.drawString(font, title, leftPos + 9, topPos + 9, WARM, false);
        var count = text("installed", built.width(), built.depth(), Long.bitCount(menu.installed()) - 1);
        g.drawString(font, count, right - 9 - font.width(count), topPos + 9, JADE, false);
        g.hLine(leftPos + 8, right - 8, topPos + 21, 0xFF566660);
        g.drawString(font, "X", leftPos + 12, topPos + 29, QUIET, false);
        g.drawString(font, Integer.toString(size.width()), leftPos + 41, topPos + 29, WARM, false);
        g.drawString(font, "Z", leftPos + 84, topPos + 29, QUIET, false);
        g.drawString(font, Integer.toString(size.depth()), leftPos + 113, topPos + 29, WARM, false);
        g.drawString(font, text("plan"), leftPos + 9, topPos + 41, QUIET, false);
        g.drawString(font, text("materials"), leftPos + 96, topPos + 41, QUIET, false);

        var status = menu.status();
        var label = switch (status) {
            case COMPLETE -> text(menu.canExtend() ? "complete" : "mark_to_extend");
            case SHARED -> text("overlap");
            case READY -> menu.creative() ? Component.literal("创造模式免材料") : status.label();
            default -> status.label();
        };
        String message = font.plainSubstrByWidth(label.getString(), imageWidth - 76);
        g.drawString(font, message, leftPos + 9, topPos + 142,
                status == Status.COMPLETE || status == Status.READY ? JADE : AMBER, false);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBg(graphics, partialTick, mouseX, mouseY);
    }
    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) { }
    @Override public boolean isPauseScreen() { return false; }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT
                || x >= leftPos && x < leftPos + imageWidth && y >= topPos && y < topPos + imageHeight)
            return super.mouseClicked(x, y, button);
        looking = true;
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (looking && button == GLFW.GLFW_MOUSE_BUTTON_LEFT && minecraft != null && minecraft.player != null) {
            minecraft.player.turn(dx * 4, dy * 4);
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (looking && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            looking = false;
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    private final class SizeButton extends Button {
        private final int dx, dz;
        private int targetWidth, targetDepth;

        SizeButton(int x, int dx, int dz) {
            super(x, topPos + 25, 13, 15, Component.literal(dx + dz < 0 ? "−" : "+"), button -> { }, DEFAULT_NARRATION);
            this.dx = dx;
            this.dz = dz;
            setTooltip(Tooltip.create(text(dx != 0 ? "size_x" : "size_z")));
        }

        void update(QiankunShape.Bounds dimensions, boolean editable, long installed) {
            targetWidth = dimensions.width() + dx;
            targetDepth = dimensions.depth() + dz;
            active = editable && QiankunShape.rectangle(targetWidth, targetDepth, installed) != 0;
        }

        @Override public void onPress() { choose(targetWidth, targetDepth); }
    }

    private final class ParcelButton extends Button {
        private final int index;
        private final long bit;
        private int color;
        private boolean center;

        ParcelButton(int x, int y, int index) {
            super(x, y, TILE - 1, TILE - 1, Component.empty(), button -> { }, DEFAULT_NARRATION);
            this.index = index;
            this.bit = 1L << index;
        }

        void update(long target, long installed, boolean editable) {
            center = bit == QiankunShape.CORE;
            boolean built = (installed & bit) != 0, selected = (target & bit) != 0;
            active = editable && !built && QiankunShape.valid(target ^ bit);
            color = center ? 0xFFB79A60 : built ? 0xFF457262 : selected ? 0xFF799772 : active ? 0xFF384F4C : 0xFF202C2D;
            var label = text(built ? "parcel_installed" : selected ? "parcel_selected" : "parcel_open",
                    index % SIDE - QiankunShape.RADIUS, index / SIDE - QiankunShape.RADIUS);
            setMessage(label);
            setTooltip(Tooltip.create(label));
        }

        @Override public void onPress() { send(QiankunTerminalMenu.TOGGLE + index); }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX(), y = getY();
            g.fill(x, y, x + width, y + height, active && isHoveredOrFocused() ? WARM : 0xFF1A2425);
            g.fill(x + 1, y + 1, x + width - 1, y + height - 1, color);
            if (center) g.fill(x + 3, y + 3, x + width - 3, y + height - 3, WARM);
        }
    }

    private final class MaterialButton extends Button {
        private final int index;

        MaterialButton(int x, int y, int index) {
            super(x, y, imageWidth - 104, 18, Component.empty(), button -> { }, DEFAULT_NARRATION);
            this.index = index;
        }

        void refresh() {
            var item = menu.materials().get(index);
            setMessage(menu.creative() ? item.getDescription().copy().append(" × " + menu.cost(index))
                    : text("material_line", item.getDescription(), menu.stock(index), menu.cost(index)));
            setTooltip(Tooltip.create(getMessage()));
        }

        @Override public void onPress() {
            var item = menu.materials().get(index);
            focus = focus == item ? null : item;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            var item = menu.materials().get(index);
            int x = getX(), y = getY(), right = x + width;
            int stock = menu.stock(index), cost = menu.cost(index);
            g.fill(x, y, right, y + height, focus == item || isHoveredOrFocused() ? 0xFF405951 : 0xFF2D3D3A);
            g.renderItem(item.getDefaultInstance(), x + 1, y + 1);
            String counts = menu.creative() ? "×" + cost : stock + " / " + cost;
            int countX = right - font.width(counts) - 3;
            int budget = Math.max(0, countX - x - 23);
            var name = font.plainSubstrByWidth(item.getDescription().getString(), budget);
            g.drawString(font, name, x + 20, y + 5, WARM, false);
            g.drawString(font, counts, countX, y + 5, !menu.creative() && stock < cost ? AMBER : QUIET, false);
        }
    }

    @EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent
        public static void register(RegisterMenuScreensEvent event) {
            event.register(QiankunTerminalMenu.TYPE.get(), QiankunTerminalScreen::new);
        }
    }
}
