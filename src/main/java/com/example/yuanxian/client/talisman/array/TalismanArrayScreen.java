package com.example.yuanxian.client.talisman.array;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.talisman.TalismanContent;
import com.example.yuanxian.talisman.TalismanQuality;
import com.example.yuanxian.talisman.TalismanRules;
import com.example.yuanxian.talisman.array.TalismanArrayLayout;
import com.example.yuanxian.talisman.array.TalismanArrayMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class TalismanArrayScreen extends AbstractContainerScreen<TalismanArrayMenu> {
    private static final int PAGE_SIZE = 4;
    private static final int JADE = 0xFF86C9AE;
    private static final int LIGHT = 0xFFE6DDC1;
    private static final int QUIET = 0xFFA6B3A9;
    private static final String[] INPUT_NAMES = {"原纸", "红石", "墨囊", "下品灵石", "符纸", "灵墨"};
    private final List<Button> formulas = new ArrayList<>();
    private final List<Button> orders = new ArrayList<>();
    private List<Integer> visible = List.of();
    private Button realmButton, previous, next, run, mode, quality, amount, route, priority;
    private int realm, page, previousSelection = -1, previousFormula = -1;

    TalismanArrayScreen(TalismanArrayMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 292;
        imageHeight = 234;
    }

    @Override protected void init() {
        super.init();
        orders.clear();
        formulas.clear();
        for (int i = 0; i < 5; i++) {
            int order = i;
            orders.add(button(120 + i * 30, 25, 28, 16, Integer.toString(i + 1), () -> send(order)));
        }
        realmButton = button(10, 25, 100, 16, "", () -> selectRealm((realm + 1) % (TalismanRules.REALM_COUNT + 1)));
        for (int i = 0; i < PAGE_SIZE; i++) {
            int row = i;
            formulas.add(button(10, 43 + i * 15, 100, 14, "", () -> {
                int index = page * PAGE_SIZE + row;
                if (index < visible.size()) send(TalismanArrayMenu.RECIPE + visible.get(index));
            }));
        }
        previous = button(10, 104, 19, 14, "‹", () -> page--);
        next = button(91, 104, 19, 14, "›", () -> page++);
        mode = button(120, 43, 76, 16, "", () -> send(TalismanArrayMenu.MODE));
        quality = button(200, 43, 76, 16, "", () -> send(TalismanArrayMenu.QUALITY));
        amount = button(120, 61, 76, 16, "", () -> send(TalismanArrayMenu.AMOUNT));
        route = button(200, 61, 76, 16, "", () -> send(TalismanArrayMenu.ROUTE));
        priority = button(120, 79, 76, 16, "", () -> send(TalismanArrayMenu.PRIORITY));
        run = button(200, 79, 76, 16, "", () -> send(TalismanArrayMenu.RUN));
        previousSelection = -1;
    }

    private Button button(int x, int y, int width, int height, String label, Runnable onPress) {
        return addRenderableWidget(new ArrayButton(leftPos + x, topPos + y, width, height, label, onPress));
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private void selectRealm(int selected) {
        realm = selected;
        page = 0;
        visible = IntStream.range(0, TalismanContent.FORMULA_COUNT)
                .filter(i -> TalismanContent.VARIANTS.get(i).realm() == realm).boxed().toList();
    }

    private void updateButtons() {
        int tier = menu.value(0), selection = menu.value(1), formula = menu.value(2);
        int available = tier == 0 ? 0 : tier == 1 ? 3 : 5;
        boolean started = menu.value(9) != 0;
        boolean edit = selection < available && !started;
        if (selection != previousSelection || formula != previousFormula) {
            previousSelection = selection;
            previousFormula = formula;
            selectRealm(TalismanContent.VARIANTS.get(formula).realm());
            page = Math.max(0, visible.indexOf(formula) / PAGE_SIZE);
        }
        for (int i = 0; i < orders.size(); i++) {
            var button = orders.get(i);
            button.active = i < available;
            label(button, (i == selection ? "◆" : "") + (i + 1));
        }
        label(realmButton, realm == 0 ? "通用符式" : TalismanRules.get().realms().get(realm - 1).label() + "符式");
        previous.active = page > 0;
        next.active = (page + 1) * PAGE_SIZE < visible.size();
        for (int row = 0; row < formulas.size(); row++) {
            var button = formulas.get(row);
            int index = page * PAGE_SIZE + row;
            button.visible = index < visible.size();
            button.active = edit;
            if (!button.visible) continue;
            int recipe = visible.get(index);
            var variant = TalismanContent.VARIANTS.get(recipe);
            String name = Component.translatable("item.yuanxian.talisman_" + variant.form().id()).getString();
            if (variant.form().battle()) name = name.substring(name.indexOf('·') + 1);
            label(button, (recipe == formula ? "◆ " : "") + name);
            button.setTooltip(Tooltip.create(variant.name()));
        }
        int productionMode = menu.value(4);
        label(mode, switch (productionMode) {
            case 1 -> "连续生产";
            case 2 -> "补充库存";
            default -> "按定额生产";
        });
        label(quality, "品质 " + TalismanQuality.name(Math.max(1, menu.value(3))).getString());
        label(amount, (productionMode == 2 ? "目标 " : "定额 ") + menu.value(5));
        label(route, menu.value(7) == 0 ? "通用出口" : "出料路 " + menu.value(7));
        label(priority, "优先级 " + menu.value(8));
        label(run, started ? "暂停工单" : "启动工单");
        mode.active = quality.active = edit;
        amount.active = edit && productionMode != 1;
        route.active = priority.active = edit && tier == 3;
        run.active = selection < available;
        run.setTooltip(Tooltip.create(Component.literal(started ? "已投料的批次会做完" : "以当前玩家的境界和制符资质授权")));
    }

    private static void label(Button button, String value) { button.setMessage(CultivationInkTheme.book(value)); }

    @Override public void render(GuiGraphics graphics, int mx, int my, float delta) {
        updateButtons();
        super.render(graphics, mx, my, delta);
        renderTooltip(graphics, mx, my);
        if (hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.index < INPUT_NAMES.length) {
            graphics.renderTooltip(font, Component.literal(INPUT_NAMES[hoveredSlot.index]), mx, my);
        }
    }

    @Override protected void renderBg(GuiGraphics g, float delta, int mx, int my) {
        panel(g, leftPos, topPos, imageWidth, imageHeight);
        for (var slot : menu.slots) {
            int x = leftPos + slot.x, y = topPos + slot.y;
            g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF62736A);
            g.fill(x, y, x + 16, y + 16, 0xFF1B2629);
        }
        int total = TalismanArrayLayout.settings().ticks();
        for (int i = 0; i < 5; i++) {
            int x = leftPos + 177 + i * 23;
            int ticks = menu.value(11 + i);
            g.fill(x, topPos + 146, x + 16, topPos + 148, 0xFF465857);
            if (ticks > 0) g.fill(x, topPos + 146, x + (total - ticks) * 16 / total, topPos + 148, JADE);
        }
    }

    static void panel(GuiGraphics g, int x, int y, int width, int height) {
        g.fillGradient(x, y, x + width, y + height, 0xFF344349, 0xFF21292D);
        g.renderOutline(x, y, width, height, 0xFFA09170);
        g.renderOutline(x + 3, y + 3, width - 6, height - 6, 0xFF4D6564);
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        int tier = menu.value(0);
        String stage = switch (tier) {
            case 1 -> "三印头";
            case 2 -> "五印头";
            case 3 -> "五印头 · 四路分流";
            default -> "尚未成阵";
        };
        CultivationInkTheme.text(g, font, "拓符阵", 10, 10, 95, LIGHT);
        CultivationInkTheme.text(g, font, stage, 120, 10, 158, tier == 0 ? QUIET : JADE);
        g.drawCenteredString(font, (page + 1) + "/" + Math.max(1, (visible.size() + PAGE_SIZE - 1) / PAGE_SIZE),
                60, 107, QUIET);
        int mode = menu.value(4);
        String status = tier == 0 ? "可用搭建终端查看阵图" : switch (mode) {
            case 0 -> menu.value(9) == 0 && menu.value(6) == 0 ? "等待下达定额" : "待投产 " + menu.value(6) + " 张";
            case 2 -> menu.value(7) == 0 ? "请为工单选择一路出料" : "在该路唯一出口外接箱子或木桶";
            default -> menu.value(9) == 0 ? "工单已暂停" : "持续生产，等待材料及出料";
        };
        CultivationInkTheme.text(g, font, status, 120, 102, 157, QUIET);
        CultivationInkTheme.text(g, font, "原料及预制材料", 15, 116, 135, LIGHT);
        CultivationInkTheme.text(g, font, "印头出料", 176, 116, 111, LIGHT);
        CultivationInkTheme.text(g, font, "物品栏", 15, 160, 55, QUIET);
    }

    static final class ArrayButton extends Button {
        ArrayButton(int x, int y, int w, int h, String label, Runnable action) {
            super(x, y, w, h, CultivationInkTheme.book(label), ignored -> action.run(), DEFAULT_NARRATION);
        }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            g.fill(getX(), getY(), getX() + width, getY() + height, isHoveredOrFocused() && active ? 0xFF50695F : 0xFF293638);
            g.renderOutline(getX(), getY(), width, height, active ? 0xFF677F72 : 0xFF485A59);
            g.drawCenteredString(net.minecraft.client.Minecraft.getInstance().font, getMessage(), getX() + width / 2,
                    getY() + (height - 8) / 2, active ? LIGHT : QUIET);
        }
    }
}
