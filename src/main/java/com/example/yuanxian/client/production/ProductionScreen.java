package com.example.yuanxian.client.production;

import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.gathering.GatheringRules;
import com.example.yuanxian.gathering.GatheringTier;
import com.example.yuanxian.production.ProductionKind;
import com.example.yuanxian.production.ProductionMenu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

public final class ProductionScreen extends WorkstationScreen<ProductionMenu> {
    private static final int PAPER = 0xFFE5DECB,
            INK = 0xFF363132,
            EDGE = 0xFF9D8A65,
            FILLED = 0xFF84728C,
            WARN = 0xFF994631;
    private Button toggle,
            mode,
            layerButton,
            targetDown,
            targetUp,
            reserveDown,
            reserveUp,
            mediumDown,
            mediumUp;
    private int layer = 1;
    private boolean settings, plan;
    private Button mapTab, settingsTab;
    private ProductionKind drawnKind;
    private Direction drawnDirection;
    private List<ProductionMenu.BlueprintCell> cells = List.of();

    public ProductionScreen(ProductionMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = ProductionMenu.WIDTH;
        imageHeight = ProductionMenu.HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        mapTab = control(Part.BOOK, 266, 3, 19, 17, Component.literal("阵图"), b -> plan = !plan);
        settingsTab =
                control(
                        Part.GEAR,
                        291,
                        3,
                        19,
                        17,
                        Component.literal("生产设置"),
                        b -> settings = !settings);
        toggle =
                addRenderableWidget(
                        new MachineControl(
                                leftPos + 28,
                                topPos + 48,
                                57,
                                56,
                                Part.LEVER,
                                Component.literal("启停"),
                                b -> send(ProductionMenu.TOGGLE),
                                menu::enabled) {
                            @Override
                            protected void renderWidget(GuiGraphics g, int mx, int my, float dt) {
                                boolean mining = menu.kind().mining();
                                int travel =
                                        mining && menu.enabled()
                                                ? Math.min(menu.progress(), 100 - menu.progress())
                                                        / 12
                                                : 0;
                                MachineArt.part(
                                        g,
                                        mining ? Part.DRILL : Part.CONDENSER,
                                        getX() + 1,
                                        getY() + travel,
                                        48,
                                        menu.enabled());
                                MachineArt.part(
                                        g,
                                        Part.LEVER,
                                        getX() + 39,
                                        getY() + 30,
                                        22,
                                        menu.enabled());
                                if (active && isHoveredOrFocused())
                                    MachineArt.mark(
                                            g,
                                            getX(),
                                            getY(),
                                            getWidth(),
                                            getHeight(),
                                            MachineArt.COPPER);
                            }
                        });
        mode = button(Part.WHEEL, 115, 92, 184, ProductionMenu.CHANGE_MODE, "生产模式");
        targetDown = button(Part.LEFT, 262, 110, 20, ProductionMenu.TARGET_DOWN, "降低目标");
        targetUp = button(Part.RIGHT, 286, 110, 20, ProductionMenu.TARGET_UP, "提高目标");
        reserveDown = button(Part.LEFT, 262, 130, 20, ProductionMenu.RESERVE_DOWN, "降低预留");
        reserveUp = button(Part.RIGHT, 286, 130, 20, ProductionMenu.RESERVE_UP, "提高预留");
        mediumDown = button(Part.LEFT, 262, 130, 20, ProductionMenu.MEDIUM_DOWN, "降低中品目标");
        mediumUp = button(Part.RIGHT, 286, 130, 20, ProductionMenu.MEDIUM_UP, "提高中品目标");
        layerButton =
                control(
                        Part.WHEEL,
                        14,
                        128,
                        85,
                        17,
                        Component.empty(),
                        b -> layer = layer % (menu.kind().mining() ? 3 : 2) + 1);
    }

    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private Button button(Part kind, int x, int y, int w, int id, String label) {
        return control(kind, x, y, w, 17, Component.literal(label), b -> send(id));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        var kind = menu.kind();
        boolean mining = kind.mining(), supply = kind == ProductionKind.HIGH && menu.mode() == 3;
        if (kind != drawnKind || menu.facing() != drawnDirection) {
            drawnKind = kind;
            drawnDirection = menu.facing();
            layer = 1;
            cells = menu.blueprint();
        }
        layerButton.setMessage(Component.literal("第 " + layer + " 层"));
        toggle.setMessage(Component.literal(menu.enabled() ? "暂停" : "启动"));
        toggle.active = menu.enabled() || !menu.status().blocked();
        toggle.visible = !plan;
        layerButton.visible = plan;
        settingsTab.visible = kind.hasModes() || mining;
        mode.visible = settings && kind.hasModes();
        mode.setMessage(modeLabel(kind));
        targetDown.visible = targetUp.visible = settings && (mining || supply);
        reserveDown.visible = reserveUp.visible = settings && mining;
        mediumDown.visible = mediumUp.visible = settings && supply;
        super.render(graphics, mouseX, mouseY, delta);
        renderTooltip(graphics, mouseX, mouseY);
        if (plan) drawBlueprintTooltip(graphics, mouseX, mouseY);
    }

    private Component modeLabel(ProductionKind kind) {
        if (kind.mining()) return Component.literal(menu.mode() == 1 ? "赶工采掘" : "常速采掘");
        if (menu.mode() == 3) return Component.literal("优先备货，再凝上品");
        return Component.literal("专产").append(stone(menu.mode()));
    }

    private Component stone(int grade) {
        return BuiltInRegistries.ITEM.get(menu.stoneId(grade)).getDescription();
    }

    @Override
    protected void renderStation(GuiGraphics g, float delta, int mouseX, int mouseY) {
        casing(g, menu.kind().mining() ? Face.IRON : Face.SLATE);
        MachineArt.face(
                g, plan ? Face.PAPER : Face.IRON, leftPos + 7, topPos + 25, 101, workHeight() - 30);
        if (plan) drawBlueprint(g);
        else {
            MachineArt.bevel(
                    g,
                    leftPos + 44,
                    topPos + 39,
                    24,
                    76,
                    MachineArt.WELL,
                    MachineArt.EDGE,
                    MachineArt.LIGHT);
        }
        if (settings) MachineArt.face(g, Face.PAPER, leftPos + 111, topPos + 90, 198, 59);
        sockets(g);
        MachineArt.trough(
                g,
                leftPos + 113,
                topPos + 71,
                193,
                6,
                menu.progress(),
                100,
                menu.kind().mining() ? MachineArt.HEAT : MachineArt.RUNE);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 9, 8, INK, false);
        if (plan) g.drawString(font, "北", 53, 29, INK, false);
        else {
            String action = menu.enabled() ? "暂停" : "启动";
            g.drawString(font, action, 57 - font.width(action) / 2, 117, MachineArt.INK, false);
        }
        if (menu.kind().mining()) g.drawString(font, "矿镐", 152, 34, INK, false);
        g.drawString(font, menu.kind().mining() ? "矿仓" : "晶仓", 270, 34, INK, false);
        var status = menu.status();
        var detail = status.label().copy();
        if (status == ProductionMenu.Status.PART) detail.append(" ").append(menu.expectedPart());
        if (status.blocked()) detail.append(" ").append(coords(menu.issue()));
        g.drawString(font, detail, 114, 56, status.blocked() ? WARN : INK, false);
        var batch =
                menu.kind().mining()
                        ? Component.literal(menu.oreType() == 1 ? "粗玄铁" : "粗铁")
                        : stone(menu.oreType());
        g.drawString(font, batch.copy().append(" " + menu.progress() + "%"), 114, 81, INK, false);
        if (!settings && menu.kind().mining()) {
            g.drawString(
                    font, "矿眼余量 " + menu.reserve() + " / " + menu.capacity(), 114, 110, INK, false);
            MachineArt.trough(
                    g, 114, 125, 94, 5, menu.reserve(), menu.capacity(), MachineArt.COPPER);
        } else if (!settings && menu.kind().hasModes()) {
            g.drawString(font, modeLabel(menu.kind()), 114, 111, INK, false);
        } else if (settings && menu.kind().mining()) {
            g.drawString(font, "备货 " + menu.target() + " 份", 114, 116, INK, false);
            g.drawString(
                    font,
                    "预留 " + menu.reserveFloor() + " · 矿眼 " + menu.reserve() + "/" + menu.capacity(),
                    114,
                    134,
                    INK,
                    false);
        } else if (settings && menu.kind() == ProductionKind.HIGH && menu.mode() == 3) {
            g.drawString(font, "下品备货 " + menu.target() + " 枚", 114, 116, INK, false);
            g.drawString(font, "中品备货 " + menu.mediumTarget() + " 枚", 114, 134, INK, false);
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 256 && (settings || plan)) {
            settings = false;
            plan = false;
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private int radius() {
        return switch (menu.kind()) {
            case MINE -> 2;
            case LOW -> 5;
            case MEDIUM -> 6;
            case HIGH -> 7;
        };
    }

    private int cellSize() {
        return 91 / (radius() * 2 + 1);
    }

    private int leftGrid() {
        return leftPos + 57 - (radius() * 2 + 1) * cellSize() / 2;
    }

    private int topGrid() {
        return topPos + 82 - (radius() * 2 + 1) * cellSize() / 2;
    }

    private void drawBlueprint(GuiGraphics g) {
        int r = radius(), s = cellSize(), left = leftGrid(), top = topGrid();
        int old =
                menu.kind().mining()
                        ? 1
                        : GatheringRules.get()
                                .tier(GatheringTier.fromWire(menu.kind().ordinal() - 1))
                                .radius();
        for (int x = -old; x <= old; x++)
            for (int z = -old; z <= old; z++) {
                int color = x == 0 && z == 0 ? INK : 0xFFABB8A4;
                tile(g, left, top, r, s, x, z, color);
            }
        for (var cell : cells)
            if (cell.offset().getY() == layer) {
                var p = cell.offset();
                tile(
                        g,
                        left,
                        top,
                        r,
                        s,
                        p.getX(),
                        p.getZ(),
                        cell.facing() == null ? FILLED : 0xFF9E764B);
            }
        if (menu.status().blocked() && (menu.issue().getY() == layer || menu.issue().getY() == 0)) {
            var p = menu.issue();
            if (Math.abs(p.getX()) <= r && Math.abs(p.getZ()) <= r) {
                g.renderOutline(left + (p.getX() + r) * s, top + (p.getZ() + r) * s, s, s, WARN);
            }
        }
    }

    private static void tile(
            GuiGraphics g, int left, int top, int r, int s, int x, int z, int color) {
        int px = left + (x + r) * s, pz = top + (z + r) * s;
        g.fill(px, pz, px + s - 1, pz + s - 1, color);
    }

    private void drawBlueprintTooltip(GuiGraphics g, int mouseX, int mouseY) {
        int dx = mouseX - leftGrid(), dz = mouseY - topGrid(), r = radius(), s = cellSize();
        if (dx < 0 || dz < 0 || dx >= (r * 2 + 1) * s || dz >= (r * 2 + 1) * s) return;
        BlockPos pos = new BlockPos(dx / s - r, layer, dz / s - r);
        for (var cell : cells)
            if (cell.offset().equals(pos)) {
                var label = cell.name().copy().append(" " + coords(pos));
                if (cell.facing() != null) label.append(" 朝" + cardinal(cell.facing()));
                g.renderTooltip(font, label, mouseX, mouseY);
                return;
            }
        if (pos.getX() == 0 && pos.getZ() == 0)
            g.renderTooltip(
                    font,
                    Component.literal(menu.kind().mining() ? "天然矿眼在地面层" : "原阵心在地面层"),
                    mouseX,
                    mouseY);
    }

    private static String coords(BlockPos pos) {
        return "(" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + ")";
    }

    private static String cardinal(Direction dir) {
        return switch (dir) {
            case NORTH -> "北";
            case EAST -> "东";
            case SOUTH -> "南";
            case WEST -> "西";
            default -> "上";
        };
    }
}
