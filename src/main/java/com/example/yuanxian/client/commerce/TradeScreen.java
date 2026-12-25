package com.example.yuanxian.client.commerce;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import com.example.yuanxian.client.cultivation.panel.TechniquePreview;
import com.example.yuanxian.client.portrait.PortraitTextures;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.sim.runtime.commerce.CommerceInventory;
import com.example.yuanxian.sim.runtime.commerce.Merchant;
import com.example.yuanxian.spiritstone.SpiritStoneDenominations;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import com.example.yuanxian.spiritstone.SpiritStoneStorage;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** 买卖界面共用的卷轴货单：左侧店主与页签，中间货单，右侧详情与成交按钮。 */
abstract class TradeScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {
    record Tab(String name, int badge, boolean chosen, Runnable open) { }
    record Note(String text, boolean bad) { }
    record Deal(TradeGood good, int count) { }
    private record Verdict(String label, boolean ready) { }

    static final String LOW_PURSE = "身上下品灵石", ALL_PURSE = "身上灵石共值";
    private static final ResourceLocation LANDSCAPE =
            ResourceLocation.fromNamespaceAndPath("yuanxian", "textures/gui/story/dialogue_landscape.png");
    private static final int ROW = 29, STRIP_X = 8, STRIP_WIDTH = 64, LIST_X = 80;
    /** 一屏放得下就不分类。 */
    private static final int CHIPS_FROM = 8;
    private static final int CHIP_PAD = 4, NOTE_MILLIS = 3200;

    private List<ItemStack> purse = List.of();
    private List<TradeGood> all = List.of(), shown = List.of();
    private List<String> categories = List.of(), builtCategories = List.of();
    private List<String> builtTabs = List.of();
    private String view = "", category = "", selected = "";
    private int selectedAt, scroll, quantity = 1;
    private int pending = -1, settled = -1;
    private Deal deal;
    private Note note;
    private long noteUntil;
    private boolean scrolling, enterHeld;

    private int listWidth, listTop, listHeight, detailX, detailWidth;
    private TradeButton main, less, more, swap;
    private final List<TradeButton> steps = new ArrayList<>();
    private QuantityBox box;

    TradeScreen(M menu, Inventory inventory, Component title) { super(menu, inventory, title); }

    /** 当前页签的全部货物，不分类。 */
    abstract List<TradeGood> goods();
    abstract void submit(TradeGood good, int count);
    abstract int sequence();
    /** 服务端答复转成一句话，不需要说明时返回空。 */
    abstract Note outcome(Deal deal);
    /** 换了页签这个值就变，货单随之回到开头。 */
    abstract String view();
    List<Tab> tabs() { return List.of(); }
    Tab extra() { return null; }
    Merchant merchant() { return null; }
    abstract String sign();
    List<String> aside() { return List.of(); }
    String empty() { return "眼下没有货"; }
    String footnote() { return ""; }
    boolean footer() { return !footnote().isEmpty(); }
    void footerButtons(int x, int y, int width) { }
    void swap(TradeGood good) { }

    // 身上的灵石与货物

    final BigInteger coins(ItemStack coin) {
        var accepts = SpiritStoneStorage.ordinary(coin);
        return purse.stream().map(stack -> SpiritStoneStorage.count(stack, accepts)).reduce(BigInteger.ZERO, BigInteger::add);
    }

    /** 各品灵石按下品折算的总数。 */
    final BigInteger worth() {
        return SpiritStoneDenominations.get().tiers().stream()
                .map(tier -> coins(new ItemStack(CommerceInventory.item(tier.item().toString()))).multiply(tier.units()))
                .reduce(BigInteger.ZERO, BigInteger::add);
    }

    final int carried(Predicate<ItemStack> accepts) {
        int count = 0;
        for (var stack : minecraft.player.getInventory().items) {
            if (!stack.isEmpty() && accepts.test(stack)) count += stack.getCount();
        }
        return count;
    }

    final int room(ItemStack good) {
        int room = 0;
        for (var stack : minecraft.player.getInventory().items) {
            if (stack.isEmpty()) room += good.getMaxStackSize();
            else if (ItemStack.isSameItemSameComponents(stack, good)) room += Math.max(0, good.getMaxStackSize() - stack.getCount());
        }
        return room;
    }

    static ItemStack lowStone() {
        return new ItemStack(CommerceInventory.item(SpiritStoneDenominations.get().tiers().getFirst().item().toString()));
    }

    static TradeGood.Cost stones(ItemStack coin, long amount, BigInteger purse, String purseName) {
        return new TradeGood.Cost(coin, "灵石", BigInteger.valueOf(amount), purse, purseName);
    }

    // 选货与成交

    final String category() { return category; }
    final TradeGood current() { return selectedAt >= 0 && selectedAt < shown.size() ? shown.get(selectedAt) : null; }

    /** 筛选条件变了，货单回到开头。 */
    final void restart() {
        scroll = 0;
        selected = "";
        selectedAt = 0;
        collect();
        rebuildWidgets();
    }

    /** 不成交、只换页的请求。上一个请求还没答复时返回 false。 */
    final boolean begin() {
        if (pending == sequence()) return false;
        pending = sequence();
        deal = null;
        return true;
    }

    private void collect() {
        purse = SpiritStoneSources.open(minecraft.player).copies();
        String now = view();
        if (!now.equals(view)) {
            view = now;
            category = selected = "";
            selectedAt = scroll = 0;
        }
        all = goods();
        categories = categories();
        shown = category.isEmpty() ? all : all.stream().filter(this::inCategory).toList();
        if (shown.isEmpty() && !all.isEmpty()) {
            category = "";
            shown = all;
        }
        int at = -1;
        for (int i = 0; i < shown.size() && at < 0; i++) if (shown.get(i).id.equals(selected)) at = i;
        if (at >= 0) selectedAt = at;
        else pick(Math.min(selectedAt, shown.size() - 1));
        scroll = clampScroll(scroll);
    }

    private List<String> categories() {
        if (all.size() < CHIPS_FROM && category.isEmpty()) return List.of();
        var names = new LinkedHashSet<String>();
        for (var good : all) names.add(good.category);
        if (!category.isEmpty()) names.add(category);
        if (names.size() < 2) return List.of();
        var order = new ArrayList<>(names);
        order.sort(Comparator.comparingInt(TradeGood.ORDER::indexOf));
        // 摆不下时从末尾起并进“其他”。
        while (order.size() > 3 && chipsWidth(order) > listWidth) {
            int last = order.size() - (order.getLast().equals(TradeGood.OTHER) ? 2 : 1);
            if (order.get(last).equals(category)) last--;
            order.remove(last);
            if (!order.contains(TradeGood.OTHER)) order.add(TradeGood.OTHER);
        }
        return List.copyOf(order);
    }

    private boolean inCategory(TradeGood good) {
        return good.category.equals(category)
                || category.equals(TradeGood.OTHER) && !categories.isEmpty() && !categories.contains(good.category);
    }

    private int chipsWidth(List<String> names) {
        int width = PanelFonts.get().width("全部") + CHIP_PAD;
        for (String name : names) width += PanelFonts.get().width(name) + CHIP_PAD;
        return width;
    }

    private void pick(int at) {
        selectedAt = Math.max(0, at);
        var good = current();
        selected = good == null ? "" : good.id;
        setQuantity(good != null && good.gain ? Math.max(1, good.handy) : 1);
    }

    private void setQuantity(int value) {
        quantity = value;
        if (box != null) box.setValue(Integer.toString(value));
    }

    private void refresh() {
        Deal finished = null;
        if (settled != sequence()) {
            settled = sequence();
            if (pending >= 0) {
                pending = -1;
                note = deal == null ? null : outcome(deal);
                noteUntil = Util.getMillis() + NOTE_MILLIS;
                if (note != null && !note.bad()) finished = deal;
            }
        }
        collect();
        var good = current();
        if (finished != null && good != null && good.id.equals(finished.good().id)) {
            // 卖货接着报剩下的全部，买货保留刚才的数量。
            setQuantity(good.gain ? Math.max(1, good.handy) : Math.clamp(quantity, 1, Math.max(1, good.handy)));
        }
        if (!categories.equals(builtCategories) || !tabNames().equals(builtTabs)) rebuildWidgets();
    }

    private List<String> tabNames() {
        return tabs().stream().map(tab -> tab.name() + "/" + tab.badge() + "/" + tab.chosen()).toList();
    }

    private Verdict verdict(TradeGood good) {
        if (good.refusal != null) return new Verdict(good.refusal, false);
        int count = good.counted ? quantity : 1;
        if (count < 1) return new Verdict("请填数量", false);
        if (good.counted && count > good.cap) return new Verdict(good.over + " " + good.cap + " " + good.unit, false);
        if (!good.gain) for (var cost : good.due(count)) {
            if (cost.missing().signum() > 0) return new Verdict("还差 " + cost.missing() + " " + cost.unit(), false);
        }
        return new Verdict(good.counted ? good.verb + " " + count + " " + good.unit : good.verb, true);
    }

    private void trade() {
        var good = current();
        if (good == null || pending == sequence() || !verdict(good).ready()) return;
        deal = new Deal(good, good.counted ? quantity : 1);
        pending = sequence();
        note = null;
        submit(good, deal.count());
    }

    // 布局

    private boolean tall() { return imageHeight > 230; }
    private int detailHeight() { return imageHeight - 18; }

    @Override protected void init() {
        imageWidth = Math.min(456, width - 16);
        imageHeight = Math.min(246, height - 14);
        super.init();
        font = PanelFonts.get();
        detailWidth = imageWidth < 400 ? 112 : 134;
        detailX = imageWidth - 14 - detailWidth;
        listWidth = detailX - 9 - LIST_X;
        if (settled < 0) settled = sequence();
        boolean typing = box != null && box.isFocused();
        collect();
        builtCategories = categories;
        builtTabs = tabNames();
        listTop = categories.isEmpty() ? 9 : 26;
        listHeight = imageHeight - listTop - 9 - (footer() ? 20 : 0);
        scroll = clampScroll(scroll);
        strip();
        chips();
        if (footer()) footerButtons(leftPos + LIST_X, topPos + imageHeight - 26, listWidth);

        less = small(26, 24, "−", () -> step(-1));
        more = small(26, 24, "+", () -> step(1));
        steps.clear();
        for (int i = 0; i < 4; i++) {
            int at = i;
            steps.add(small((detailWidth - 6) / 4, 18, "", () -> setQuantity(stepValues(current())[at])));
        }
        swap = small(detailWidth, 20, "", () -> { swap(current()); restartDetail(); });
        main = addRenderableWidget(new TradeButton(TradeButton.Look.MAIN, leftPos + detailX,
                topPos + imageHeight - 9 - 28, detailWidth, 28, "", this::trade));
        box = new QuantityBox(font, detailWidth - 56, 24);
        box.setValue(Integer.toString(quantity));
        box.setResponder(text -> quantity = text.isEmpty() ? 0 : Integer.parseInt(text));
        addRenderableWidget(box);
        if (typing) setFocused(box);
        arrange();
    }

    /** 回车留给成交，打开界面时不自动把焦点放到页签上。 */
    @Override protected void setInitialFocus() { }

    private void restartDetail() {
        collect();
        var good = current();
        if (good != null) setQuantity(good.gain ? Math.max(1, good.handy) : 1);
    }

    private TradeButton small(int width, int height, String text, Runnable press) {
        return addRenderableWidget(new TradeButton(TradeButton.Look.SMALL, 0, 0, width, height, text, press));
    }

    final void footerButton(int x, int y, int width, String text, Runnable press) {
        addRenderableWidget(new TradeButton(TradeButton.Look.SMALL, x, y, width, 17, text, press));
    }

    private int signHeight() { return 10 + sign().codePointCount(0, sign().length()) * signStep(); }
    private int signStep() { return Math.min(17, 100 / Math.max(1, sign().codePointCount(0, sign().length()))); }
    private int asideTop() { return merchant() != null ? 95 : 12 + signHeight() + 6; }

    private void strip() {
        int x = leftPos + STRIP_X + 5, height = tall() ? 20 : 18;
        int y = topPos + asideTop() + (aside().isEmpty() ? 0 : aside().size() * 11 + 4);
        var tabs = tabs();
        if (tabs.size() > 1) for (var tab : tabs) {
            addRenderableWidget(new TradeButton(TradeButton.Look.TAB, x, y, tab.chosen() ? 59 : 54, height, tab.name(), tab.open())
                    .chosen(tab.chosen()).badge(tab.badge()));
            y += height + 2;
        }
        int bottom = topPos + imageHeight - (tall() ? 26 : 24);
        if (extra() != null) {
            addRenderableWidget(new TradeButton(TradeButton.Look.TAB, x, bottom - 20, 54, 18, extra().name(), extra().open()));
        }
        addRenderableWidget(new TradeButton(TradeButton.Look.TAB, x, bottom, 54, 18, "离开", this::onClose));
    }

    private void chips() {
        if (categories.isEmpty()) return;
        var names = new ArrayList<String>();
        names.add("");
        names.addAll(categories);
        int spare = Math.max(0, listWidth - chipsWidth(categories)) / names.size();
        int x = leftPos + LIST_X;
        for (String name : names) {
            String label = name.isEmpty() ? "全部" : name;
            int width = font.width(label) + CHIP_PAD + Math.min(10, spare);
            addRenderableWidget(new TradeButton(TradeButton.Look.CHIP, x, topPos + 8, width, 15, label, () -> {
                category = name;
                restart();
            }).chosen(name.equals(category)));
            x += width;
        }
    }

    private int[] stepValues(TradeGood good) {
        int handy = good == null ? 0 : good.handy;
        return good != null && good.gain ? new int[]{1, 10, (handy + 1) / 2, handy} : new int[]{1, 10, 64, handy};
    }

    private void step(int delta) {
        var good = current();
        if (good != null) setQuantity(Math.clamp((long) quantity + delta, 1, Math.max(1, good.handy)));
    }

    /** 详情里数量框的纵向位置，随说明行数下移。 */
    private int quantityTop(TradeGood good) {
        return 46 + Math.max(2, lines(good)) * 12 + (tall() ? 8 : 3);
    }

    private static int lines(TradeGood good) { return good.facts.size() + (good.price.isEmpty() ? 0 : 1); }

    private void arrange() {
        var good = current();
        boolean count = good != null && good.counted && good.refusal == null;
        int x = leftPos + detailX, y = topPos + 9 + (good == null ? 0 : quantityTop(good));
        less.visible = more.visible = box.visible = count;
        less.setPosition(x, y);
        more.setPosition(x + detailWidth - 26, y);
        box.place(x + 28, y);
        less.active = count && quantity > 1;
        more.active = count && quantity < good.handy;
        var values = stepValues(good);
        for (int i = 0; i < steps.size(); i++) {
            var button = steps.get(i);
            button.visible = count;
            button.active = count && values[i] >= 1 && values[i] <= good.handy;
            button.setPosition(x + i * (button.getWidth() + 2), y + 27);
            if (count) button.text(i == 0 ? "1" : i == 1 ? "10" : good.gain ? i == 2 ? "一半" : "全部" : i == 2 ? "64" : "最多");
        }
        swap.visible = good != null && good.swap != null;
        swap.setPosition(x, y);
        if (swap.visible) swap.text(good.swap);
        main.visible = good != null;
        if (good != null) {
            var verdict = verdict(good);
            main.text(verdict.label());
            main.active = verdict.ready() && pending != sequence();
        }
    }

    @Override protected void containerTick() { refresh(); }

    // 操作

    private int clampScroll(int value) { return Math.clamp(value, 0, Math.max(0, shown.size() * ROW - listHeight)); }

    private boolean overList(double x, double y) {
        return x >= leftPos + LIST_X && x < leftPos + LIST_X + listWidth && y >= topPos + listTop && y < topPos + listTop + listHeight;
    }

    private int rowAt(double x, double y) {
        if (!overList(x, y) || x >= leftPos + LIST_X + listWidth - 5) return -1;
        int row = (int) (y - topPos - listTop + scroll) / ROW;
        return row < shown.size() ? row : -1;
    }

    private void select(int at) {
        if (at < 0 || at >= shown.size() || at == selectedAt) return;
        pick(at);
        note = null;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
        if (at * ROW < scroll) scroll = clampScroll(at * ROW);
        else if ((at + 1) * ROW > scroll + listHeight) scroll = clampScroll((at + 1) * ROW - listHeight);
    }

    private int knob() { return Math.max(14, listHeight * listHeight / Math.max(1, shown.size() * ROW)); }

    private void scrollTo(double y) {
        int span = listHeight - knob();
        if (span > 0) scroll = clampScroll((int) ((y - topPos - listTop - knob() / 2.0) * (shown.size() * ROW - listHeight) / span));
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && overList(x, y)) {
            setFocused(null);
            if (x >= leftPos + LIST_X + listWidth - 5) {
                scrolling = true;
                scrollTo(y);
            } else select(rowAt(x, y));
            return true;
        }
        boolean handled = super.mouseClicked(x, y, button);
        if (getFocused() != null && (getFocused() != box || !box.isMouseOver(x, y))) setFocused(null);
        return handled;
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (!scrolling) return super.mouseDragged(x, y, button, dx, dy);
        scrollTo(y);
        return true;
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        scrolling = false;
        return super.mouseReleased(x, y, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0) return super.mouseScrolled(x, y, horizontal, vertical);
        if (box.isMouseOver(x, y)) step((int) Math.signum(vertical) * (hasShiftDown() ? 10 : 1));
        else scroll = clampScroll(scroll - (int) Math.round(vertical * ROW));
        return true;
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        boolean enter = key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER;
        boolean typing = box.visible && box.isFocused();
        if (enter && (typing || getFocused() == null)) {
            // 按住回车只成交一次。
            if (!enterHeld) trade();
            enterHeld = true;
            return true;
        }
        if (!typing && getFocused() == null && (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN)) {
            select(selectedAt + (key == GLFW.GLFW_KEY_UP ? -1 : 1));
            return true;
        }
        // 填数量时，背包键不能把界面关掉。
        if (typing && key != GLFW.GLFW_KEY_ESCAPE && key != GLFW.GLFW_KEY_TAB) {
            box.keyPressed(key, scan, modifiers);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override public boolean keyReleased(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) enterHeld = false;
        return super.keyReleased(key, scan, modifiers);
    }

    // 绘制

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        arrange();
        super.render(g, mouseX, mouseY, partial);
        if (scrolling) return;
        var good = hoveredGood(mouseX, mouseY);
        if (good == null) return;
        if (!good.techniques.isEmpty() && TechniquePreview.show(g, good.techniques, mouseX, mouseY)) return;
        boolean icon = mouseX < leftPos + LIST_X + 28 || mouseX >= leftPos + detailX && mouseX < leftPos + detailX + 40;
        if (icon && good.exact && !good.icon.isEmpty()) g.renderTooltip(minecraft.font, good.icon, mouseX, mouseY);
    }

    private TradeGood hoveredGood(int x, int y) {
        int wellX = leftPos + detailX, wellY = topPos + 9;
        if (x >= wellX && x < wellX + detailWidth && y >= wellY && y < wellY + 40) return current();
        int row = rowAt(x, y);
        return row < 0 ? null : shown.get(row);
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) { }

    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fillGradient(0, 0, width, height, 0x660f1d19, 0xa6121c19);
        renderBg(g, partial, mouseX, mouseY);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos, right = x + imageWidth, bottom = y + imageHeight;
        g.fill(x + 2, y + 4, right + 2, bottom + 4, 0x6017150f);
        g.fillGradient(x + 4, y + 2, right - 4, bottom - 2, 0xfff0e8d2, 0xffe5d4ad);
        landscape(g);
        drawStrip(g);
        drawList(g, mouseX, mouseY);
        g.fill(x + detailX - 5, y + 9, x + detailX - 4, bottom - 9, 0xffb6a580);
        drawDetail(g);
        roller(g, x, y, bottom);
        roller(g, right - 8, y, bottom);
    }

    private int sheet(int y) {
        float t = Math.clamp((float) y / imageHeight, 0, 1);
        return Math.round(0xf0 - 11 * t) << 16 | Math.round(0xe8 - 20 * t) << 8 | Math.round(0xd2 - 37 * t);
    }

    /** 山水压在右下角，朝左和朝上淡进纸色。 */
    private void landscape(GuiGraphics g) {
        int w = Math.min(230, imageWidth - 90), h = w / 2;
        int left = leftPos + imageWidth - 9 - w, top = topPos + imageHeight - 4 - h;
        int above = sheet(top - topPos), below = sheet(top - topPos + h);
        g.blit(LANDSCAPE, left, top, w, h, 0, 0, 256, 128, 256, 128);
        g.fillGradient(left, top, left + w, top + h, 0xff000000 | above, 0x66000000 | below);
        int fade = w * 3 / 5;
        for (int i = 0; i < fade; i += 4) {
            int alpha = 255 - 255 * i / fade << 24;
            g.fillGradient(left + i, top, left + Math.min(fade, i + 4), top + h, alpha | above, alpha | below);
        }
    }

    private static void roller(GuiGraphics g, int x, int y, int bottom) {
        g.fill(x, y, x + 8, bottom, 0xff483f32);
        g.fill(x + 1, y + 2, x + 6, bottom - 2, 0xffa68b5c);
        g.fill(x + 2, y + 2, x + 4, bottom - 2, 0xffd5bf8f);
        for (int cap : new int[]{y + 3, bottom - 9}) {
            g.fill(x - 1, cap, x + 9, cap + 6, 0xff3a5048);
            g.fill(x + 1, cap + 1, x + 6, cap + 5, 0xff88a08c);
            g.fill(x + 2, cap + 1, x + 4, cap + 5, 0xffbac6a4);
        }
    }

    private void drawStrip(GuiGraphics g) {
        int x = leftPos + STRIP_X, y = topPos + 2, right = x + STRIP_WIDTH, bottom = topPos + imageHeight - 2;
        g.fill(x, y, right, bottom, 0xff2c4b4b);
        for (int fibre = x + 2; fibre < right; fibre += 3) g.fill(fibre, y, fibre + 1, bottom, 0x206b8c7b);
        g.renderOutline(x + 2, y + 2, STRIP_WIDTH - 4, bottom - y - 4, 0xffaa976c);
        var merchant = merchant();
        if (merchant != null) {
            g.fillGradient(x + 6, y + 7, x + 58, y + 59, 0xff94af9a, 0xff4a6b61);
            g.renderOutline(x + 5, y + 6, 54, 54, 0xffcebb89);
            PortraitTextures.draw(g, merchant.portrait(), x + 6, y + 7, 52);
            CultivationInkTheme.centered(g, font, merchant.name(), x + 4, y + 62, STRIP_WIDTH - 8, true, 0xfff3e6c4);
            CultivationInkTheme.centered(g, font, merchant.role(), x + 4, y + 79, STRIP_WIDTH - 8, false, 0xffded19e);
        } else {
            int left = x + 18, top = topPos + 12, step = signStep(), at = top + 5 + (step - 14) / 2;
            g.renderOutline(left - 1, top - 1, 30, signHeight() + 2, 0xff15100c);
            g.fill(left, top, left + 28, top + signHeight(), 0xff241d18);
            g.renderOutline(left, top, 28, signHeight(), 0xff6d5231);
            for (int point : sign().codePoints().toArray()) {
                var glyph = CultivationInkTheme.brush(Character.toString(point));
                g.drawString(font, glyph, left + (28 - font.width(glyph)) / 2, at, 0xffe4cf96, false);
                at += step;
            }
        }
        int line = topPos + asideTop();
        for (String text : aside()) {
            CultivationInkTheme.centered(g, font, text, x + 3, line, STRIP_WIDTH - 6, false, 0xffded19e);
            line += 11;
        }
    }

    private void drawList(GuiGraphics g, int mouseX, int mouseY) {
        int x = leftPos + LIST_X, y = topPos + listTop;
        if (shown.isEmpty()) CultivationInkTheme.text(g, font, empty(), x + 4, y + 8, listWidth - 8, CultivationInkTheme.MUTED);
        g.enableScissor(x, y, x + listWidth, y + listHeight);
        int hovered = rowAt(mouseX, mouseY);
        for (int i = scroll / ROW; i < shown.size() && i * ROW < scroll + listHeight; i++) {
            drawRow(g, shown.get(i), x, y + i * ROW - scroll, i == selectedAt, i == hovered);
        }
        g.disableScissor();
        int content = shown.size() * ROW;
        if (content > listHeight) {
            int at = y + scroll * (listHeight - knob()) / (content - listHeight);
            g.fill(x + listWidth - 2, y, x + listWidth - 1, y + listHeight, 0xffcbbf9b);
            g.fill(x + listWidth - 3, at, x + listWidth, at + knob(), CultivationInkTheme.JADE);
        }
        if (!footnote().isEmpty()) {
            CultivationInkTheme.text(g, font, footnote(), x + 2, topPos + imageHeight - 22, listWidth - 4, CultivationInkTheme.MUTED);
        }
    }

    private void drawRow(GuiGraphics g, TradeGood good, int x, int y, boolean on, boolean hovered) {
        int right = x + listWidth - 5;
        if (on || hovered) g.fill(x, y, right, y + ROW - 1, on ? 0x4d7e9167 : 0x267e9167);
        if (on) g.fill(x, y, x + 3, y + ROW - 1, CultivationInkTheme.JADE);
        g.fill(x, y + ROW - 1, right, y + ROW, 0xffc9bd99);
        icon(g, good, x + 4, y + 2, 24, 24);
        int faint = CultivationInkTheme.FAINT;
        int corner = good.corner.isEmpty() ? 0 : font.width(good.corner) + 6;
        CultivationInkTheme.text(g, font, good.name, x + 32, y + 4, right - x - 35 - corner, good.dim ? faint : good.color);
        if (corner > 0) right(g, good.corner, right - 3, y + 4, good.dim ? faint : CultivationInkTheme.MUTED);
        int used = good.price.isEmpty() ? 0 : costs(g, good.price, x + 32, y + 16, good.dim ? faint : CultivationInkTheme.INK);
        if (good.price.isEmpty() && !good.sub.isEmpty()) {
            int room = right - x - 35 - (good.note.isEmpty() ? 0 : font.width(good.note) + 6);
            CultivationInkTheme.text(g, font, good.sub, x + 32, y + 16, room, good.dim ? faint : CultivationInkTheme.MUTED);
        }
        if (!good.note.isEmpty()) {
            var note = CultivationInkTheme.fit(font, good.note, Math.max(20, right - x - 40 - used), false);
            g.drawString(font, note, right - 3 - font.width(note), y + 16, good.dim ? faint : CultivationInkTheme.MUTED, false);
        }
    }

    private void icon(GuiGraphics g, TradeGood good, int x, int y, int well, int size) {
        g.fillGradient(x, y, x + well, y + well, 0xffcfd0b4, 0xffb5bb9f);
        g.renderOutline(x, y, well, well, 0xffa89f7c);
        int inset = (well - size) / 2;
        if (good.icon.isEmpty()) {
            var glyph = CultivationInkTheme.brush(good.name.substring(0, good.name.offsetByCodePoints(0, 1)));
            g.drawString(font, glyph, x + (well - font.width(glyph)) / 2, y + well / 2 - 7, CultivationInkTheme.MUTED, false);
        } else MachineArt.item(g, good.icon, x + inset, y + inset, size);
        if (!good.dim || good.icon.isEmpty()) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        g.fill(x + 1, y + 1, x + well - 1, y + well - 1, 0x80d3d2b9);
        g.pose().popPose();
    }

    private void right(GuiGraphics g, String text, int right, int y, int color) {
        var line = CultivationInkTheme.book(text);
        g.drawString(font, line, right - font.width(line), y, color, false);
    }

    private int costsWidth(List<TradeGood.Cost> costs) {
        int width = 0;
        for (var cost : costs) width += (cost.coin().isEmpty() ? font.width(cost.unit()) + 3 : 11) + font.width(cost.amount().toString()) + 5;
        return width - 5;
    }

    private int costs(GuiGraphics g, List<TradeGood.Cost> costs, int x, int y, int color) {
        int at = x;
        for (var cost : costs) {
            if (cost.coin().isEmpty()) {
                g.drawString(font, cost.unit(), at, y, color, false);
                at += font.width(cost.unit()) + 3;
            } else {
                MachineArt.item(g, cost.coin(), at - 1, y - 1, 10);
                at += 11;
            }
            String amount = cost.amount().toString();
            g.drawString(font, amount, at, y, color, false);
            at += font.width(amount) + 5;
        }
        return at - x;
    }

    private void pair(GuiGraphics g, String label, String value, int x, int y) {
        CultivationInkTheme.text(g, font, label, x, y, detailWidth / 2, CultivationInkTheme.MUTED);
        int room = detailWidth - Math.min(detailWidth / 2, font.width(label)) - 6;
        var line = CultivationInkTheme.fit(font, value, room, false);
        g.drawString(font, line, x + detailWidth - font.width(line), y, CultivationInkTheme.INK, false);
    }

    private void drawDetail(GuiGraphics g) {
        var good = current();
        int x = leftPos + detailX, top = topPos + 9, right = x + detailWidth;
        // 成交按钮以上能写字的下沿。
        int floor = top + detailHeight() - 28 - 4;
        if (good != null) {
            icon(g, good, x, top, 40, 32);
            var name = font.split(CultivationInkTheme.book(good.name), detailWidth - 46);
            int rows = Math.min(good.held >= 0 ? 2 : 3, name.size());
            for (int i = 0; i < rows; i++) g.drawString(font, name.get(i), x + 46, top + 3 + i * 12, good.color, false);
            if (good.held >= 0) {
                CultivationInkTheme.text(g, font, "背包有 " + good.held, x + 46, top + 3 + rows * 12, detailWidth - 46, CultivationInkTheme.MUTED);
            }
            int y = top + 46;
            if (!good.price.isEmpty()) {
                CultivationInkTheme.text(g, font, good.priceLabel != null ? good.priceLabel : good.gain ? "收购单价" : "单价", x, y, detailWidth / 2, CultivationInkTheme.MUTED);
                costs(g, good.price, right - costsWidth(good.price), y, CultivationInkTheme.INK);
                y += 12;
            }
            for (var fact : good.facts) {
                pair(g, fact.label(), fact.value(), x, y);
                y += 12;
            }
            var due = good.refusal == null ? good.due(good.counted ? quantity : 1) : List.<TradeGood.Cost>of();
            if (!due.isEmpty()) floor = drawTotal(g, good, due, x, floor);
            if (good.counted && good.refusal == null) y = top + quantityTop(good) + 49;
            else if (good.swap != null) y = top + quantityTop(good) + 25;
            else y += 4;
            if (good.goal != null) {
                g.fill(x, y, right, y + 1, 0xffb6a580);
                pair(g, good.goal.label(), good.goal.value() + " / " + good.goal.target(), x, y + 6);
                int filled = detailWidth * Math.clamp(good.goal.value(), 0, good.goal.target()) / Math.max(1, good.goal.target());
                g.fill(x, y + 19, right, y + 23, 0xffcbbf9b);
                g.fill(x, y + 19, x + filled, y + 23, CultivationInkTheme.JADE);
                y += 30;
            }
            if (!good.text.isEmpty()) for (var line : font.split(CultivationInkTheme.book(good.text), detailWidth)) {
                if (y + 10 > floor - 12) break;
                g.drawString(font, line, x, y, CultivationInkTheme.MUTED, false);
                y += 12;
            }
        }
        if (note != null && Util.getMillis() < noteUntil) {
            CultivationInkTheme.text(g, font, note.text(), x, floor - 11, detailWidth, note.bad() ? CultivationInkTheme.RED : CultivationInkTheme.JADE);
        }
    }

    /** 合计画在成交按钮上方，返回剩余空间的下沿。 */
    private int drawTotal(GuiGraphics g, TradeGood good, List<TradeGood.Cost> due, int x, int floor) {
        String label = good.gain ? "共得" : "合计";
        int right = x + detailWidth;
        int top = floor - Math.max(30, due.size() * 13 + 4);
        g.fill(x, top - 5, right, top - 4, 0xffb6a580);
        if (due.size() == 1) {
            var cost = due.getFirst();
            int color = !good.gain && cost.missing().signum() > 0 ? CultivationInkTheme.RED : CultivationInkTheme.INK;
            CultivationInkTheme.text(g, font, label, x, top + 3, 40, CultivationInkTheme.MUTED);
            String amount = cost.amount().toString();
            float scale = font.width(amount) * 1.5F <= detailWidth - 42 ? 1.5F : 1;
            int left = right - Math.round(font.width(amount) * scale);
            g.pose().pushPose();
            g.pose().translate(left, top + 1, 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(font, amount, 0, 0, color, false);
            g.pose().popPose();
            if (!cost.coin().isEmpty()) MachineArt.item(g, cost.coin(), left - 15, top + 1, 13);
            pair(g, cost.purseName(), cost.purse().toString(), x, top + 17);
            return top - 5;
        }
        for (int i = 0; i < due.size(); i++) {
            var cost = due.get(i);
            int y = top + 2 + i * 13;
            if (i == 0) CultivationInkTheme.text(g, font, label, x, y, 40, CultivationInkTheme.MUTED);
            boolean lacking = !good.gain && cost.missing().signum() > 0;
            costs(g, List.of(cost), x + 32, y, lacking ? CultivationInkTheme.RED : CultivationInkTheme.INK);
            if (!good.gain) right(g, "有 " + cost.purse(), right, y, CultivationInkTheme.MUTED);
        }
        return top - 5;
    }
}
