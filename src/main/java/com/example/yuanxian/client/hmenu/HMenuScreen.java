package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.cultivation.ClientCultivationKeyMappings;
import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.client.story.ClientFirstCrafts;
import com.example.yuanxian.client.story.StoryClient;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.lwjgl.glfw.GLFW;

/** 修行面板。六页共用一套底图、文字和悬停说明，材质可以随时在螺钿漆和铜镜之间换。 */
public final class HMenuScreen extends Screen {
    static final int SELF = 0, ART = 1, WORLD = 2, MAP = 3, TRAIL = 4, BOOK = 5;
    private static final String[] NAMES = {"自身", "功法", "天下", "地图", "行迹", "手册"};
    private static int last;

    @EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
    static final class Backdrop {
        /** 画界面之前取一份画面给铜镜照。面板盖满窗口，底下的界面不用再画。 */
        @SubscribeEvent
        static void beforeHud(RenderGuiEvent.Pre event) {
            var mc = Minecraft.getInstance();
            if (!(mc.screen instanceof HMenuScreen menu)) return;
            if (!menu.skin.lacquer()) menu.stage.capture(mc.getMainRenderTarget());
            if (menu.stage.shown() != null) event.setCanceled(true);
        }
    }

    private final Stage stage = new Stage();
    private final MenuPage[] pages;
    private Skin skin = HMenuConfig.skin();
    private int page;
    private Popup popup;
    private boolean stale = true;
    private int age;
    /** 鼠标在设计稿上的位置，以及缓慢跟上来的光。 */
    private double mouseX = 960, mouseY = 540, lightX = 60, lightY = 60;
    private long drawnAt;
    private Board.Spot hovered;
    private Tip tip;
    private Popup.Entry hoveredEntry;
    private double dragX, dragY;
    private boolean dragging;

    private HMenuScreen(int page) {
        super(Component.translatable("screen.yuanxian.cultivation.title"));
        this.page = page;
        pages = new MenuPage[]{new SelfPage(this), new ArtPage(this), new WorldPage(this), new MapPage(this), new TrailPage(this), new BookPage(this)};
    }

    /** 打开上次看的那一页。 */
    public static void open() { Minecraft.getInstance().setScreen(new HMenuScreen(last)); }
    public static void trail() { Minecraft.getInstance().setScreen(new HMenuScreen(TRAIL)); }
    public static void map() { Minecraft.getInstance().setScreen(new HMenuScreen(MAP)); }
    /** 翻到天下页看一个人。 */
    public static void person(int id) {
        WorldPage.meet(id);
        Minecraft.getInstance().setScreen(new HMenuScreen(WORLD));
    }
    /** 到了要选突破方式的时候，直接摊开选项。 */
    public static void breakthroughs() {
        var menu = new HMenuScreen(SELF);
        ((SelfPage) menu.pages[SELF]).ask = true;
        Minecraft.getInstance().setScreen(menu);
    }

    Skin skin() { return skin; }
    double mouseX() { return mouseX; }
    double mouseY() { return mouseY; }
    <T extends MenuPage> T page(int index, Class<T> type) { return type.cast(pages[index]); }

    /** 内容变了，下一帧重排。 */
    void refresh() { stale = true; }
    void popup(Popup next) {
        popup = next;
        tip = null;
        hoveredEntry = null;
    }

    /** 鼠标没有被弹出的选单和按钮挡住。 */
    boolean free() { return popup == null && stage.shown() != null && stage.shown().at(mouseX, mouseY) == null; }

    /** 翻到天下页看一家宗门。 */
    void sect(int id) {
        WorldPage.look(id);
        go(WORLD);
    }

    /** 翻到手册里的一篇，比如 getting_started/alchemy。 */
    void article(String path) {
        ((BookPage) pages[BOOK]).read(Manual.page(path), null);
        go(BOOK);
    }

    /** 翻到地图页，并对准世界里的一处。 */
    void map(double x, double z) {
        ((MapPage) pages[MAP]).aim(x, z);
        go(MAP);
    }

    void go(int next) {
        if (next == page) return;
        pages[page].leave();
        page = last = next;
        popup(null);
        pages[page].open();
        stale = true;
        // 每翻一页，光从左上角重新扫过来。
        lightX = lightY = 60;
    }

    @Override protected void init() {
        pages[page].open();
        last = page;
        stale = true;
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float partial) { }

    @Override public void tick() {
        pages[page].tick();
        if (++age % 10 == 0) stale = true;
    }

    @Override public void removed() {
        pages[page].leave();
        for (var each : pages) if (each instanceof AutoCloseable open) {
            try { open.close(); } catch (Exception failure) { throw new IllegalStateException(failure); }
        }
        stage.close();
    }

    private void point() {
        var window = minecraft.getWindow();
        double scale = Ui.scale(window.getWidth(), window.getHeight());
        double px = minecraft.mouseHandler.xpos() * window.getWidth() / Math.max(1, window.getScreenWidth()),
                py = minecraft.mouseHandler.ypos() * window.getHeight() / Math.max(1, window.getScreenHeight());
        mouseX = (px - (window.getWidth() - Layers.WIDTH * scale) / 2) / scale;
        mouseY = (py - (window.getHeight() - Layers.HEIGHT * scale) / 2) / scale;
    }

    private Board compose() {
        var board = new Board(skin, page);
        pages[page].build(board, PanelContext.capture(minecraft, font));
        for (int i = 0; i < NAMES.length; i++) {
            int next = i;
            var spot = board.circle(skin.navX, skin.navY + i * skin.navStep, skin.navRadius).tip(NAMES[i]);
            if (i != page) spot.click(() -> go(next));
        }
        if (page != TRAIL && ClientFirstCrafts.hasReward()) {
            double x = skin.navX + 26, y = skin.navY + TRAIL * skin.navStep - 22;
            board.custom("due", (g, s) -> g.glow(Draw.circle(x, y, 7), "#f0705c", .95, 0, 0));
        }
        board.circle(skin.swapX, skin.swapY, 32).tip("换成" + skin.other().name).click(() -> {
            skin = skin.other();
            HMenuConfig.skin(skin);
            popup(null);
            lightX = lightY = 60;
        });
        return board;
    }

    @Override public void render(GuiGraphics g, int guiX, int guiY, float partial) {
        var window = minecraft.getWindow();
        int w = window.getWidth(), h = window.getHeight();
        if (w < 32 || h < 32) return;
        g.flush();
        point();
        long now = Util.getNanos();
        double dt = drawnAt == 0 ? 0 : Math.min(.1, (now - drawnAt) / 1e9);
        drawnAt = now;
        double ease = 1 - Math.exp(-dt * 7);
        lightX += (Math.clamp(mouseX, -200, 2120) - lightX) * ease;
        lightY += (Math.clamp(mouseY, -200, 1280) - lightY) * ease;
        stage.size(w, h);
        if (stale) {
            stale = false;
            stage.submit(compose());
        }
        var ui = new Ui(g, w, h);
        try {
            stage.light(lightX, lightY);
            pages[page].frame(ui);
            stage.view(pages[page].view());
            if (!stage.ready()) {
                ui.quad(Sprites.white().texture(), 0, 0, w, h, Sprites.white().u0(), Sprites.white().v0(), Sprites.white().u1(), Sprites.white().v1(), 0xc0080608);
                return;
            }
            var board = stage.shown();
            int texture = pages[board.page].texture();
            stage.draw(ui, board.page == MAP ? texture : 0, board.page == TRAIL ? texture : 0);
            board.draw(ui);
            hover(ui, board);
        } finally {
            ui.end();
        }
    }

    private void hover(Ui ui, Board board) {
        boolean over = popup != null && popup.inside(mouseX, mouseY);
        var spot = popup != null || dragging ? null : board.at(mouseX, mouseY);
        if (spot == null && popup == null && !dragging) spot = pages[page].over(mouseX, mouseY);
        if (spot != null && spot.click != null) {
            if (spot.round) ui.circle(spot.x + spot.w / 2, spot.y + spot.h / 2, spot.w / 2, 0x13ffffff);
            else ui.round(spot.x, spot.y, spot.w, spot.h, 8, 0x13ffffff);
        }
        if (popup != null) {
            RenderSystem.clear(256, Minecraft.ON_OSX);
            popup.draw(ui, board.skin, mouseX, mouseY);
            var entry = over ? popup.entry(popup.at(mouseX, mouseY)) : null;
            if (entry != hoveredEntry) {
                hoveredEntry = entry;
                tip = entry == null || entry.tip() == null ? null : entry.tip().get();
            }
            hovered = null;
        } else if (spot != hovered) {
            // 同一处重排之后，演示接着放，翻到哪儿也留着。
            var old = tip;
            boolean same = spot != null && hovered != null && spot.x == hovered.x && spot.y == hovered.y && spot.w == hovered.w && spot.h == hovered.h;
            hovered = spot;
            tip = spot == null || spot.tip == null ? null : spot.tip.get();
            if (tip != null && same && old != null) tip.follow(old);
        }
        if (tip == null) return;
        ui.flush();
        RenderSystem.clear(256, Minecraft.ON_OSX);
        tip.draw(ui, board.skin, mouseX, mouseY);
    }

    private static void click() { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1)); }

    @Override public boolean mouseClicked(double x, double y, int button) {
        point();
        if (popup != null) {
            var entry = popup.inside(mouseX, mouseY) ? popup.entry(popup.at(mouseX, mouseY)) : null;
            if (entry == null && popup.inside(mouseX, mouseY)) return true;
            if (entry != null && (!entry.enabled() || entry.click() == null)) return true;
            popup(null);
            if (entry != null) {
                click();
                entry.click().run();
            }
            stale = true;
            return true;
        }
        var board = stage.shown();
        if (board == null || board.page != page) return true;
        var fixed = button == 0 ? board.at(mouseX, mouseY) : null;
        if ((fixed == null || fixed.click == null) && pages[page].press(mouseX, mouseY, button)) {
            dragX = mouseX;
            dragY = mouseY;
            dragging = false;
            stale = true;
            return true;
        }
        if (fixed != null && fixed.click != null) {
            click();
            fixed.click.run();
            stale = true;
        }
        return true;
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        point();
        if (pages[page].drag(mouseX, mouseY, mouseX - dragX, mouseY - dragY)) {
            dragging = true;
            tip = null;
            hovered = null;
        }
        dragX = mouseX;
        dragY = mouseY;
        return true;
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        point();
        pages[page].release(mouseX, mouseY, button);
        dragging = false;
        stale = true;
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double sideways, double amount) {
        point();
        // 按住 Shift 时系统可能把滚轮记成横向。
        double by = amount != 0 ? amount : sideways;
        if (hasShiftDown() && tip != null) {
            tip.scroll -= (int) Math.signum(by) * 2;
            return true;
        }
        if (popup == null && pages[page].wheel(mouseX, mouseY, by)) stale = true;
        return true;
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (popup != null && key == GLFW.GLFW_KEY_ESCAPE) {
            popup(null);
            return true;
        }
        if (pages[page].key(key, scan, modifiers)) {
            stale = true;
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE || ClientCultivationKeyMappings.OPEN_PROFILE.matches(key, scan)) {
            onClose();
            return true;
        }
        if (StoryClient.JOURNAL.matches(key, scan)) {
            if (page == TRAIL) onClose();
            else go(TRAIL);
            return true;
        }
        if (key == GLFW.GLFW_KEY_Q || key == GLFW.GLFW_KEY_E) {
            click();
            go((page + (key == GLFW.GLFW_KEY_Q ? pages.length - 1 : 1)) % pages.length);
            return true;
        }
        return true;
    }

    @Override public boolean charTyped(char code, int modifiers) {
        if (pages[page].typed(code, modifiers)) stale = true;
        return true;
    }
}
