package com.example.yuanxian.client.gathering;

import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.gathering.*;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class GatheringScreen extends WorkstationScreen<GatheringMenu> {
    private static final int PAPER = 0xFFE5DECB,
            INK = 0xFF363137,
            GREEN = 0xFF6D5E78,
            EDGE = 0xFF978660;
    private Button start, layers;
    private int layer = 1;
    private GatheringTier blueprintTier;

    public GatheringScreen(GatheringMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = GatheringMenu.WIDTH;
        imageHeight = GatheringMenu.HEIGHT;
    }

    private void send(int button) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    @Override
    protected void init() {
        super.init();
        start =
                addRenderableWidget(
                        new MachineControl(
                                leftPos + 218,
                                topPos + 69,
                                60,
                                53,
                                Part.CONDENSER,
                                Component.literal("启阵"),
                                b -> send(menu.value(0) == 0 ? 0 : 1),
                                () -> menu.value(0) != 0));
        layers =
                control(
                        Part.WHEEL,
                        12,
                        122,
                        107,
                        17,
                        Component.literal("第一层"),
                        b -> {
                            layer = layer % (menu.tier() == GatheringTier.HIGH ? 3 : 2) + 1;
                            b.setMessage(Component.literal("第 " + layer + " 层"));
                        });
        blueprintTier = null;
    }

    private void refreshBlueprint() {
        layers.visible = menu.tier() != GatheringTier.LOW;
        if (blueprintTier != menu.tier()) {
            blueprintTier = menu.tier();
            layer = 1;
            layers.setMessage(Component.literal("第 1 层"));
            var counts =
                    new java.util.LinkedHashMap<
                            net.minecraft.resources.ResourceLocation, Integer>();
            for (var p : GatheringConstruction.pieces(menu.tier()))
                if (!p.air()) counts.merge(p.block(), 1, Integer::sum);
            var list = Component.literal("整阵构件（不含阵心与地基）");
            counts.forEach(
                    (id, count) ->
                            list.append("\n")
                                    .append(
                                            net.minecraft.core.registries.BuiltInRegistries.BLOCK
                                                    .get(id)
                                                    .getName())
                                    .append(" ×" + count));
            layers.setTooltip(Tooltip.create(list));
        }
    }

    @Override
    protected void renderStation(GuiGraphics g, float delta, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        casing(g, Face.SLATE);
        MachineArt.face(g, Face.PAPER, x + 7, y + 23, 117, 116);
        MachineArt.bevel(
                g, x + 152, y + 50, 83, 4, MachineArt.WELL, MachineArt.LIGHT, MachineArt.EDGE);
        var geometry = GatheringRules.get().tier(menu.tier());
        int r = geometry.radius(), cell = 88 / (2 * r + 1);
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                int px = x + 15 + (dx + r) * cell, pz = y + 34 + (dz + r) * cell;
                int color =
                        Math.abs(dx) <= geometry.innerRadius()
                                        && Math.abs(dz) <= geometry.innerRadius()
                                ? 0xFFB1A4B7
                                : 0xFFD3C7B3;
                if (dx == 0 && dz == 0) color = INK;
                for (var node : GatheringPattern.nodes(menu.tier()))
                    if (node.getX() == dx && node.getZ() == dz) color = EDGE;
                for (var p : GatheringConstruction.pieces(menu.tier()))
                    if (p.offset().getX() == dx
                            && p.offset().getZ() == dz
                            && p.offset().getY() == layer)
                        color =
                                p.air()
                                        ? 0xFFDCE0D4
                                        : p.block().getPath().contains("lamp")
                                                ? 0xFFAA8DAD
                                                : p.block().getPath().contains("node")
                                                        ? 0xFF9B8BA2
                                                        : 0xFFB4A376;
                g.fill(px, pz, px + cell - 2, pz + cell - 2, color);
                if (menu.value(4) != 0
                        && menu.value(5) == dx
                        && menu.value(7) == dz
                        && (menu.value(6) == layer || menu.value(6) == 0))
                    g.renderOutline(px - 1, pz - 1, cell, cell, 0xFFB14E38);
            }
        sockets(g);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 10, 8, INK, false);
        g.drawString(
                font,
                menu.value(1) == 1 ? "阵形完整" : "阵形未成",
                218,
                8,
                menu.value(1) == 1 ? GREEN : 0xFF9B4935,
                false);
        g.drawString(font, "北", 61, 24, INK, false);
        String accepted =
                switch (menu.tier()) {
                    case LOW -> "可用：下品";
                    case MEDIUM -> "可用：下品 / 中品";
                    case HIGH -> "可用：下 / 中 / 上品";
                };
        g.drawString(font, accepted, 136, 29, INK, false);
        g.drawString(font, "余能 " + menu.value(2) + " 次", 164, 45, INK, false);
        var active = GatheringFuel.fromWire(menu.value(11));
        var queued = GatheringFuel.fromWire(menu.value(12));
        String fuel =
                menu.value(2) > 0 && active != null
                        ? "余能来自" + active.label
                        : "下一枚 " + menu.value(9) + " 次";
        g.drawString(font, fuel, 164, 57, GREEN, false);
        g.drawString(font, "当前修为 +" + menu.value(8) / 100.0 + "%", 136, 75, INK, false);
        g.drawString(
                font,
                (menu.value(0) == 0 ? "已停阵" : menu.value(1) == 0 ? "缺件暂停" : "已启阵")
                        + " · 受益 "
                        + menu.value(3)
                        + " 人",
                136,
                89,
                INK,
                false);
        String[] issues = {
            "阵心嵌地，阵枢在地面上",
            "缺北侧同品级阵枢",
            "缺东侧同品级阵枢",
            "缺南侧同品级阵枢",
            "缺西侧同品级阵枢",
            "地基需完整实体顶面",
            "中央需两格无障碍空间",
            "结构或归属区块未加载",
            "阵枢被另一阵心共享",
            "阵心无效",
            "构件缺失或朝向不符",
            "阵台或阵门净空受阻"
        };
        int issue = Math.clamp(menu.value(4), 0, issues.length - 1);
        String status = issues[issue];
        if (issue > 0)
            status += " (" + menu.value(5) + "," + menu.value(6) + "," + menu.value(7) + ")";
        if (issue > 0) g.drawString(font, status, 10, 139, 0xFF9B4935, false);
        g.drawString(
                font,
                queued == null
                        ? "待放入可用灵石"
                        : "下一枚" + queued.label + " +" + menu.value(13) / 100.0 + "%",
                136,
                103,
                GREEN,
                false);
        g.drawString(font, menu.value(0) == 0 ? "启阵" : "停阵", 234, 122, MachineArt.INK, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        refreshBlueprint();
        start.active =
                menu.value(0) != 0
                        || menu.value(1) == 1
                                && (menu.value(2) > 0 || !menu.getSlot(0).getItem().isEmpty());
        start.setMessage(Component.literal(menu.value(0) == 0 ? "启阵" : "停阵"));
        super.render(g, mouseX, mouseY, delta);
        renderTooltip(g, mouseX, mouseY);
        int r = GatheringRules.get().tier(menu.tier()).radius(), cell = 88 / (2 * r + 1);
        int dx = (mouseX - leftPos - 15) / cell - r, dz = (mouseY - topPos - 34) / cell - r;
        if (mouseX >= leftPos + 15
                && mouseY >= topPos + 34
                && dx >= -r
                && dx <= r
                && dz >= -r
                && dz <= r) {
            for (var p : GatheringConstruction.pieces(menu.tier()))
                if (p.offset().getX() == dx
                        && p.offset().getZ() == dz
                        && p.offset().getY() == layer) {
                    String facing =
                            switch (p.facing()) {
                                case SOUTH -> "南";
                                case WEST -> "西";
                                case NORTH -> "北";
                                default -> "东";
                            };
                    var text =
                            p.air()
                                    ? Component.literal("留空")
                                    : net.minecraft.core.registries.BuiltInRegistries.BLOCK
                                            .get(p.block())
                                            .getName()
                                            .copy();
                    text.append(" (" + dx + "," + layer + "," + dz + ")");
                    if (!p.air()) text.append(" 朝" + facing);
                    g.renderTooltip(font, text, mouseX, mouseY);
                    break;
                }
        }
    }
}
