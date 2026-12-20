package com.example.yuanxian.client.arrayterminal;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.arrayterminal.ArrayBlueprint;
import com.example.yuanxian.arrayterminal.ArrayTerminalMenu;
import com.example.yuanxian.arrayterminal.ArrayTerminalMenu.Status;
import com.example.yuanxian.item.ModItems;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.BooleanSupplier;

public final class ArrayTerminalScreen extends AbstractContainerScreen<ArrayTerminalMenu> {
    private static final ResourceLocation CASE = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "array_terminal/case");
    private static final String TEXT = ArrayTerminalMenu.TEXT;
    private static final String[] GRADES = {"Ⅰ", "Ⅱ", "Ⅲ"};
    private static final int WARM = 0xFFF1E4CD, JADE = 0xFFAEF0CA, QUIET = 0xFFB7CAC1, AMBER = 0xFFFFBE8A;
    private static final int SLOT = 20, SLOT_STEP = 22, LINE = 17, ACTION = 62;
    private static final int FRAME_HEIGHT = 71;

    record Material(Item item, int total, int installed, int stock) {
        int needed() { return total - installed; }
        boolean shortStock() { return stock >= 0 && stock < needed(); }
        Component counts() {
            return stock < 0 ? Component.literal("需放 " + needed())
                    : Component.translatable(TEXT + "stock_counts", stock, needed());
        }
    }

    private final List<PartButton> tray = new ArrayList<>();
    private final List<PartButton> drawer = new ArrayList<>();
    private List<Material> whole = List.of(), needed = List.of();
    private Item chosen;
    private int trayOffset, drawerOffset, lastTier, lastFormed;
    private boolean drawerOpen, fullList, inspectInstalled, appearance;
    private boolean looking, dragged;
    private int drawerX, drawerY, drawerWidth, drawerRows;
    private TerminalButton dismantle, build, listButton, pendingButton, fullButton, viewButton, trayBack, trayNext, drawerBack, drawerNext;

    public ArrayTerminalScreen(ArrayTerminalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = FRAME_HEIGHT;
    }

    @Override
    protected void init() {
        imageWidth = Math.min(252, width - 14);
        super.init();
        leftPos = 7;
        topPos = height - imageHeight - 28;
        int right = leftPos + imageWidth;
        drawerWidth = Math.min(imageWidth - 12, 200);
        drawerX = right - drawerWidth;
        drawerRows = Mth.clamp((topPos - 53) / LINE, 1, 6);
        drawerY = topPos - 5 - 29 - drawerRows * LINE;
        tray.clear();
        drawer.clear();

        for (int index = 0; index < GRADES.length; index++) {
            int tier = index + 1;
            var button = widget(leftPos + 7 + index * 19, topPos + 7, 18, 15,
                    Component.literal(GRADES[index]), () -> select(tier), () -> menu.selected() == tier);
            button.setTooltip(Tooltip.create(menu.site().tierName(tier)));
        }
        listButton = widget(right - 54, topPos + 7, 47, 15, text("list"), this::toggleDrawer, () -> drawerOpen);
        dismantle = widget(right - 99, topPos + 7, 40, 15, text("dismantle"), this::confirmDismantle, () -> false);
        build = widget(right - 7 - ACTION, topPos + 44, ACTION, 19, text("build"),
                () -> send(ArrayTerminalMenu.BUILD + menu.selected()), () -> false);
        viewButton = widget(width - 72, 8, 65, 16, text("formed_view"), () -> appearance = !appearance, () -> appearance);
        int trayWidth = imageWidth - ACTION - 32;
        int slots = Math.max(1, (trayWidth - 24) / SLOT_STEP);
        trayBack = widget(leftPos + 7, topPos + 45, 10, SLOT, Component.literal("‹"), () -> scrollTray(-1), () -> false);
        for (int index = 0; index < slots; index++) {
            var button = new PartButton(leftPos + 7 + index * SLOT_STEP, topPos + 45, SLOT, SLOT, false);
            tray.add(addRenderableWidget(button));
        }
        trayNext = widget(leftPos + 20 + slots * SLOT_STEP, topPos + 45, 10, SLOT, Component.literal("›"),
                () -> scrollTray(1), () -> false);
        pendingButton = widget(drawerX + 7, drawerY + 6, 39, 15, text("pending"), () -> showList(false), () -> !fullList);
        fullButton = widget(drawerX + 48, drawerY + 6, 39, 15, text("whole"), () -> showList(true), () -> fullList);
        drawerBack = widget(drawerX + drawerWidth - 33, drawerY + 6, 12, 15, Component.literal("▴"),
                () -> scrollDrawer(-1), () -> false);
        drawerNext = widget(drawerX + drawerWidth - 20, drawerY + 6, 12, 15, Component.literal("▾"),
                () -> scrollDrawer(1), () -> false);
        for (int index = 0; index < drawerRows; index++) {
            var button = new PartButton(drawerX + 7, drawerY + 24 + index * LINE, drawerWidth - 14, LINE, true);
            drawer.add(addRenderableWidget(button));
        }
        refresh();
    }

    private static Component text(String key) { return Component.translatable(TEXT + key); }

    private TerminalButton widget(int x, int y, int w, int h, Component label, Runnable action, BooleanSupplier selected) {
        return addRenderableWidget(new TerminalButton(x, y, w, h, label, action, selected));
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private void select(int tier) {
        trayOffset = 0;
        drawerOffset = 0;
        send(tier);
    }

    private void toggleDrawer() {
        drawerOpen = !drawerOpen;
        drawerOffset = 0;
        refresh();
    }

    private void showList(boolean full) {
        fullList = full;
        drawerOffset = 0;
        refresh();
    }

    private List<Material> drawerMaterials() { return fullList ? whole : needed; }

    private void scrollTray(int offset) {
        trayOffset = Mth.clamp(trayOffset + offset, 0, Math.max(0, needed.size() - tray.size()));
        updateControls();
    }

    private void scrollDrawer(int offset) {
        drawerOffset = Mth.clamp(drawerOffset + offset, 0, Math.max(0, drawerMaterials().size() - drawerRows));
        updateControls();
    }

    private void choose(Material material, boolean includeInstalled) {
        chosen = material.item();
        inspectInstalled = includeInstalled;
        appearance = false;
        if (drawerOpen) {
            drawerOpen = false;
            setFocused(listButton);
        }
        updateControls();
    }

    void chooseProjectedPart(Item item) {
        whole.stream().filter(row -> row.item() == item).findFirst().ifPresent(row -> choose(row, inspectInstalled));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        refresh();
    }

    private void refresh() {
        int tier = menu.selected();
        if (lastTier != tier) {
            trayOffset = 0;
            drawerOffset = 0;
            inspectInstalled = false;
        }
        if (menu.formed() > lastFormed && menu.formed() == tier) appearance = false;
        lastTier = tier;
        lastFormed = menu.formed();
        var parts = new LinkedHashMap<Item, int[]>();
        var cells = menu.cells();
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            var mark = menu.mark(i);
            if (cell.air() || mark == ArrayBlueprint.Mark.UNAVAILABLE || mark == ArrayBlueprint.Mark.BLOCKED) continue;
            int[] counts = parts.computeIfAbsent(cell.item(), item -> new int[2]);
            counts[0]++;
            if (mark == ArrayBlueprint.Mark.INSTALLED || cell.pos().equals(menu.site().root())) counts[1]++;
        }
        whole = parts.entrySet().stream().map(entry -> new Material(entry.getKey(), entry.getValue()[0],
                entry.getValue()[1], menu.creative() ? -1 : menu.stock(entry.getKey()))).toList();
        needed = whole.stream().filter(material -> material.needed() > 0).toList();
        var selectable = inspectInstalled ? whole : needed;
        if (selectable.stream().noneMatch(material -> material.item() == chosen)) {
            chosen = selectable.stream().filter(Material::shortStock).findFirst()
                    .or(() -> selectable.stream().findFirst()).map(Material::item).orElse(null);
        }
        trayOffset = Math.min(trayOffset, Math.max(0, needed.size() - tray.size()));
        drawerOffset = Math.min(drawerOffset, Math.max(0, drawerMaterials().size() - drawerRows));
        updateControls();
    }

    private void confirmDismantle() {
        if (minecraft == null) return;
        minecraft.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(accepted -> {
            minecraft.setScreen(this);
            if (accepted) send(ArrayTerminalMenu.DISMANTLE);
        }, text("dismantle_title"), text("dismantle_detail")));
    }

    private void updateControls() {
        build.active = menu.status() == Status.READY;
        dismantle.active = menu.formed() > 0;
        build.setMessage(text(menu.status() == Status.COMPLETE ? "built" :
                menu.formed() > 0 && menu.selected() > menu.formed() ? "upgrade" : "build"));
        viewButton.setMessage(text(appearance ? "layout_view" : "formed_view"));
        boolean scrollTray = tray.size() < needed.size();
        trayBack.visible = trayNext.visible = scrollTray;
        trayBack.active = trayOffset > 0;
        trayNext.active = trayOffset + tray.size() < needed.size();
        for (int index = 0; index < tray.size(); index++) {
            var button = tray.get(index);
            button.setX(leftPos + (scrollTray ? 19 : 7) + index * SLOT_STEP);
            button.bind(rowAt(needed, trayOffset + index));
        }

        pendingButton.visible = fullButton.visible = drawerBack.visible = drawerNext.visible = drawerOpen;
        drawerBack.active = drawerOffset > 0;
        drawerNext.active = drawerOffset + drawerRows < drawerMaterials().size();
        for (int index = 0; index < drawer.size(); index++)
            drawer.get(index).bind(drawerOpen ? rowAt(drawerMaterials(), drawerOffset + index) : null);
    }

    private static Material rowAt(List<Material> rows, int index) { return index < rows.size() ? rows.get(index) : null; }

    Item chosenPart() { return chosen; }
    boolean showInstalled() { return inspectInstalled; }
    boolean showAppearance() { return appearance && menu.status() != Status.LOADING && menu.formed() != menu.selected(); }

    boolean shortStock(Item item) {
        return needed.stream().anyMatch(row -> row.item() == item && row.shortStock());
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.blitSprite(CASE, leftPos, topPos, imageWidth, imageHeight);
        int right = leftPos + imageWidth;
        int targetX = leftPos + 67, baseline = topPos + 10;
        int side = menu.site().radius(menu.selected()) * 2 + 1;
        var target = menu.site().tierName(menu.selected());
        drawFitted(g, target, targetX, baseline, right - 57 - targetX, WARM);
        int sizeX = targetX + font.width(target) + 6;
        var size = Component.literal(side + "×" + menu.site().depth(menu.selected()));
        if (sizeX + font.width(size) < right - 57) g.drawString(font, size, sizeX, baseline, QUIET, false);
        g.hLine(leftPos + 7, right - 8, topPos + 27, 0xFF566660);

        var selected = whole.stream().filter(row -> row.item() == chosen).findFirst().orElse(null);
        if (selected != null) {
            Component count = inspectInstalled
                    ? Component.translatable(TEXT + "installed_counts", selected.installed(), selected.total())
                    : selected.counts();
            int budget = imageWidth - ACTION - 28 - font.width(count) - 4;
            var name = selected.item().getDescription();
            drawFitted(g, name, leftPos + 7, topPos + 33, budget, WARM);
            g.drawString(font, count, leftPos + 11 + Math.max(0, Math.min(font.width(name), budget)), topPos + 33,
                    selected.shortStock() && !inspectInstalled ? AMBER : QUIET, false);
        } else if (menu.status() == Status.COMPLETE) {
            g.drawString(font, text("installed"), leftPos + 8, topPos + 51, QUIET, false);
        }
        var status = menu.feedback() != Status.LOADING ? menu.feedback() : menu.status();
        var label = status == Status.READY && menu.creative() ? Component.literal("免材料") : status.label();
        g.drawString(font, label, right - 8 - font.width(label), topPos + 33,
                status == Status.READY || status == Status.COMPLETE ? JADE : AMBER, false);
        if (drawerOpen) {
            g.blitSprite(CASE, drawerX, drawerY, drawerWidth, 29 + drawerRows * LINE);
            var columns = menu.creative() && !fullList ? Component.literal("需放") : text(fullList ? "site_total" : "stock_total");
            int x = drawerX + drawerWidth - 37 - font.width(columns);
            if (x >= drawerX + 89) g.drawString(font, columns, x, drawerY + 9, QUIET, false);
            if (drawerMaterials().isEmpty()) g.drawString(font, text("installed"), drawerX + 8, drawerY + 28, QUIET, false);
        }

        var current = Component.translatable(TEXT + "current", menu.site().tierName(menu.formed()));
        int tagWidth = font.width(current) + 28;
        g.fill(7, 8, 7 + tagWidth, 28, 0xDA172325);
        g.fill(7, 8, 9, 28, 0xFF789B8D);
        g.renderItem(ModItems.ARRAY_TERMINAL.get().getDefaultInstance(), 11, 10);
        g.drawString(font, current, 30, 14, WARM, true);
        var hint = text("turn");
        g.drawString(font, hint, width - 7 - font.width(hint), 28, QUIET, true);
    }

    private void drawFitted(GuiGraphics g, Component text, int x, int y, int limit, int color) {
        if (limit < font.width("…")) return;
        String value = text.getString();
        if (font.width(value) > limit) value = font.plainSubstrByWidth(value, limit - font.width("…")) + "…";
        g.drawString(font, value, x, y, color, false);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) { }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) { }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_3) {
            select(key - GLFW.GLFW_KEY_1 + 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && drawerOpen) {
            toggleDrawer();
            setFocused(listButton);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (dy != 0 && drawerOpen && x >= drawerX && x < drawerX + drawerWidth && y >= drawerY && y < topPos) {
            scrollDrawer(dy < 0 ? 1 : -1);
            return true;
        }
        if (dy != 0 && x >= leftPos && x < leftPos + imageWidth - ACTION && y >= topPos + 43 && y < topPos + imageHeight) {
            scrollTray(dy < 0 ? 1 : -1);
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT || viewButton.isMouseOver(x, y)
                || (x < leftPos + imageWidth && y >= topPos)
                || (drawerOpen && x >= drawerX && x < drawerX + drawerWidth && y >= drawerY && y < topPos))
            return super.mouseClicked(x, y, button);
        looking = true;
        dragged = false;
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (looking && button == GLFW.GLFW_MOUSE_BUTTON_LEFT && minecraft != null && minecraft.player != null) {
            minecraft.player.turn(dx * 4, dy * 4);
            dragged |= dx != 0 || dy != 0;
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (looking && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            looking = false;
            if (!dragged) ArrayTerminalProjection.pick(this, x, y);
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    private final class PartButton extends Button {
        private final boolean row;
        private Material material;

        PartButton(int x, int y, int w, int h, boolean row) {
            super(x, y, w, h, Component.empty(), ignored -> { }, DEFAULT_NARRATION);
            this.row = row;
        }

        void bind(Material value) {
            visible = active = value != null;
            material = value;
            if (value == null) return;
            var amount = row && fullList
                    ? Component.translatable(TEXT + "installed_counts", value.installed(), value.total())
                    : value.counts();
            setMessage(Component.translatable(TEXT + "material_details", value.item().getDescription(), amount));
            setTooltip(Tooltip.create(getMessage()));
        }

        @Override public void onPress() {
            if (material != null) choose(material, row && fullList);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            if (material == null) return;
            int x = getX(), y = getY();
            boolean selected = material.item() == chosen || isHoveredOrFocused();
            if (row) {
                if (selected) g.fill(x, y, x + width, y + height, 0xFF415852);
                g.hLine(x, x + width - 1, y + height - 1, 0xFF4B5854);
                g.renderItem(material.item().getDefaultInstance(), x + 1, y);
                String counts = (fullList ? material.installed() + "/" + material.total()
                        : menu.creative() ? Integer.toString(material.needed()) : material.stock() + "/" + material.needed());
                int right = x + width - font.width(counts) - 2;
                drawFitted(g, material.item().getDescription(), x + 21, y + 4, right - x - 23, WARM);
                g.drawString(font, counts, right, y + 4, !fullList && material.shortStock() ? AMBER : QUIET, false);
            } else {
                bevel(g, x, y, width, height, selected, true, 0xFF4A5652);
                g.renderItem(material.item().getDefaultInstance(), x + 2, y + 2);
                if (material.shortStock()) g.fill(x + 2, y + 2, x + 5, y + 5, AMBER);
                String count = Integer.toString(material.needed());
                g.drawString(font, count, x + width - font.width(count) - 2, y + height - 9, 0xFFFFFFFF, true);
            }
        }
    }

    private final class TerminalButton extends Button {
        private final BooleanSupplier selected;

        TerminalButton(int x, int y, int w, int h, Component label, Runnable action, BooleanSupplier selected) {
            super(x, y, w, h, label, button -> action.run(), DEFAULT_NARRATION);
            this.selected = selected;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean pressed = selected.getAsBoolean();
            int face = pressed ? 0xFF715B3F : this == build && active ? 0xFF396858 : 0xFF414C4B;
            bevel(g, getX(), getY(), width, height, pressed || isHoveredOrFocused(), active, face);
            int color = active ? WARM : 0xFFACB7B1;
            Font renderer = ArrayTerminalScreen.this.font;
            g.drawCenteredString(renderer, getMessage(), getX() + width / 2, getY() + (height - 8) / 2, color);
        }
    }

    private static void bevel(GuiGraphics g, int x, int y, int width, int height, boolean edged, boolean active, int face) {
        g.fill(x, y, x + width, y + height, edged ? 0xFFD3AB75 : 0xFF1A2325);
        g.fill(x + 1, y + 1, x + width - 1, y + height - 1, active ? face : 0xFF343B3C);
        g.hLine(x + 1, x + width - 2, y + 1, edged ? 0xFFF0CD91 : 0xFF788780);
        g.hLine(x + 1, x + width - 2, y + height - 2, 0xFF232C2C);
    }

    @EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent
        public static void register(RegisterMenuScreensEvent event) {
            event.register(ArrayTerminalMenu.TYPE.get(), ArrayTerminalScreen::new);
        }
    }
}
