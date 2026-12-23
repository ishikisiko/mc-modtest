package com.example.yuanxian.client.industry;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.forging.ForgingIngredients;
import com.example.yuanxian.industry.IndustrialRecipe;
import com.example.yuanxian.industry.IndustryContent;
import com.example.yuanxian.industry.IndustryRules;
import com.example.yuanxian.industry.LinePlanner;
import com.example.yuanxian.industry.MachineMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class MachineScreen extends WorkstationScreen<MachineMenu> {
    private final List<IndustrialRecipe> book = IndustryRules.recipes();
    private final List<Integer> filtered = new ArrayList<>();
    private final List<MachineControl> rows = new ArrayList<>();
    private EditBox search, cap, budget;
    private MachineControl broker, accept, stop;
    private boolean buying;
    private MachineControl mode, previous, next, design, submit, pause, route, keep, suit, detach, lowDown, lowUp;
    private int page, materialPage;
    private static final int MATERIAL_ROWS = 8;
    private boolean queue, local;
    private String currentStation = "";

    public MachineScreen(MachineMenu menu, Inventory player, Component title) {
        super(menu, player, title);
        imageWidth = 316;
        imageHeight = 241;
    }

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(IndustryContent.MENU.get(), MachineScreen::new);
        event.register(IndustryContent.COMMISSION.get(), CommissionScreen::new);
    }

    private void send(int code) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, code);
    }

    private MachineControl button(Part part, int x, int y, int width, String label, Runnable action) {
        return control(part, x, y, width, 17, Component.literal(label), b -> action.run());
    }

    @Override protected void init() {
        super.init();
        String query = search == null ? "" : search.getValue();
        search = new EditBox(font, leftPos+10, topPos+26, 116, 14, Component.literal("搜索物品"));
        search.setHint(Component.literal("物品或工位"));
        search.setMaxLength(36);
        search.setValue(query);
        search.setResponder(s -> filter());
        addRenderableWidget(search);
        rows.clear();
        for (int i = 0; i < 4; i++) {
            int row = i;
            rows.add(addRenderableWidget(new MachineControl(leftPos+9, topPos+42+i*18, 118, 17, Part.SLIP,
                    Component.empty(), b -> choose(row), () -> !queue && index(row) == menu.selectedIndex())
                    .item(() -> icon(index(row)))));
        }
        broker = button(Part.SHUTTLE, 53, 5, 19, "原料采购", () -> {
            buying = !buying;
            if (buying) {
                cap.setValue(menu.value(24) > 0 ? String.valueOf(menu.value(24)) : "");
                budget.setValue(menu.budget() > 0 ? String.valueOf(menu.budget()) : "");
            }
            filter();
        });
        cap = priceBox("单件限价", 29, 999);
        budget = priceBox("总预算", 51, MachineMenu.MAX_BUDGET);
        accept = button(Part.SEAL, 7, 97, 64, "授权", () -> send(MachineMenu.purchase(number(cap), number(budget))));
        accept.setTooltip(Tooltip.create(Component.literal("只补缺少的原料。本人在线时从背包或灵石袋扣款，含代购费。再次授权会重设剩余预算。")));
        stop = button(Part.BACK, 74, 97, 54, "停止", () -> send(MachineMenu.STOP));
        mode = button(Part.GEAR, 77, 5, 54, "整线", () -> {
            buying = false;
            if (queue) queue = false;
            else local = !local;
            filter();
        });
        previous = button(Part.LEFT, 8, 114, 18, "上一页", () -> page = Math.max(0, page-1));
        next = button(Part.RIGHT, 108, 114, 18, "下一页", () -> page++);
        button(Part.BOOK, 6, 153, 59, "工单", () -> { buying = false; queue = !queue; filter(); });
        route = button(Part.COIL, 6, 173, 59, "", () -> send(MachineMenu.ROUTE));
        keep = button(Part.MARK, 6, 193, 59, "", () -> send(menu.value(20)>0 ? MachineMenu.CLEAR_FLOOR : MachineMenu.FLOOR));
        pause = button(Part.LEVER, 6, 213, 59, "", () -> send(MachineMenu.PAUSE));
        button(Part.LEFT, 250, 153, 16, "减少", () -> adjust(false, -1));
        button(Part.RIGHT, 295, 153, 16, "增加", () -> adjust(false, 1));
        lowDown = button(Part.LEFT, 250, 173, 16, "降低补货线", () -> adjust(true, -1));
        lowUp = button(Part.RIGHT, 295, 173, 16, "提高补货线", () -> adjust(true, 1));
        submit = button(Part.CRUCIBLE, 250, 193, 61, "下单", () -> send(MachineMenu.ADD));
        design = button(Part.BOOK, 250, 213, 61, "绘图", () -> send(MachineMenu.DESIGN));
        design.setTooltip(Tooltip.create(Component.literal("用背包中的空白工坊图纸，按当前配方和路线画出产线。")));
        suit = button(Part.SEAL, 250, 213, 61, "整套甲", () -> send(MachineMenu.SET));
        detach = button(Part.BACK, 250, 213, 61, "解绑", () -> send(MachineMenu.RELEASE));
        detach.setTooltip(Tooltip.create(Component.literal("解绑傀儡，清除保底、补货单和额外排队单；在制批继续。")));
        filter();
    }

    private EditBox priceBox(String label, int y, int max) {
        var field = new EditBox(font, leftPos + 63, topPos + y, 62, 15, Component.literal(label));
        field.setMaxLength(7);
        field.setFilter(s -> s.isEmpty() || s.matches("[0-9]{1,7}") && Integer.parseInt(s) <= max);
        return addRenderableWidget(field);
    }

    private static int number(EditBox box) {
        return box.getValue().isEmpty() ? 0 : Integer.parseInt(box.getValue());
    }

    private void adjust(boolean low, int direction) {
        int value = menu.value(low ? 3 : 2) + direction * (hasShiftDown() ? 10 : 1);
        send((low ? MachineMenu.LOW : MachineMenu.COUNT) + Math.clamp(value, low ? 0 : 1, low ? menu.value(2) : 999));
    }

    private String name(int i) { return icon(i).getHoverName().getString(); }
    private ItemStack icon(int i) {
        if (i < 0 || i >= book.size()) return ItemStack.EMPTY;
        var step = book.get(i);
        return IndustryRules.stack(step.product(), step.count());
    }

    private void filter() {
        filtered.clear();
        page = 0;
        currentStation = menu.machine().id();
        String query = search.getValue().strip();
        for (int i = 0; i < book.size(); i++) {
            var item = book.get(i);
            if (local && !item.station().equals(currentStation)) continue;
            if (query.isEmpty() || (name(i)+item.variant()+IndustryRules.stationName(item.station())).contains(query))
                filtered.add(i);
        }
        search.setVisible(!queue);
    }

    private int index(int row) {
        int i = page * rows.size() + row;
        if (queue) return i < menu.value(14) ? menu.value(MachineMenu.QUEUE + i*3) : -1;
        return i < filtered.size() ? filtered.get(i) : -1;
    }

    private void choose(int row) {
        if (index(row) < 0) return;
        if (queue) send(MachineMenu.REMOVE + page*rows.size()+row);
        else send(MachineMenu.SELECT + index(row));
    }

    @Override public void render(GuiGraphics g, int mx, int my, float tick) {
        if (!menu.machine().id().equals(currentStation)) filter();
        broker.visible = menu.value(13) >= 4 || menu.budget() > 0;
        buying &= broker.visible;
        cap.visible = budget.visible = accept.visible = stop.visible = buying;
        accept.active = menu.value(13) == 4 && number(cap) > 0 && number(budget) > 0;
        stop.active = menu.budget() > 0;
        search.visible = !buying && !queue;
        previous.visible = next.visible = !buying;
        int pages = pages();
        page = Math.clamp(page, 0, pages-1);
        previous.active = page > 0;
        next.active = page+1 < pages;
        mode.setMessage(Component.literal(queue ? "配方" : local ? "本机" : "整线"));
        for (int i = 0; i < rows.size(); i++) {
            var button = rows.get(i);
            int selected = index(i);
            button.visible = !buying && selected >= 0;
            if (!button.visible) continue;
            var step = book.get(selected);
            String suffix = step.variant().isEmpty() ? "" : " · " + step.variant();
            if (queue) {
                int offset = MachineMenu.QUEUE + (page * rows.size()+i)*3;
                suffix = menu.value(offset+2) > 0 ? " " + menu.value(offset+2) + "→" + menu.value(offset+1)
                        : " ×" + menu.value(offset+1);
            }
            button.setMessage(Component.literal(name(selected)+suffix));
        }
        pause.setMessage(Component.literal(menu.value(16) != 0 ? "继续" : "暂停"));
        route.setMessage(Component.literal(menu.route().label));
        keep.setMessage(Component.literal(menu.value(20) > 0 ? "解锁" : "保底"));
        keep.active = lowDown.active = lowUp.active = menu.value(13)>=2;
        submit.setMessage(Component.literal(menu.value(3)>0 ? "补货" : "下单"));
        if (submit.isHovered()) updateSummary();
        suit.visible = !queue && menu.selection().equipment() && menu.value(13)>=3;
        detach.visible = queue && menu.value(23)>0;
        design.visible = !detach.visible && !suit.visible;
        super.render(g,mx,my,tick);
        renderTooltip(g,mx,my);
        if (!buying && mx >= leftPos+9 && mx < leftPos+127 && my >= topPos+42 && my < topPos+114) {
            int i = index((my-topPos-42)/18);
            if (i >= 0) describe(g, i, mx, my);
        } else if (mx >= leftPos+250 && mx < leftPos+311 && my >= topPos+153 && my < topPos+191) {
            g.renderTooltip(font, Component.literal(my < topPos+172 ? "目标件数，按住 Shift 每次增减 10" :
                    "低于此数时补到目标；0 为单次订单。二阶傀儡可用。"), mx, my);
        } else if (mx >= leftPos+6 && mx < leftPos+66 && my >= topPos+193 && my < topPos+210) {
            g.renderTooltip(font, Component.literal("按当前件数保留所选物品。已保留 " + menu.value(20) + " 件"), mx, my);
        }
    }

    private void updateSummary() {
        int count = menu.value(MachineMenu.DETAILS);
        int pages = Math.max(1, Math.ceilDiv(count, MATERIAL_ROWS));
        materialPage = Math.clamp(materialPage, 0, pages - 1);
        var summary = Component.literal("生产 " + menu.value(2) + " 件需 " + menu.value(MachineMenu.DETAILS + 1)
                + " 道工序，标称 " + menu.estimatedEnergy() + " 工能");
        summary.append(count == 0 ? "\n材料已齐" : "\n还缺以下材料");
        int first = materialPage * MATERIAL_ROWS;
        for (int i = first; i < Math.min(count, first + MATERIAL_ROWS); i++) summary.append("\n").append(menu.missing(i));
        if (pages > 1) summary.append("\n滚轮翻页 " + (materialPage + 1) + "/" + pages);
        submit.setTooltip(Tooltip.create(summary));
    }

    private void describe(GuiGraphics g, int index, int x, int y) {
        var step = book.get(index);
        var lines = new ArrayList<Component>();
        lines.add(Component.literal(name(index)+" ×"+step.count()+"　"+IndustryRules.stationName(step.station())));
        lines.add(Component.literal(step.seconds()+" 秒　"+step.watts()+" 工能/秒"));
        step.inputs().forEach((key,n) -> lines.add(ForgingIngredients.description(key).copy().append(" ×"+n)));
        step.outputs().forEach((key,n) -> {
            if (!step.product().equals(key)) lines.add(Component.literal("另得 ").append(ForgingIngredients.description(key)).append(" ×"+n));
        });
        if (queue) lines.add(Component.literal("点击撤销未开工部分"));
        g.renderComponentTooltip(font, lines, x, y);
    }

    private int pages() { return Math.max(1, Math.ceilDiv(queue ? menu.value(14) : filtered.size(), rows.size())); }

    @Override protected void renderStation(GuiGraphics g, float delta, int mx, int my) {
        casing(g, MachineArt.Face.BRONZE);
        workSide(g, false, 237, MachineArt.EDGE, 0xffd9c8ab);
        workSide(g, true, 237, MachineArt.EDGE, 0xffd9c8ab);
        sockets(g);
        int bar = leftPos+143;
        g.fill(bar, topPos+83, bar+162, topPos+89, 0xff4a3f37);
        g.fill(bar+1, topPos+84, bar+1+menu.value(18)*160/100, topPos+88, 0xff409f87);
    }

    @Override protected void renderLabels(GuiGraphics g, int x, int y) {
        g.drawString(font,title,9,10,MachineArt.INK,false);
        draw(g,"工能 "+menu.value(7)+"　"+menu.value(8)+"/"+menu.value(9)+"　工位 "+menu.value(12),144,11,161);
        if (buying) {
            draw(g,"单件限价",10,33,50);
            draw(g,"总预算",10,55,50);
            draw(g,"余款上限 " + menu.budget(),10,76,117);
            if (menu.value(24) > 0) draw(g,"现限价 " + menu.value(24),10,118,117);
        } else {
            if (queue) draw(g,"排队 "+menu.value(14)+"　加工 "+menu.value(15),11,29,115);
            if (index(0) < 0) draw(g,queue ? "没有排队工单" : "没有匹配的配方",13,54,112);
            draw(g,(page+1)+" / "+pages(),50,119,54);
        }
        draw(g,menu.status(),9,134,126);
        draw(g,"灵石",163,126,34);
        draw(g,"增容",218,126,34);
        draw(g,"妖丹",273,126,34);
        centered(g,String.valueOf(menu.value(2)),280,158);
        centered(g,menu.value(3) == 0 ? "单次" : "↓"+menu.value(3),280,178);
    }

    private void centered(GuiGraphics g,String s,int x,int y) { g.drawString(font,s,x-font.width(s)/2,y,MachineArt.INK,false); }
    private void draw(GuiGraphics g,String s,int x,int y,int max) { g.drawString(font,font.plainSubstrByWidth(s,max),x,y,MachineArt.INK,false); }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (submit.isHovered() && dy != 0) {
            materialPage += dy < 0 ? 1 : -1;
            updateSummary();
            return true;
        }
        if (!buying && x >= leftPos+8 && x < leftPos+130 && y >= topPos+40 && y < topPos+134 && dy != 0) {
            page = Math.clamp(page+(dy<0 ? 1 : -1),0,pages()-1);
            return true;
        }
        return super.mouseScrolled(x,y,dx,dy);
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key != GLFW.GLFW_KEY_ESCAPE && key != GLFW.GLFW_KEY_TAB)
            for (var field : List.of(search, cap, budget))
                if (field.visible && field.isFocused()) return field.keyPressed(key, scan, mods);
        return super.keyPressed(key,scan,mods);
    }
}
