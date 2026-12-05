package com.example.yuanxian.client.talisman.array;

import static com.example.yuanxian.client.talisman.array.TalismanArrayLook.*;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.talisman.TalismanContent;
import com.example.yuanxian.talisman.TalismanQuality;
import com.example.yuanxian.talisman.TalismanRules;
import com.example.yuanxian.talisman.array.TalismanArrayLayout;
import com.example.yuanxian.talisman.array.TalismanArrayMenu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

final class TalismanArrayScreen extends WorkstationScreen<TalismanArrayMenu> {
    private final com.example.yuanxian.client.machine.ChamberStrip chambers = new com.example.yuanxian.client.machine.ChamberStrip(2, 3);

    private enum Drawer {
        CLOSED,
        FORMS,
        REALMS,
        ORDERS,
        SETTINGS
    }

    private enum Setting {
        MODE("模式", TalismanArrayMenu.MODE),
        QUALITY("品质", TalismanArrayMenu.QUALITY),
        AMOUNT("数量", TalismanArrayMenu.AMOUNT),
        ROUTE("出口", TalismanArrayMenu.ROUTE),
        PRIORITY("优先", TalismanArrayMenu.PRIORITY);
        final String title;
        final int action;

        Setting(String title, int action) {
            this.title = title;
            this.action = action;
        }
    }

    private TalismanArrayLook look = IRON;
    private Drawer drawer = Drawer.CLOSED;
    private final List<ItemStack> icons =
            IntStream.range(0, TalismanContent.FORMULA_COUNT)
                    .mapToObj(i -> TalismanContent.result(i, 1))
                    .toList();
    private final List<List<Integer>> catalogue =
            IntStream.rangeClosed(0, TalismanRules.get().realms().size())
                    .mapToObj(
                            realm ->
                                    IntStream.range(0, TalismanContent.FORMULA_COUNT)
                                            .filter(
                                                    i ->
                                                            TalismanContent.VARIANTS.get(i).realm()
                                                                    == realm)
                                            .boxed()
                                            .toList())
                    .toList();
    private final List<ItemStack> ingredients =
            List.of(
                    Items.PAPER.getDefaultInstance(),
                    Items.REDSTONE.getDefaultInstance(),
                    Items.INK_SAC.getDefaultInstance(),
                    ModItems.LOW_GRADE_SPIRIT_STONE.get().getDefaultInstance(),
                    TalismanContent.PAPER.get().getDefaultInstance(),
                    TalismanContent.INK.get().getDefaultInstance());
    private final List<TalismanArrayButton> forms = new ArrayList<>(),
            realms = new ArrayList<>(),
            orders = new ArrayList<>();
    private final TalismanArrayButton[] settings = new TalismanArrayButton[Setting.values().length];
    private TalismanArrayButton die, lever, gear, ticket, back, realm;
    private int browseRealm;
    private int previewRecipe = -1, previewGrade = -1;
    private ItemStack impression = ItemStack.EMPTY;

    TalismanArrayScreen(TalismanArrayMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 310;
        imageHeight = 239;
    }

    @Override
    protected void init() {
        super.init();
        forms.clear();
        realms.clear();
        orders.clear();
        ticket = part(167, 6, 88, 16, () -> toggle(Drawer.ORDERS), this::ticket);
        gear = part(265, 34, 21, 24, () -> toggle(Drawer.SETTINGS), this::gear);
        die =
                part(
                        135,
                        28,
                        43,
                        55,
                        () -> {
                            browseRealm = TalismanContent.VARIANTS.get(menu.value(2)).realm();
                            open(Drawer.FORMS);
                        },
                        this::die);
        lever = part(235, 33, 25, 50, () -> send(TalismanArrayMenu.RUN), this::lever);
        back =
                part(
                        242,
                        26,
                        17,
                        13,
                        () -> open(drawer == Drawer.REALMS ? Drawer.FORMS : Drawer.CLOSED),
                        (g, x, y, hover) -> {
                            MachineArt.part(g, MachineArt.Part.BACK, x + 2, y, 13, false);
                            if (hover) corner(g, x, y, 17, 13, SEAL);
                        });
        back.describe("返回");
        realm =
                part(
                        135,
                        26,
                        94,
                        13,
                        () -> open(Drawer.REALMS),
                        (g, x, y, h) ->
                                text(
                                        g,
                                        realmName(browseRealm) + "符册 ▾",
                                        x + 2,
                                        y + 2,
                                        90,
                                        h ? SEAL : SHEET_INK));
        int largest = catalogue.stream().mapToInt(List::size).max().orElseThrow();
        for (int i = 0; i < largest; i++) {
            int n = i;
            forms.add(
                    part(
                            133 + 18 * (i % 7),
                            41 + 20 * (i / 7),
                            18,
                            19,
                            () -> {
                                send(TalismanArrayMenu.RECIPE + catalogue.get(browseRealm).get(n));
                                open(Drawer.CLOSED);
                            },
                            (g, x, y, h) -> form(g, x, y, n, h)));
        }
        for (int i = 0; i < catalogue.size(); i++) {
            int n = i;
            realms.add(
                    part(
                            136 + 40 * (i % 3),
                            43 + 20 * (i / 3),
                            38,
                            17,
                            () -> {
                                browseRealm = n;
                                open(Drawer.FORMS);
                            },
                            (g, x, y, h) -> {
                                if (n == browseRealm || h) corner(g, x, y, 38, 17, SEAL);
                                centered(g, realmName(n), x, y + 4, 38, SHEET_INK);
                            }));
        }
        for (int i = 0; i < TalismanArrayMenu.ORDER_COUNT; i++) {
            int n = i;
            orders.add(
                    part(
                            136 + 24 * i,
                            43,
                            22,
                            37,
                            () -> {
                                send(n);
                                open(Drawer.CLOSED);
                            },
                            (g, x, y, h) -> orderSlip(g, x, y, n, h)));
        }
        dial(Setting.MODE, 135, 41, 121);
        dial(Setting.QUALITY, 135, 56, 60);
        dial(Setting.AMOUNT, 198, 56, 58);
        dial(Setting.ROUTE, 135, 71, 60);
        dial(Setting.PRIORITY, 198, 71, 58);
        refresh();
    }

    private TalismanArrayButton part(
            int x, int y, int w, int h, Runnable action, TalismanArrayButton.Painter painter) {
        return addRenderableWidget(
                new TalismanArrayButton(leftPos + x, topPos + y, w, h, action, painter));
    }

    private void dial(Setting setting, int x, int y, int w) {
        settings[setting.ordinal()] =
                part(
                        x,
                        y,
                        w,
                        14,
                        () -> send(setting.action),
                        (g, px, py, h) -> {
                            text(g, setting.title, px, py + 3, 22, 0xFF6D6257);
                            text(g, value(setting), px + 22, py + 3, w - 30, h ? SEAL : SHEET_INK);
                            wheel(g, px + w - 7, py + 2, h);
                        });
    }

    private void open(Drawer target) {
        drawer = target;
        setFocused(null);
        refresh();
    }

    private void toggle(Drawer target) {
        open(drawer == target ? Drawer.CLOSED : target);
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private String realmName(int index) {
        return index == 0 ? "通用" : TalismanRules.get().realms().get(index - 1).label();
    }

    private String formulaName(int recipe) {
        return TalismanContent.VARIANTS.get(recipe).name().getString();
    }

    private String modeName() {
        return switch (menu.value(4)) {
            case 1 -> "连续";
            case 2 -> "补货";
            default -> "定额";
        };
    }

    private String value(Setting setting) {
        return switch (setting) {
            case MODE -> modeName();
            case QUALITY -> TalismanQuality.name(Math.max(1, menu.value(3))).getString();
            case AMOUNT -> Integer.toString(menu.value(5));
            case ROUTE -> menu.value(7) == 0 ? "通用" : Integer.toString(menu.value(7));
            case PRIORITY -> Integer.toString(menu.value(8));
        };
    }

    private void refresh() {
        int recipe = menu.value(2), grade = Math.max(1, menu.value(3));
        if (recipe != previewRecipe || grade != previewGrade) {
            impression = TalismanContent.result(recipe, grade);
            previewRecipe = recipe;
            previewGrade = grade;
        }
        boolean running = menu.value(9) != 0,
                available = menu.value(1) < menu.availableOrders(),
                edit = available && !running;
        ticket.active = available;
        ticket.describe("切换工单 · 工单 " + (menu.value(1) + 1));
        gear.active = available;
        gear.describe(drawer == Drawer.SETTINGS ? "收起工单设置" : "工单设置");
        die.visible = lever.visible = drawer == Drawer.CLOSED;
        die.describe("查看符册 · " + formulaName(recipe), false);
        lever.active = available;
        lever.describe(running ? "暂停工单，已投料的批次会做完" : "启动工单，以当前境界和制符资质授权");
        back.visible = drawer != Drawer.CLOSED;
        realm.visible = drawer == Drawer.FORMS;
        realm.describe("选择符册境界 · " + realmName(browseRealm));
        var list = catalogue.get(browseRealm);
        for (int i = 0; i < forms.size(); i++) {
            var part = forms.get(i);
            part.visible = drawer == Drawer.FORMS && i < list.size();
            part.active = edit;
            if (part.visible) part.describe(formulaName(list.get(i)));
        }
        for (int i = 0; i < realms.size(); i++) {
            var part = realms.get(i);
            part.visible = drawer == Drawer.REALMS;
            if (part.visible) part.describe(realmName(i) + "符式");
        }
        for (int i = 0; i < orders.size(); i++) {
            var part = orders.get(i);
            part.visible = drawer == Drawer.ORDERS && i < menu.availableOrders();
            if (part.visible)
                part.describe(
                        "工单 "
                                + (i + 1)
                                + " · "
                                + formulaName(menu.orderRecipe(i))
                                + " · "
                                + (menu.orderEnabled(i) ? "已启动" : "已暂停"));
        }
        for (Setting s : Setting.values()) {
            var part = settings[s.ordinal()];
            boolean applicable =
                    switch (s) {
                        case AMOUNT -> menu.value(4) != 1;
                        case ROUTE, PRIORITY -> menu.value(0) == 3;
                        default -> true;
                    };
            part.visible = drawer == Drawer.SETTINGS && applicable;
            part.active = edit;
            if (part.visible)
                part.describe(running ? "暂停工单后可调节" + s.title : "调节" + s.title + " · " + value(s));
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        refresh();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE && drawer != Drawer.CLOSED) {
            open(drawer == Drawer.REALMS ? Drawer.FORMS : Drawer.CLOSED);
            return true;
        }
        if (key == GLFW.GLFW_KEY_F6) {
            var finishes = TalismanArrayLook.values();
            look = finishes[(look.ordinal() + 1) % finishes.length];
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private void text(GuiGraphics g, String s, int x, int y, int width, int color) {
        CultivationInkTheme.text(g, font, s, x, y, width, color);
    }

    private void centered(GuiGraphics g, String s, int x, int y, int width, int color) {
        CultivationInkTheme.centered(g, font, s, x, y, width, false, color);
    }

    private void ticket(GuiGraphics g, int x, int y, boolean hover) {
        g.blitSprite(WORK_TICKET, x + 1, y + 1, 86, 15);
        String state = modeName() + (menu.value(4) == 1 ? "" : " " + menu.value(5));
        text(
                g,
                menu.availableOrders() == 0 ? "尚未成阵" : "工单 " + (menu.value(1) + 1) + " · " + state,
                x + 10,
                y + 4,
                73,
                hover ? SEAL : SHEET_INK);
    }

    private void gear(GuiGraphics g, int x, int y, boolean hover) {
        bevel(
                g,
                x,
                y,
                20,
                23,
                drawer == Drawer.SETTINGS ? 0xFF706454 : 0xFF595859,
                0xFFACA496,
                0xFF3C3B3C);
        g.blitSprite(GEAR, x + 1, y + 2, 18, 18);
        if (hover || drawer == Drawer.SETTINGS) g.fill(x + 16, y + 5, x + 18, y + 17, 0xFFE4B880);
    }

    private void die(GuiGraphics g, int x, int y, boolean hover) {
        item(g, impression, x + 8, y + 13, 1.75f);
        if (hover) corner(g, x + 5, y + 10, 33, 34, 0xFFFFE1A1);
    }

    private void lever(GuiGraphics g, int x, int y, boolean hover) {
        boolean running = menu.value(9) != 0;
        g.blitSprite(running ? LEVER_UP : LEVER_DOWN, x + 1, y + 5, 22, 34);
        int lamp = running ? 0xFFE9B551 : 0xFF655C54;
        bevel(g, x + 1, y + 2, 5, 4, lamp, 0xFF8B7E64, 0xFF343439);
        centered(g, running ? "暂停" : "启动", x, y + 41, 25, hover ? look.accent : look.ink);
    }

    private void form(GuiGraphics g, int x, int y, int index, boolean hover) {
        int id = catalogue.get(browseRealm).get(index);
        if (id == menu.value(2) || hover)
            corner(g, x, y, 18, 19, id == menu.value(2) ? SEAL : 0xFFAE9676);
        g.renderFakeItem(icons.get(id), x + 1, y + 1);
    }

    private void orderSlip(GuiGraphics g, int x, int y, int index, boolean hover) {
        boolean selected = index == menu.value(1);
        bevel(g, x + 1, y + 1, 20, 34, selected ? 0xFFEBD0A4 : 0xFFE4DBC6, 0xFFFFF1CF, 0xFFB2A38A);
        tooth(g, x + 7, y, selected);
        g.renderFakeItem(icons.get(menu.orderRecipe(index)), x + 3, y + 6);
        centered(g, Integer.toString(index + 1), x + 1, y + 24, 19, SHEET_INK);
        if (menu.orderEnabled(index)) g.fill(x + 15, y + 26, x + 18, y + 29, SEAL);
        if (hover || selected) corner(g, x, y, 22, 36, SEAL);
    }

    @Override
    protected void renderStation(GuiGraphics g, float delta, int mx, int my) {
        int x = leftPos, y = topPos;
        g.blitSprite(look.chassis, x, y, 310, 149);
        chambers.refresh(menu.controllerPos());
        chambers.render(g, x + 6, y + 26, mx, my);
        if (drawer != Drawer.CLOSED) {
            TalismanArrayPaper.sheet(g, x + 130, y + 25, 130, 65);
            if (drawer == Drawer.FORMS) {
                g.fill(x + 133, y + 39, x + 257, y + 40, 0xFFC3B6A0);
            } else if (drawer == Drawer.ORDERS) {
                g.fill(x + 135, y + 44, x + 255, y + 46, 0xFF8D7760);
            }
        } else {
            g.blitSprite(DIE_BED, x + 135, y + 28, 44, 55);
            if (statusText().isEmpty()) {
                bevel(g, x + 154, y + 83, 5, 18, 0xFFA9957D, 0xFFC9BAA5, 0xFF675D55);
                bevel(g, x + 151, y + 98, 11, 4, 0xFF9B8B77, 0xFFC6B7A0, 0xFF605850);
            }
        }
        for (var slot : stationSlots) {
            int sx = x + slot.x, sy = y + slot.y, lane = slot.index - TalismanArrayMenu.INPUT_COUNT;
            if (lane >= 0) {
                if (lane >= menu.availableOrders() && !slot.hasItem()) {
                    bevel(g, sx, sy + 4, 16, 7, look.pocket, 0xFF77736E, 0xFF494647);
                    continue;
                }
                head(g, sx, sy, lane);
            }
            bevel(g, sx - 1, sy - 1, 18, 18, look.pocket, 0xFF595553, 0xFFD1C6AF);
            if (lane < 0 && !slot.hasItem())
                ingredientHint(
                        g,
                        slot,
                        ingredients.get(slot.index),
                        0x5F000000 | (look.pocket & 0x00FFFFFF));
        }
    }

    private void head(GuiGraphics g, int sx, int sy, int lane) {
        int duration = TalismanArrayLayout.settings().ticks(), remaining = menu.laneTicks(lane);
        int filled = remaining <= 0 ? 0 : Math.clamp(10 * (duration - remaining) / duration, 0, 10);
        g.blitSprite(PRESS_GUIDE, sx + 3, sy - 17, 10, 13);
        if (remaining > 0) g.fill(sx + 7, sy - 15, sx + 9, sy - 14 + filled, 0xFFF5BD65);
        int end = sy - 11 + filled / 2;
        g.blitSprite(PRESS_HEAD, sx, end, 16, 6);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        text(g, "拓符阵", 55, 10, 76, look.ink);
        text(g, "原料", 55, 29, 46, look.muted);
        text(g, "符材", 105, 29, 26, look.muted);
        text(g, "出符", 50, 121, 28, look.muted);
        if (drawer == Drawer.CLOSED) {
            int id = menu.value(2);
            String full = formulaName(id);
            String name = full.substring(full.indexOf('·') + 1);
            g.drawString(
                    font, CultivationInkTheme.fit(font, name, 53, true), 182, 43, look.ink, false);
            text(
                    g,
                    realmName(TalismanContent.VARIANTS.get(id).realm())
                            + "·"
                            + value(Setting.QUALITY),
                    182,
                    63,
                    53,
                    look.muted);
        } else if (drawer != Drawer.FORMS) {
            String heading =
                    switch (drawer) {
                        case REALMS -> "选择境界";
                        case ORDERS -> "工单";
                        default -> "工单设置";
                    };
            text(g, heading, 136, 28, 100, SHEET_INK);
        }
        String status = statusText();
        if (!status.isEmpty()) text(g, status, 55, 91, 204, look.ink);
    }

    private String statusText() {
        if (menu.value(0) == 0) return "可用搭建终端查看阵图";
        return switch (menu.value(4)) {
            case 0 -> menu.value(6) > 0 ? "待投产 " + menu.value(6) + " 张" : "";
            case 2 ->
                    menu.value(7) == 0 ? "请选择补货出口" : menu.hasStockTarget() ? "" : "在该路唯一出口外接箱子或木桶";
            default -> "";
        };
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (chambers.click(leftPos + 6, topPos + 26, x, y, button, this::send)) return true;
        return super.mouseClicked(x, y, button);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        renderTooltip(g, mx, my);
        chambers.tooltip(g, leftPos + 6, topPos + 26, mx, my);
        if (hoveredSlot != null
                && !hoveredSlot.hasItem()
                && hoveredSlot.index < ingredients.size()) {
            g.renderTooltip(font, ingredients.get(hoveredSlot.index).getHoverName(), mx, my);
        } else if (die.visible && die.isMouseOver(mx, my)) {
            var lines = new ArrayList<>(getTooltipFromContainerItem(impression));
            lines.add(Component.literal("点击更换符模").withStyle(net.minecraft.ChatFormatting.GRAY));
            g.renderTooltip(font, lines, Optional.empty(), mx, my);
        } else {
            for (int i = 0; i < menu.availableOrders(); i++) {
                var slot = stationSlots.get(TalismanArrayMenu.INPUT_COUNT + i);
                if (!isHovering(slot.x - 1, slot.y - 17, 18, 16, mx, my)) continue;
                int ticks = menu.laneTicks(i), duration = TalismanArrayLayout.settings().ticks();
                String state =
                        ticks > 0
                                ? "拓印 " + (100 * (duration - ticks) / duration) + "%"
                                : slot.hasItem() ? "成符待取" : "待机";
                g.renderTooltip(font, Component.literal("印头 " + (i + 1) + " · " + state), mx, my);
                break;
            }
        }
    }
}
