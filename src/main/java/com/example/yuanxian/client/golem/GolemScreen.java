package com.example.yuanxian.client.golem;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.forging.ForgeMark;
import com.example.yuanxian.forging.WorkshopRules;
import com.example.yuanxian.golem.GolemContent;
import com.example.yuanxian.golem.GolemMenu;
import com.example.yuanxian.golem.GolemOrders;
import com.example.yuanxian.golem.GolemRules;
import com.example.yuanxian.golem.WorkshopGolem;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class GolemScreen extends AbstractContainerScreen<GolemMenu> {
    private static final int PANEL = 0xff302d28, WELL = 0xff211f1c, BRASS = 0xFF805C42;
    private static final int INK = MachineArt.INK,
            MUTED = MachineArt.MUTED,
            JADE = MachineArt.COPPER;
    private static final int ROW_HEIGHT = 19, VISIBLE = 8;

    private EditBox search;
    private boolean adjusting;
    private int scroll, queueScroll;
    private GolemOrders.Recipe hintedRecipe;
    private final List<Button> tabs = new ArrayList<>();
    private GolemOrders.Mode lastMode;
    private Button upgrade, stock, chain, trait, handle, submit, recover, orderSet;

    public GolemScreen(GolemMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 314;
        imageHeight = 241;
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(GolemContent.MENU.get(), GolemScreen::new);
    }

    @Override
    protected void init() {
        super.init();
        var modes = GolemOrders.Mode.values();
        tabs.clear();
        int x = 8;
        for (var mode : modes) {
            tabs.add(button(mode.label, x, 29, 56, GolemMenu.MODE + mode.ordinal()));
            x += 60;
        }
        search = new EditBox(font, leftPos + 8, topPos + 53, 139, 15, Component.literal("搜索配方"));
        search.setHint(Component.literal("搜索物品"));
        search.setMaxLength(40);
        search.setResponder(value -> scroll = 0);
        addRenderableWidget(search);
        addRenderableWidget(
                new MachineControl(
                        leftPos + 273,
                        topPos + 49,
                        23,
                        21,
                        Part.GEAR,
                        Component.literal("工单规格"),
                        b -> adjusting = !adjusting));
        handle =
                addRenderableWidget(
                        new MachineControl(
                                leftPos + 156,
                                topPos + 74,
                                149,
                                16,
                                Part.CLAMP,
                                Component.empty(),
                                b -> nextHandle()));
        trait = button("", 156, 74, 149, GolemMenu.TRAIT);
        button("−", 156, 95, 20, GolemMenu.LESS);
        button("+", 204, 95, 20, GolemMenu.MORE);
        stock = button("", 229, 95, 76, GolemMenu.STOCK);
        chain = button("", 156, 116, 149, GolemMenu.CHAIN);
        orderSet = button("按套下单", 239, 116, 66, GolemMenu.SET);
        hintedRecipe = null;
        submit = button("加入工单", 156, 137, 92, GolemMenu.ADD);
        recover = button("撤回炉次", 250, 137, 55, GolemMenu.RECOVER);
        upgrade = button("升级傀儡", 237, 7, 68, GolemMenu.UPGRADE);
    }

    private Button button(String label, int x, int y, int width, int command) {
        Part tool;
        if (command >= GolemMenu.MODE
                && command < GolemMenu.MODE + GolemOrders.Mode.values().length) {
            tool =
                    switch (GolemOrders.Mode.values()[command - GolemMenu.MODE]) {
                        case ALCHEMY -> Part.FIRE;
                        case EQUIPMENT -> Part.ANVIL;
                        case INGOT -> Part.CRUCIBLE;
                        case REFIT -> Part.CLAMP;
                        case REFINE -> Part.COIL;
                    };
        } else
            tool =
                    switch (command) {
                        case GolemMenu.LESS -> Part.LEFT;
                        case GolemMenu.MORE -> Part.RIGHT;
                        case GolemMenu.ADD -> Part.SEAL;
                        case GolemMenu.RECOVER -> Part.BACK;
                        case GolemMenu.TRAIT -> Part.RUNE;
                        case GolemMenu.SET -> Part.SLIP;
                        case GolemMenu.UPGRADE -> Part.HAMMER;
                        default -> Part.WHEEL;
                    };
        return addRenderableWidget(
                new MachineControl(
                        leftPos + x,
                        topPos + y,
                        width,
                        16,
                        tool,
                        Component.literal(label),
                        b -> send(command),
                        () -> command == GolemMenu.MODE + menu.mode().ordinal()));
    }

    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private GolemOrders.Recipe selected() {
        var list = GolemOrders.recipes(menu.mode());
        return list.get(Math.clamp(menu.selected(), 0, list.size() - 1));
    }

    private boolean showsHandle() {
        return menu.mode() == GolemOrders.Mode.REFIT
                || menu.mode() == GolemOrders.Mode.EQUIPMENT
                        && WorkshopRules.get().craft(selected().id()).tool();
    }

    private void nextHandle() {
        var specs = GolemRules.INSTANCE.handles();
        for (int offset = 1; offset <= specs.size(); offset++) {
            int next = (menu.handle() + offset) % specs.size();
            if (specs.get(next).grade() <= menu.grade()) {
                send(GolemMenu.HANDLE + next);
                return;
            }
        }
    }

    private List<Integer> matches() {
        String query = search.getValue().strip().toLowerCase(Locale.ROOT);
        var recipes = GolemOrders.recipes(menu.mode());
        var results = new ArrayList<Integer>();
        for (int i = 0; i < recipes.size(); i++) {
            var recipe = recipes.get(i);
            if (recipe.icon().getHoverName().getString().toLowerCase(Locale.ROOT).contains(query)
                    || recipe.id().contains(query)) results.add(i);
        }
        return results;
    }

    private void refreshControls() {
        if (menu.mode() != lastMode) {
            scroll = 0;
            lastMode = menu.mode();
        }
        for (int i = 0; i < tabs.size(); i++)
            tabs.get(i).active = menu.forgingStation() != (i == GolemOrders.Mode.ALCHEMY.ordinal());
        queueScroll = Math.clamp(queueScroll, 0, Math.max(0, menu.count() - 4));
        for (int i = 0; i < tabs.size(); i++)
            tabs.get(i).visible = menu.forgingStation() || i == GolemOrders.Mode.ALCHEMY.ordinal();
        upgrade.visible = adjusting && !menu.remote();
        stock.visible = adjusting;
        recover.visible = adjusting && menu.count() > 0;
        upgrade.active = menu.grade() > 0 && menu.grade() < 4;
        stock.active =
                menu.grade() >= 2
                        && menu.mode() != GolemOrders.Mode.REFIT
                        && menu.mode() != GolemOrders.Mode.REFINE;
        stock.setMessage(Component.literal(menu.stock() ? "库存目标" : "制作炉数"));
        recover.active = menu.count() > 0;
        submit.active = menu.grade() > 0;
        if (hintedRecipe != selected()) {
            hintedRecipe = selected();
            if (hintedRecipe.mode() == GolemOrders.Mode.ALCHEMY) {
                var formula = AlchemyRules.get().recipe(hintedRecipe.id()).orElseThrow();
                submit.setTooltip(Tooltip.create(Component.literal("需要" + formula.minimumArray().label()
                        + "，炼丹资质 ≥ " + formula.requiredAptitude())));
            } else submit.setTooltip(null);
        }
        handle.visible = adjusting && showsHandle();
        handle.setMessage(
                Component.literal("装配 " + GolemRules.INSTANCE.handles().get(menu.handle()).name()));
        trait.visible = adjusting && menu.mode() == GolemOrders.Mode.REFINE;
        trait.setMessage(
                Component.translatable(
                        "forging.yuanxian.trait." + ForgeMark.TRAITS.get(menu.trait())));
        var links = menu.precursors();
        orderSet.visible = adjusting && menu.canOrderSet();
        chain.visible = adjusting && !links.isEmpty();
        chain.setWidth(orderSet.visible ? 79 : 149);
        String chainLabel =
                menu.chain() <= 0 || menu.chain() > links.size()
                        ? "缺锭时等待"
                        : "先炼 " + links.get(menu.chain() - 1).icon().getHoverName().getString();
        chain.setMessage(
                Component.literal(font.plainSubstrByWidth(chainLabel, chain.getWidth() - 8)));
    }

    @Override
    public void render(GuiGraphics draw, int mouseX, int mouseY, float partialTick) {
        refreshControls();
        super.render(draw, mouseX, mouseY, partialTick);
        if (upgrade.isMouseOver(mouseX, mouseY) && menu.grade() > 0 && menu.grade() < 4) {
            var costs = GolemRules.INSTANCE.upgrades().get(menu.grade() - 1);
            var lines = new ArrayList<Component>();
            lines.add(Component.literal("升到 " + (menu.grade() + 1) + " 阶"));
            costs.entrySet().stream()
                    .sorted(java.util.Map.Entry.comparingByKey())
                    .forEach(
                            e ->
                                    lines.add(
                                            Component.literal(e.getValue() + " × ")
                                                    .append(
                                                            BuiltInRegistries.ITEM
                                                                    .get(
                                                                            ResourceLocation.parse(
                                                                                    e.getKey()))
                                                                    .getDescription())));
            draw.renderComponentTooltip(font, lines, mouseX, mouseY);
        } else if (handle.visible && handle.isMouseOver(mouseX, mouseY)) {
            var spec = GolemRules.INSTANCE.handles().get(menu.handle());
            draw.renderComponentTooltip(
                    font,
                    List.of(
                            Component.literal(spec.name()),
                            Component.literal("挖掘 ×" + spec.speed() + "  耐久 ×" + spec.durability()),
                            Component.literal("专属柄的成本已在傀儡升阶时支付")),
                    mouseX,
                    mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics draw, float tick, int mouseX, int mouseY) {
        MachineArt.casework(draw, Face.IRON, leftPos, topPos, imageWidth, imageHeight);
        MachineArt.face(draw, Face.PAPER, leftPos + 6, topPos + 70, 143, 155);
        MachineArt.face(draw, Face.PAPER, leftPos + 153, topPos + 48, 154, 108);
        MachineArt.face(draw, Face.WOOD, leftPos + 153, topPos + 159, 154, 66);
        if (!adjusting) MachineArt.item(draw, selected().icon(), leftPos + 233, topPos + 74, 40);

        string(draw, "机关傀儡  " + Math.max(1, menu.grade()) + " 阶", 10, 11, INK);
        string(draw, menu.central() ? "乾坤阵供料" : "临时存储供料", 130, 11, JADE);
        var recipes = GolemOrders.recipes(menu.mode());
        var shown = matches();
        scroll = Math.clamp(scroll, 0, Math.max(0, shown.size() - VISIBLE));
        for (int row = 0; row < VISIBLE && row + scroll < shown.size(); row++) {
            int index = shown.get(row + scroll);
            int y = 72 + row * ROW_HEIGHT;
            var recipe = recipes.get(index);
            if (index == menu.selected()) box(draw, 8, y, 138, ROW_HEIGHT - 1, 0xFFE1C8A1);
            else if (inside(mouseX, mouseY, 8, y, 138, ROW_HEIGHT - 1))
                box(draw, 8, y, 138, ROW_HEIGHT - 1, 0xFFE9DBC4);
            draw.renderItem(recipe.icon(), leftPos + 10, topPos + y + 1);
            string(
                    draw,
                    font.plainSubstrByWidth(recipe.icon().getHoverName().getString(), 115),
                    29,
                    y + 5,
                    INK);
        }
        if (shown.isEmpty()) string(draw, "没有符合条件的配方", 12, 80, MUTED);
        string(
                draw,
                font.plainSubstrByWidth(selected().icon().getHoverName().getString(), 109),
                158,
                58,
                INK);
        draw.drawCenteredString(
                font, Integer.toString(menu.amount()), leftPos + 190, topPos + 99, INK);
        string(
                draw,
                "工单  " + menu.count() + (menu.count() > 4 ? "  ·  滚动查看" : ""),
                158,
                164,
                BRASS);
        for (int row = 0; row < 4 && row + queueScroll < menu.count(); row++) {
            var entry = menu.entry(row + queueScroll);
            int y = 176 + row * 11;
            string(
                    draw,
                    (entry.running() ? "▶ " : "")
                            + font.plainSubstrByWidth(
                                    entry.recipe().icon().getHoverName().getString(), 89),
                    157,
                    y,
                    INK);
            string(draw, (entry.stock() ? "≥" : "×") + entry.amount(), 256, y, JADE);
            string(draw, "×", 293, y, entry.running() ? MUTED : BRASS);
        }
        String feedback =
                switch (menu.feedback()) {
                    case 1 -> "已更新";
                    case 2 -> "未加入，请检查配方和绑定";
                    case 3 -> "升级材料不足或已满阶";
                    case 4 -> "当前无法撤回";
                    default -> "";
                };
        var status = menu.status();
        if (status != WorkshopGolem.Status.IDLE) string(draw, status.text, 9, 229, JADE);
        if (!feedback.isEmpty()) string(draw, feedback, 157, 229, BRASS);
    }

    @Override
    protected void renderLabels(GuiGraphics draw, int mouseX, int mouseY) {}

    private void string(GuiGraphics draw, String label, int x, int y, int color) {
        draw.drawString(font, label, leftPos + x, topPos + y, color, false);
    }

    private void box(GuiGraphics draw, int x, int y, int width, int height, int color) {
        draw.fill(leftPos + x, topPos + y, leftPos + x + width, topPos + y + height, color);
    }

    private boolean inside(double x, double y, int left, int top, int width, int height) {
        return x >= leftPos + left
                && x < leftPos + left + width
                && y >= topPos + top
                && y < topPos + top + height;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && adjusting) {
            adjusting = false;
            return true;
        }
        if (search != null
                && search.isFocused()
                && key != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE
                && key != org.lwjgl.glfw.GLFW.GLFW_KEY_TAB) {
            search.keyPressed(key, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && inside(x, y, 8, 72, 138, ROW_HEIGHT * VISIBLE)) {
            var options = matches();
            int row = (int) (y - topPos - 72) / ROW_HEIGHT + scroll;
            if (row < options.size()) send(GolemMenu.RECIPE + options.get(row));
            return true;
        }
        if (button == 0 && inside(x, y, 288, 176, 16, 44)) {
            int row = (int) (y - topPos - 176) / 11;
            if (row + queueScroll < menu.count()) send(GolemMenu.REMOVE + row + queueScroll);
            return true;
        }
        if (button == 1 && inside(x, y, 156, 95, 68, 16)) {
            send(x < leftPos + 191 ? GolemMenu.LESS_TEN : GolemMenu.MORE_TEN);
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (inside(x, y, 8, 72, 138, ROW_HEIGHT * VISIBLE) && dy != 0) {
            scroll =
                    Math.clamp(
                            scroll + (dy < 0 ? 1 : -1), 0, Math.max(0, matches().size() - VISIBLE));
            return true;
        }
        if (inside(x, y, 153, 160, 154, 65) && dy != 0) {
            queueScroll =
                    Math.clamp(queueScroll + (dy < 0 ? 1 : -1), 0, Math.max(0, menu.count() - 4));
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }
}
