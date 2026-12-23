package com.example.yuanxian.client.industry;

import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.forging.ForgingQualityDisplay;
import com.example.yuanxian.industry.CommissionMenu;
import com.example.yuanxian.industry.CommissionMenu.Command;
import com.example.yuanxian.industry.CommissionMenu.Field;
import com.example.yuanxian.industry.IndustrialRecipe;
import com.example.yuanxian.industry.IndustryRules;
import com.example.yuanxian.industry.WorkshopFreight;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

public final class CommissionScreen extends WorkstationScreen<CommissionMenu> {
    private enum Tab { ORDER, INSTALL, FREIGHT }
    private final List<IndustrialRecipe> book = IndustryRules.recipes();
    private final List<Integer> visible = new ArrayList<>();
    private final List<MachineControl> rows = new ArrayList<>();
    private final List<MachineControl> actions = new ArrayList<>();
    private final List<MachineControl> tabs = new ArrayList<>();
    private MachineControl previous, next;
    private EditBox search;
    private Tab tab = Tab.ORDER;
    private int page, limit = -2;
    private int confirmed = -1;

    public CommissionScreen(CommissionMenu menu, Inventory player, Component title) {
        super(menu, player, title);
        imageWidth = 316;
        imageHeight = 241;
    }

    private int get(Field field) { return menu.value(field); }
    private boolean flag(Field field) { return menu.flag(field); }
    private void send(int code) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, code);
    }

    private void selectTab(Tab nextTab) {
        tab = nextTab;
        confirmed = -1;
        search.setFocused(false);
    }

    private MachineControl button(int x, int y, int w, Part part, String title, Runnable action) {
        return control(part, x, y, w, 17, Component.literal(title), b -> action.run());
    }

    @Override protected void init() {
        super.init();
        String query = search == null ? "" : search.getValue();
        tabs.clear();
        tabs.add(button(128, 4, 59, Part.HAMMER, "委托", () -> selectTab(Tab.ORDER)));
        tabs.add(button(189, 4, 59, Part.GEAR, "包建", () -> selectTab(Tab.INSTALL)));
        tabs.add(button(250, 4, 59, Part.SHUTTLE, "货运", () -> selectTab(Tab.FREIGHT)));
        search = new EditBox(font, leftPos + 10, topPos + 27, 114, 14, Component.literal("筛选配方"));
        search.setHint(Component.literal("物品或工位"));
        search.setMaxLength(36);
        search.setValue(query);
        search.setResponder(s -> filter());
        addRenderableWidget(search);
        rows.clear();
        for (int i = 0; i < 4; i++) {
            int row = i;
            rows.add(addRenderableWidget(new MachineControl(leftPos + 8, topPos + 44 + i * 19, 119, 18,
                    Part.SLIP, Component.empty(), b -> send(CommissionMenu.SELECT + index(row)),
                    () -> index(row) == get(Field.RECIPE)).item(() -> icon(index(row)))));
        }
        previous = button(8, 124, 19, Part.LEFT, "上一页", () -> page--);
        next = button(107, 124, 19, Part.RIGHT, "下一页", () -> page++);
        actions.clear();
        for (int i = 0; i < 8; i++) {
            int index = i;
            var part = switch (i) {
                case 0 -> Part.SLIP;
                case 1 -> Part.BOOK;
                case 2 -> Part.ANVIL;
                case 3 -> Part.MARK;
                case 4 -> Part.SEAL;
                case 5 -> Part.COIL;
                case 6 -> Part.GEAR;
                default -> Part.BACK;
            };
            actions.add(button(i < 4 ? 5 : 250, 154 + i % 4 * 20, 61, part, "", () -> activate(index)));
        }
        filter();
    }

    private ItemStack icon(int index) {
        return index < 0 || index >= book.size() ? ItemStack.EMPTY : IndustryRules.stack(book.get(index).product(), 1);
    }
    private String name(int i) { return icon(i).getHoverName().getString(); }
    private int index(int row) {
        int i = page * rows.size() + row;
        return i < 0 || i >= visible.size() ? -1 : visible.get(i);
    }
    private int pages() { return Math.max(1, Math.ceilDiv(visible.size(), rows.size())); }

    private void filter() {
        page = 0;
        limit = get(Field.LIMIT);
        visible.clear();
        String query = search.getValue().strip();
        for (int i = 0; i < book.size(); i++) {
            var step = book.get(i);
            if (step.realm() > limit || !CommissionMenu.offered(step)) continue;
            if (query.isEmpty() || (name(i) + step.variant() + IndustryRules.stationName(step.station())).contains(query))
                visible.add(i);
        }
        if (query.isEmpty()) page = Math.max(0, visible.indexOf(get(Field.RECIPE))) / rows.size();
    }

    private final int[] codes = new int[8];
    private final boolean[] confirm = new boolean[8];

    private void activate(int index) {
        int code = codes[index];
        if (confirm[index] && confirmed != code) {
            confirmed = code;
            return;
        }
        confirmed = -1;
        send(code);
    }

    private void option(int i, String text, int code, boolean enabled, boolean verify, String hint) {
        var button = actions.get(i);
        button.visible = true;
        button.active = enabled;
        codes[i] = code;
        confirm[i] = verify;
        boolean armed = verify && confirmed == code;
        button.setMessage(Component.literal(armed ? "确认" : text));
        button.setTooltip(Tooltip.create(Component.literal(hint)));
    }
    private void toggle(int i, String text, int code, String hint) { option(i, text, code, true, false, hint); }
    private void transaction(int i, String text, Command command, boolean enabled, String hint) {
        boolean verify = command == Command.BUY || command == Command.FINANCE || command == Command.EXIT
                || command == Command.PAYOFF || command == Command.SUBMIT && flag(Field.CONTRIBUTE);
        option(i, text, menu.action(command), enabled, verify, hint);
    }

    private String supplies() {
        var text = new StringBuilder("按背包现货扣除原料和中间品，优先使用已加工的材料。");
        for (int i = 0; i < get(Field.SUPPLIED); i++) {
            var item = menu.supplied(i);
            text.append("\n").append(item.getHoverName().getString()).append(" ×").append(item.getCount());
        }
        return text.toString();
    }

    private void orderActions() {
        if (flag(Field.PENDING)) {
            if (flag(Field.CANCEL)) transaction(0, "撤单", Command.CANCEL, true, "开工前退还全部材料和灵石");
            transaction(4, "取货", Command.CLAIM, !flag(Field.TIMER), "领取成品、余料和空容器");
            return;
        }
        toggle(0, flag(Field.CONTRIBUTE) ? "自备料" : "包料", CommissionMenu.MATERIALS,
                flag(Field.CONTRIBUTE) ? supplies() : "使用工坊库存。点击改用背包中的原料和中间品。");
        if (menu.selected().equipment()) {
            toggle(1, ForgingQualityDisplay.name(Math.max(1, get(Field.QUALITY))).getString(), CommissionMenu.QUALITY, "切换交货品质");
            toggle(2, flag(Field.SUIT) ? "整套甲" : "单件", CommissionMenu.SUIT, "切换单件和同材质的四件防具");
        } else {
            toggle(1, "加一炉", CommissionMenu.MORE, "增加一批，最多十六批");
            toggle(2, "减一炉", CommissionMenu.LESS, "减少一批");
        }
        if (flag(Field.OWNED) && !flag(Field.MOVING))
            toggle(3, flag(Field.MANAGED) ? "托管" : "代工", CommissionMenu.MANAGED, "切换店家代工和自己的托管产线");
        transaction(4, "下单", Command.SUBMIT, flag(Field.ELIGIBLE) && !flag(Field.MISSING),
                "支付 " + get(Field.TOTAL) + " 下品灵石" + (flag(Field.CONTRIBUTE) ? "\n" + supplies() : ""));
        if (flag(Field.OWNED)) toggle(5, "原工单", CommissionMenu.INSTALLED, "选中签约时的产品");
        transaction(7, "采购地", Command.SUPPLIER, true, "指定本店为四阶傀儡的供货商。再去设备处设置限价和预算。");
    }

    private void installActions() {
        if (flag(Field.OWNED)) {
            if (flag(Field.DEBT)) {
                transaction(4, "付清", Command.PAYOFF, !flag(Field.PENDING), "付清剩余设备款");
                transaction(7, "退场", Command.EXIT, !flag(Field.PENDING), "退回自带设备，已交成品和首付不退，不再追收尾款。");
            } else {
                transaction(4, flag(Field.MOVING) ? "补图" : "迁建", Command.MOVE, !flag(Field.PENDING),
                        "暂停托管，凭图纸在洞府验地和搭建。凭据遗失可补领，整线只能迁建一次。");
                if (flag(Field.MOVING)) transaction(5, "留城", Command.RESUME, true, "恢复托管，暂停迁建");
            }
            toggle(0, "原工单", CommissionMenu.INSTALLED, "选中签约时的产品");
            return;
        }
        toggle(0, flag(Field.SEGMENT) ? "单工序" : "整线", CommissionMenu.SEGMENT, "选择最后一道工序或从原料起的整线");
        toggle(1, flag(Field.CONTRIBUTE) ? "自带" : "全购", CommissionMenu.MATERIALS, "用背包内的空设备抵扣对应设备款");
        transaction(2, "绘图", Command.DRAW, true, "写入一张空白工坊图纸，自备方块搭建");
        transaction(4, "买断", Command.BUY, !flag(Field.PENDING), "付清后先在州城托管，也可以迁回洞府");
        if (flag(Field.DEPOSIT))
            transaction(5, "抵款", Command.FINANCE, !flag(Field.PENDING), "按出货量抵设备款，最后一批只收所需件数。");
    }

    private void freightActions() {
        int load = get(Field.LOAD);
        if (!flag(Field.ACCEPTED)) {
            toggle(0, "换货物", CommissionMenu.FREIGHT, "切换本地药箱、封运药材和冷鲜货物");
            toggle(1, "换州", CommissionMenu.DESTINATION, "切换货运目的地和采购地");
            transaction(4, "接单", Command.ACCEPT, flag(Field.OPEN), "预留一份订单，接单时锁定货款");
        } else {
            transaction(4, load < 0 ? "交货" : "领款", Command.HAND_IN, load <= 0, "从背包交一箱货，装车后领取灵石和采购额度");
            if (load > IndustryRules.config().rushTicks() / 20)
                transaction(5, "加急", Command.RUSH, true, "消耗一张商路加急，缩短装车等待");
        }
        transaction(7, "采购", Command.PURCHASE, flag(Field.TOKENS), "使用一次异地采购额度，按当地价格付款");
    }

    @Override public void render(GuiGraphics g, int x, int y, float tick) {
        if (limit != get(Field.LIMIT)) filter();
        if (flag(Field.HERBALIST)) tab = Tab.FREIGHT;
        boolean browse = tab == Tab.ORDER && !flag(Field.PENDING) || tab == Tab.INSTALL && !flag(Field.OWNED);
        for (int i = 0; i < tabs.size(); i++) {
            tabs.get(i).visible = !flag(Field.HERBALIST);
            tabs.get(i).active = i != tab.ordinal();
        }
        search.visible = previous.visible = next.visible = browse;
        page = Math.clamp(page, 0, pages() - 1);
        previous.active = page > 0;
        next.active = page + 1 < pages();
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            int index = index(i);
            row.visible = browse && index >= 0;
            if (row.visible) row.setMessage(Component.literal(name(index) + " " + book.get(index).variant()));
        }
        for (var action : actions) action.visible = false;
        switch (tab) {
            case ORDER -> orderActions();
            case INSTALL -> installActions();
            case FREIGHT -> freightActions();
        }
        super.render(g, x, y, tick);
        renderTooltip(g, x, y);
    }

    @Override protected void renderStation(GuiGraphics g, float delta, int x, int y) {
        casing(g, MachineArt.Face.BRONZE);
        workSide(g, false, 237, MachineArt.EDGE, 0xffd9c8ab);
        workSide(g, true, 237, MachineArt.EDGE, 0xffd9c8ab);
    }

    private void line(GuiGraphics g, int row, String text) {
        int start = search.visible ? 136 : 15;
        g.drawString(font, font.plainSubstrByWidth(text, imageWidth - start - 8), start, 31 + 14 * row,
                row == 0 || row == 6 ? MachineArt.INK : MachineArt.MUTED, false);
    }

    @Override protected void renderLabels(GuiGraphics g, int x, int y) {
        g.drawString(font, font.plainSubstrByWidth(title.getString(), 116), 9, 9, MachineArt.INK, false);
        if (search.visible) {
            g.drawString(font, (page + 1) + " / " + pages(), 49, 129, MachineArt.INK, false);
            if (visible.isEmpty()) g.drawString(font, "没有可选配方", 22, 64, MachineArt.MUTED, false);
        }
        switch (tab) {
            case ORDER -> orderLabels(g);
            case INSTALL -> installLabels(g);
            case FREIGHT -> freightLabels(g);
        }
    }

    private void orderLabels(GuiGraphics g) {
        if (flag(Field.PENDING)) {
            line(g, 0, name(get(Field.PENDING) - 1) + (flag(Field.ORDER_SUIT) ? " · 防具全套" : " ×" + get(Field.COUNT)));
            line(g, 2, flag(Field.TIMER) ? "预计 " + get(Field.TIMER) + " 秒后取货" : "可以取货");
            if (flag(Field.WITHHELD)) line(g, 4, "其中 " + get(Field.WITHHELD) + " 件抵设备款");
            return;
        }
        int count = flag(Field.SUIT) ? 4 : get(Field.BATCHES) * menu.selected().count();
        line(g, 0, name(get(Field.RECIPE)) + (flag(Field.SUIT) ? " · 全套甲" : " ×" + count));
        line(g, 1, "材料 " + get(Field.MATERIALS) + "　供能 " + get(Field.POWER));
        line(g, 2, (flag(Field.MANAGED) ? "看管 " : "工钱 ") + get(Field.LABOR) + "　装配 " + get(Field.FINISH));
        line(g, 3, "预计 " + get(Field.DURATION) + " 秒");
        if (flag(Field.DISCOUNT)) line(g, 4, "取货后可抵安装费 " + get(Field.DISCOUNT));
        if (flag(Field.CONTRIBUTE)) line(g, 5, "自备 " + get(Field.SUPPLIED) + " 种材料");
        line(g, 6, "应付 " + get(Field.TOTAL) + " 下品灵石");
        if (flag(Field.MISSING)) line(g, 7, "缺货：" + itemName(Field.MISSING));
        else if (!flag(Field.ELIGIBLE)) line(g, 7, flag(Field.MANAGED) ? "托管产线缺工位" : "境界或工坊等级不足");
    }

    private void installLabels(GuiGraphics g) {
        if (flag(Field.OWNED)) {
            line(g, 0, "已购产线　" + name(get(Field.OWNED) - 1));
            line(g, 2, flag(Field.MOVING) ? "已暂停托管，持图纸右键地面预览。" : "州城托管中，在委托页选择托管生产。");
            if (flag(Field.DEBT)) {
                line(g, 4, "还需偿还 " + get(Field.DEBT) + " 下品灵石");
                line(g, 5, "每 " + IndustryRules.config().deliveryShare() + " 件交一件，每件抵 " + get(Field.UNIT));
            }
            if (flag(Field.PENDING)) line(g, 7, "请先领完当前工单");
            return;
        }
        line(g, 0, name(get(Field.RECIPE)) + " · " + (flag(Field.SEGMENT) ? "单工序" : "整线"));
        line(g, 1, "设备 " + get(Field.HARDWARE) + "　自带抵 " + get(Field.ALLOWANCE));
        line(g, 2, "安装 " + get(Field.FEE) + "　工钱抵 " + get(Field.OFFSET));
        line(g, 3, "买断 " + get(Field.PURCHASE) + " 下品灵石");
        if (flag(Field.DEPOSIT)) {
            line(g, 5, "分期首付 " + get(Field.DEPOSIT));
            line(g, 6, "每 " + IndustryRules.config().deliveryShare() + " 件交一件，抵 " + get(Field.REPAY));
        }
        if (flag(Field.PENDING)) line(g, 7, "请先领取当前委托");
    }

    private String itemName(Field field) { return BuiltInRegistries.ITEM.byId(get(field)).getDescription().getString(); }

    private void freightLabels(GuiGraphics g) {
        int kind = get(Field.FREIGHT_KIND);
        String town = switch (get(Field.DESTINATION)) { case 0 -> "东海"; case 1 -> "西漠"; default -> "南疆"; };
        String product = IndustryRules.stack(WorkshopFreight.GOODS.get(kind), 1).getHoverName().getString();
        line(g, 0, (kind == 0 ? "本地" : "运往" + town) + "　" + product + " ×1");
        line(g, 1, "货款 " + get(Field.PRICE) + " 下品灵石");
        if (get(Field.LOAD) < 0) line(g, 2, (flag(Field.ACCEPTED) ? "还剩 " : "期限 ") + get(Field.DAYS) + " 日");
        else line(g, 2, flag(Field.LOAD) ? "装车还需 " + get(Field.LOAD) + " 秒" : "货物已发出，可以领款");
        if (!flag(Field.ACCEPTED)) line(g, 3, "本轮余单 " + get(Field.OPEN) + " 箱");
        line(g, 5, town + "采购额度 " + get(Field.TOKENS) + " 次");
        line(g, 6, itemName(Field.SPECIALTY) + " ×" + get(Field.QUANTITY) + "　" + get(Field.SPECIALTY_COST) + " 下品灵石");
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (search.visible && x < leftPos + 130 && y < topPos + 145 && dy != 0) {
            page = Math.clamp(page + (dy < 0 ? 1 : -1), 0, pages() - 1);
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (search.visible && search.isFocused() && key != GLFW.GLFW_KEY_ESCAPE && key != GLFW.GLFW_KEY_TAB)
            return search.keyPressed(key, scan, mods);
        return super.keyPressed(key, scan, mods);
    }
}
