package com.example.yuanxian.client.talisman.array;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.talisman.array.TalismanArrayButton.Kind;
import com.example.yuanxian.client.talisman.array.TalismanArrayLook.Box;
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

import static com.example.yuanxian.client.talisman.array.TalismanArrayPaper.*;

final class TalismanArrayScreen extends WorkstationScreen<TalismanArrayMenu> {
    private static final int PAGE_SIZE = 5;
    private TalismanArrayLook look = TalismanArrayLook.PAPER;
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
        realmButton = button(Kind.REALM, look.realm, "", () -> {
            selectRealm((realm + 1) % (TalismanRules.get().realms().size() + 1));
            refresh();
        });
        for (int i = 0; i < PAGE_SIZE; i++) {
            int column = i;
            formulas.add(button(Kind.FORMULA, look.formula(i), "", () -> {
                int index = page * PAGE_SIZE + column;
                if (index < filtered.size()) send(TalismanArrayMenu.RECIPE + filtered.get(index));
            }));
        }
        previous = button(Kind.PAGE, look.page(false), "‹", () -> changePage(-1));
        next = button(Kind.PAGE, look.page(true), "›", () -> changePage(1));
        for (int i = 0; i < TalismanArrayMenu.ORDER_COUNT; i++) {
            int order = i;
            orders.add(button(Kind.ORDER, new Box(197 + 22 * i, 5, 18, 15), Integer.toString(i + 1), () -> send(order)));
        }
        quality = button(Kind.SETTING, look.quality, "", () -> send(TalismanArrayMenu.QUALITY));
        run = button(Kind.START, look.start, "", () -> send(TalismanArrayMenu.RUN));
        mode = button(Kind.SETTING, look.mode, "", () -> send(TalismanArrayMenu.MODE));
        amount = button(Kind.SETTING, look.amount, "", () -> send(TalismanArrayMenu.AMOUNT));
        route = button(Kind.SETTING, look.route, "", () -> send(TalismanArrayMenu.ROUTE));
        priority = button(Kind.SETTING, look.priority, "", () -> send(TalismanArrayMenu.PRIORITY));
        lastOrder = lastFormula = lastQuality = -1;
        refresh();
    }

    private TalismanArrayButton button(Kind kind, Box box, String name, Runnable action) {
        var b = new TalismanArrayButton(kind, leftPos + box.x(), topPos + box.y(), box.w(), box.h(), name, action);
        b.look = look;
        return addRenderableWidget(b);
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
        int px = x + look.hero.x(), py = y + look.hero.y();
        if (look == TalismanArrayLook.PAPER) {
            sheet(g, x, y, imageWidth, workHeight());
            g.fill(x + 7, y + 23, x + 303, y + 24, RULE);
            g.fill(x + 7, y + 50, x + 303, y + 51, RULE);
            g.fill(x + 129, y + 57, x + 130, y + 93, RULE);
            g.fill(x + 4, y + 109, x + 306, y + 145, 0xFFE8E1D7);
            g.fill(x + 4, y + 109, x + 306, y + 110, RULE);

            // Registration corners frame the active impression without obscuring the item silhouette.
            g.fill(px, py, px + 8, py + 1, COPPER);
            g.fill(px, py, px + 1, py + 8, COPPER);
            g.fill(px + look.hero.w() - 8, py + look.hero.w() - 1, px + look.hero.w(), py + look.hero.w(), COPPER);
            g.fill(px + look.hero.w() - 1, py + look.hero.w() - 8, px + look.hero.w(), py + look.hero.w(), COPPER);
        } else if (look == TalismanArrayLook.WORKBENCH) {
            TalismanArrayLook.nativeSurface(g,x,y,imageWidth,workHeight());
        } else {
            TalismanArrayLook.pressSurface(g,x,y,imageWidth,workHeight());
        }
        g.pose().pushPose();
        g.pose().translate(px + 2, py + 2, 0);
        g.pose().scale(2.25f, 2.25f, 1);
        g.renderFakeItem(preview, 0, 0);
        g.pose().popPose();

        int duration = TalismanArrayLayout.settings().ticks();
        for (var slot : stationSlots) {
            int sx = x + slot.x, sy = y + slot.y;
            int lane = slot.index - TalismanArrayMenu.INPUT_COUNT;
            boolean output = lane >= 0;
            if (look == TalismanArrayLook.WORKBENCH) {
                TalismanArrayLook.vanillaSlot(g,sx-1,sy-1,18,18);
            } else if (look == TalismanArrayLook.PRESS) {
                g.fill(sx-1,sy-1,sx+17,sy+17,output ? 0xFFBA905B : 0xFF846847);
                g.fill(sx,sy,sx+16,sy+16,0xFF362A24);
            } else {
                g.fill(sx - 1, sy - 1, sx + 17, sy + 17, output ? 0xFFA07552 : 0xFFAC9F90);
                g.fill(sx, sy, sx + 16, sy + 16, output ? 0xFFE4D1AF : 0xFFD1C7B9);
            }
            if (!output && !slot.hasItem()) {
                ingredientHint(g, slot, inputIcons.get(slot.index), look == TalismanArrayLook.PRESS ? 0x54362A24 : look == TalismanArrayLook.WORKBENCH ? 0x7D8B8B8B : 0x8FD1C7B9);
            }
            if (output && lane < menu.availableOrders()) {
                int ticks = menu.laneTicks(lane);
                g.fill(sx, sy + 18, sx + 16, sy + 20, look == TalismanArrayLook.PRESS ? 0xFF75583B : look == TalismanArrayLook.WORKBENCH ? 0xFF858585 : 0xFFC3B3A1);
                if (ticks > 0) g.fill(sx, sy + 18, sx + 16 * (duration - ticks) / duration, sy + 20, look == TalismanArrayLook.PRESS ? 0xFFF2C78A : look == TalismanArrayLook.WORKBENCH ? 0xFFFFFFFF : SEAL);
            }
        }
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, CultivationInkTheme.brush("拓符阵"), look.titleX, 8, look.ink, false);
        CultivationInkTheme.text(g, font, menu.availableOrders() == 0 ? "尚未成阵" : "工单", 155, 8, 40, look.muted);
        if (pages() > 1)
            CultivationInkTheme.centered(g, font, (page + 1) + "/" + pages(), look == TalismanArrayLook.WORKBENCH ? 31 : 274, look == TalismanArrayLook.WORKBENCH ? 84 : 33, look == TalismanArrayLook.WORKBENCH ? 24 : 21, false, look.muted);
        String name = TalismanContent.VARIANTS.get(menu.value(2)).name().getString();
        if (look == TalismanArrayLook.PRESS)
            name = name.substring(name.indexOf('·') + 1);
        g.drawString(font, CultivationInkTheme.fit(font, name, look.name.w(), true), look.name.x(), look.name.y(), look.ink, false);
        String status = statusText();
        if (!status.isEmpty()) CultivationInkTheme.text(g, font, status, look == TalismanArrayLook.WORKBENCH ? 92 : 10, 98, look == TalismanArrayLook.WORKBENCH ? 209 : 290,
                look == TalismanArrayLook.PAPER && (menu.value(4) == 2 || menu.value(0) == 0) ? SEAL : look.muted);
        CultivationInkTheme.text(g, font, "原料", 12, 112, 76, look.muted);
        CultivationInkTheme.text(g, font, "符材", 116, 112, 43, look.muted);
        CultivationInkTheme.text(g, font, "出符", 189, 112, 100, look.ink);
        CultivationInkTheme.centered(g, font, "→", 92, 127, 19, false, look.muted);
        CultivationInkTheme.centered(g, font, "→", 164, 127, 19, false, look.muted);
    }

    @Override public boolean keyPressed(int code, int scan, int modifiers) {
        if (code == org.lwjgl.glfw.GLFW.GLFW_KEY_F6) {
            var choices = TalismanArrayLook.values();
            look = choices[(look.ordinal() + 1) % choices.length];
            rebuildWidgets();
            return true;
        }
        return super.keyPressed(code, scan, modifiers);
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
        } else if (isHovering(look.hero.x(), look.hero.y(), look.hero.w(), look.hero.h(), mx, my)) {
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
