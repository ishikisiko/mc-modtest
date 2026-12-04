package com.example.yuanxian.client.talisman.array;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.talisman.array.TalismanArrayButton.Kind;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.talisman.TalismanContent;
import com.example.yuanxian.talisman.TalismanQuality;
import com.example.yuanxian.talisman.TalismanRules;
import com.example.yuanxian.talisman.array.TalismanArrayLayout;
import com.example.yuanxian.talisman.array.TalismanArrayMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.example.yuanxian.client.talisman.array.TalismanArrayButton.*;

final class TalismanArrayScreen extends WorkstationScreen<TalismanArrayMenu> {
    private static final int PAGE_SIZE = 5, WORK_HEIGHT = 149, SIDEBAR_WIDTH = 96;
    private static final int PREVIEW_X = 105, PREVIEW_Y = 28, PREVIEW_SIZE = 37;
    private final List<TalismanArrayButton> formulas = new ArrayList<>(), orders = new ArrayList<>();
    private final List<ItemStack> formulaIcons = IntStream.range(0, TalismanContent.FORMULA_COUNT)
            .mapToObj(index -> TalismanContent.result(index, 1)).toList();
    private final List<ItemStack> inputIcons = List.of(Items.PAPER.getDefaultInstance(), Items.REDSTONE.getDefaultInstance(),
            Items.INK_SAC.getDefaultInstance(), ModItems.LOW_GRADE_SPIRIT_STONE.get().getDefaultInstance(),
            TalismanContent.PAPER.get().getDefaultInstance(), TalismanContent.INK.get().getDefaultInstance());
    private List<Integer> filtered = List.of();
    private TalismanArrayButton realmButton, previous, next, run, mode, quality, amount, route, priority;
    private final Tooltip startHint = Tooltip.create(Component.literal("以当前玩家的境界和制符资质授权"));
    private final Tooltip stopHint = Tooltip.create(Component.literal("已投料的批次会做完"));
    private int realm, page, lastOrder, lastFormula, lastQuality;
    private ItemStack preview = ItemStack.EMPTY;

    TalismanArrayScreen(TalismanArrayMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 310;
        imageHeight = 239;
    }

    @Override protected void init() {
        super.init();
        orders.clear();
        formulas.clear();
        realmButton = button(Kind.REALM, 7, 25, 82, 15, "", () -> {
            selectRealm((realm + 1) % (TalismanRules.get().realms().size() + 1));
            refresh();
        });
        for (int i = 0; i < PAGE_SIZE; i++) {
            int row = i;
            formulas.add(button(Kind.FORMULA, 4, 43 + i * 17, 88, 17, "", () -> {
                int index = page * PAGE_SIZE + row;
                if (index < filtered.size()) send(TalismanArrayMenu.RECIPE + filtered.get(index));
            }));
        }
        previous = button(Kind.PAGE, 7, 131, 20, 15, "‹", () -> changePage(-1));
        next = button(Kind.PAGE, 69, 131, 20, 15, "›", () -> changePage(1));
        for (int i = 0; i < TalismanArrayMenu.ORDER_COUNT; i++) {
            int order = i;
            orders.add(button(Kind.ORDER, 155 + 29 * i, 5, 25, 15, Integer.toString(i + 1), () -> send(order)));
        }
        quality = button(Kind.SETTING, 151, 49, 74, 15, "", () -> send(TalismanArrayMenu.QUALITY));
        run = button(Kind.START, 233, 32, 68, 26, "", () -> send(TalismanArrayMenu.RUN));
        mode = button(Kind.SETTING, 104, 72, 64, 16, "", () -> send(TalismanArrayMenu.MODE));
        amount = button(Kind.SETTING, 171, 72, 47, 16, "", () -> send(TalismanArrayMenu.AMOUNT));
        route = button(Kind.SETTING, 221, 72, 46, 16, "", () -> send(TalismanArrayMenu.ROUTE));
        priority = button(Kind.SETTING, 270, 72, 33, 16, "", () -> send(TalismanArrayMenu.PRIORITY));
        lastOrder = lastFormula = lastQuality = -1;
        refresh();
    }

    private TalismanArrayButton button(Kind kind, int x, int y, int w, int h, String name, Runnable action) {
        return addRenderableWidget(new TalismanArrayButton(kind, leftPos + x, topPos + y, w, h, name, action));
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private void selectRealm(int selected) {
        realm = selected;
        page = 0;
        filtered = IntStream.range(0, TalismanContent.FORMULA_COUNT)
                .filter(i -> TalismanContent.VARIANTS.get(i).realm() == realm).boxed().toList();
    }

    private int pages() { return Math.max(1, Math.ceilDiv(filtered.size(), PAGE_SIZE)); }

    private void changePage(int step) {
        page = Math.clamp(page + step, 0, pages() - 1);
        refresh();
    }

    @Override protected void containerTick() {
        super.containerTick();
        refresh();
    }

    private void refresh() {
        int order = menu.value(1), formula = menu.value(2), grade = Math.max(1, menu.value(3));
        boolean running = menu.value(9) != 0;
        boolean available = order < menu.availableOrders();
        boolean edit = available && !running;
        if (lastFormula != formula || lastQuality != grade)
            preview = TalismanContent.result(formula, grade);
        if (lastOrder != order || lastFormula != formula) {
            selectRealm(TalismanContent.VARIANTS.get(formula).realm());
            page = Math.max(0, filtered.indexOf(formula) / PAGE_SIZE);
        }
        lastOrder = order;
        lastFormula = formula;
        lastQuality = grade;
        realmButton.label(realm == 0 ? "通用符式" : TalismanRules.get().realms().get(realm - 1).label() + "符式");
        previous.visible = next.visible = pages() > 1;
        previous.active = page > 0;
        next.active = page + 1 < pages();
        for (int i = 0; i < formulas.size(); i++) {
            var button = formulas.get(i);
            int index = page * PAGE_SIZE + i;
            button.visible = index < filtered.size();
            if (!button.visible) continue;
            int recipe = filtered.get(index);
            var variant = TalismanContent.VARIANTS.get(recipe);
            String name = variant.name().getString();
            button.label(name.substring(name.indexOf('·') + 1));
            button.icon = formulaIcons.get(recipe);
            button.selected = recipe == formula;
            button.active = edit;
        }
        for (int i = 0; i < orders.size(); i++) {
            var button = orders.get(i);
            button.visible = i < menu.availableOrders();
            button.selected = i == order;
        }
        int productionMode = menu.value(4);
        mode.label(switch (productionMode) { case 1 -> "连续生产"; case 2 -> "补充库存"; default -> "按定额生产"; });
        quality.label("品质 " + TalismanQuality.name(grade).getString());
        amount.label((productionMode == 2 ? "目标 " : "定额 ") + menu.value(5));
        route.label(menu.value(7) == 0 ? "通用出口" : "出料 " + menu.value(7));
        priority.label("优先 " + menu.value(8));
        mode.active = quality.active = amount.active = route.active = priority.active = edit;
        amount.visible = productionMode != 1;
        route.visible = priority.visible = menu.value(0) == 3;
        run.active = available;
        run.selected = running;
        run.label(running ? "暂停工单" : "启动工单");
        run.setTooltip(running ? stopHint : startHint);
    }

    @Override protected void renderStation(GuiGraphics g, float delta, int mx, int my) {
        int x = leftPos, y = topPos;
        g.fill(x, y, x + imageWidth, y + WORK_HEIGHT, 0xFF25372F);
        g.fill(x + 1, y + 1, x + imageWidth - 1, y + WORK_HEIGHT - 1, PAPER);
        g.fill(x + 1, y + 1, x + SIDEBAR_WIDTH, y + WORK_HEIGHT - 1, SIDEBAR);
        g.fill(x + SIDEBAR_WIDTH, y + 1, x + SIDEBAR_WIDTH + 2, y + WORK_HEIGHT - 1, GOLD);
        g.fill(x + 6, y + 21, x + 90, y + 22, 0xFF526557);
        g.fill(x + 103, y + 23, x + 304, y + 24, 0xFFBAAF91);
        g.fill(x + 101, y + 102, x + 307, y + 146, 0xFFE1D8BD);
        g.fill(x + 101, y + 102, x + 307, y + 103, 0xFFBCAD8C);
        g.fill(x + 214, y + 106, x + 215, y + 142, 0xFFBCAE8F);

        int px = x + PREVIEW_X, py = y + PREVIEW_Y;
        g.fill(px + 1, py + 1, px + PREVIEW_SIZE + 1, py + PREVIEW_SIZE + 1, 0xFFBCAC88);
        g.fill(px, py, px + PREVIEW_SIZE, py + PREVIEW_SIZE, 0xFF42594C);
        g.fill(px, py, px + 8, py + 1, GOLD);
        g.fill(px, py, px + 1, py + 8, GOLD);
        g.fill(px + PREVIEW_SIZE - 8, py + PREVIEW_SIZE - 1, px + PREVIEW_SIZE, py + PREVIEW_SIZE, GOLD);
        g.pose().pushPose();
        g.pose().translate(px + 2, py + 2, 0);
        g.pose().scale(2.0f, 2.0f, 1.0f);
        g.renderFakeItem(preview, 0, 0);
        g.pose().popPose();

        int duration = TalismanArrayLayout.settings().ticks();
        for (var slot : stationSlots) {
            int sx = x + slot.x, sy = y + slot.y;
            int lane = slot.index - TalismanArrayMenu.INPUT_COUNT;
            boolean output = lane >= 0;
            g.fill(sx - 1, sy - 1, sx + 17, sy + 17, output ? 0xFF71816A : 0xFFAD9C79);
            g.fill(sx, sy, sx + 16, sy + 16, output ? 0xFFC3CEB3 : 0xFFD4C7A7);
            if (!output && !slot.hasItem()) {
                g.renderFakeItem(inputIcons.get(slot.index), sx, sy);
                g.fill(sx, sy, sx + 16, sy + 16, 0x99D4C7A7);
            }
            if (output && lane < menu.availableOrders()) {
                int ticks = menu.laneTicks(lane);
                g.fill(sx, sy + 18, sx + 16, sy + 20, 0xFFA1AF94);
                if (ticks > 0) g.fill(sx, sy + 18, sx + 16 * (duration - ticks) / duration, sy + 20, JADE);
            }
        }
        // The inventory tag adjoins the detached pocket. The work surface ends above the gap.
        int tagX = x + TalismanArrayMenu.INVENTORY_X - 39, tagY = y + TalismanArrayMenu.INVENTORY_Y - 4;
        g.fill(tagX, tagY, tagX + 35, tagY + 17, 0xFF34454A);
        g.fill(tagX, tagY, tagX + 2, tagY + 17, GOLD);
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, CultivationInkTheme.brush("拓符阵"), 8, 8, BONE, false);
        if (pages() > 1)
            CultivationInkTheme.centered(g, font, (page + 1) + " / " + pages(), 30, 134, 36, false, GOLD);
        CultivationInkTheme.text(g, font, menu.availableOrders() == 0 ? "尚未成阵" : "工单", 105, 8, 48, MUTED);
        CultivationInkTheme.title(g, font, TalismanContent.VARIANTS.get(menu.value(2)).name().getString(),
                151, 31, 81);
        String status = statusText();
        if (!status.isEmpty()) CultivationInkTheme.text(g, font, status, 105, 91, 197,
                menu.value(4) == 2 || menu.value(0) == 0 ? VERMILION : MUTED);
        CultivationInkTheme.text(g, font, "原料", 103, 108, 70, MUTED);
        CultivationInkTheme.text(g, font, "符材", 178, 108, 34, MUTED);
        CultivationInkTheme.text(g, font, "出符", 217, 108, 84, JADE);
        CultivationInkTheme.centered(g, font, playerInventoryTitle.getString(),
                TalismanArrayMenu.INVENTORY_X - 36, TalismanArrayMenu.INVENTORY_Y + 1, 31, false, BONE);
    }

    private String statusText() {
        if (menu.value(0) == 0) return "可用搭建终端查看阵图";
        return switch (menu.value(4)) {
            case 0 -> menu.value(6) > 0 ? "待投产 " + menu.value(6) + " 张" : "";
            case 2 -> menu.value(7) == 0 ? "请为工单选择一路出料"
                    : menu.hasStockTarget() ? "" : "在该路唯一出口外接箱子或木桶";
            default -> "";
        };
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        renderTooltip(g, mx, my);
        if (hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.index < inputIcons.size()) {
            g.renderTooltip(font, inputIcons.get(hoveredSlot.index).getHoverName(), mx, my);
        } else if (isHovering(PREVIEW_X, PREVIEW_Y, PREVIEW_SIZE, PREVIEW_SIZE, mx, my)) {
            g.renderTooltip(font, preview, mx, my);
        } else {
            for (int i = 0; i < formulas.size(); i++) {
                var button = formulas.get(i);
                if (button.visible && button.isMouseOver(mx, my)) {
                    g.renderTooltip(font, TalismanContent.VARIANTS.get(filtered.get(page * PAGE_SIZE + i)).name(), mx, my);
                    break;
                }
            }
        }
    }
}
