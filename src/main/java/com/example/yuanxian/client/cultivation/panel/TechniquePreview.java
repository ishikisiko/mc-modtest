package com.example.yuanxian.client.cultivation.panel;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.combat.TechniqueDemo;
import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.client.cultivation.panel.TechniqueReading.Source;
import com.example.yuanxian.client.story.StoryLayout;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.TechniqueProgress;
import com.example.yuanxian.cultivation.study.ManualStacks;
import com.example.yuanxian.exploration.treasure.TechniqueFragmentItem;
import com.example.yuanxian.item.BasicBreathingManualItem;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.item.TechniqueManualItem;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

import static com.example.yuanxian.client.cultivation.panel.CultivationInkTheme.*;

/** 一次悬停只保留一页排版和一段演示。换页、关闭界面或移开鼠标即释放。 */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class TechniquePreview {
    public static final String ATLAS_TAG = "yuanxian_technique_atlas";
    public static final String TIP_TAG = "yuanxian_tip";
    private static final int LINE = 12;
    private static final int PAD = 7;
    private static final int STATS_WIDTH = 196;
    private static final String QUEST_TECHNIQUE = "yuanxian_technique/";
    private static TechniquePreview current;
    private static List<ResourceLocation> questBooks = List.of();
    private static boolean visible;

    private final Screen screen;
    private final List<ResourceLocation> choices;
    private final Source source;
    private final int comprehension;
    private int selected;
    private ResourceLocation id;
    private TechniqueDefinition definition;
    private TechniqueProgress progress;
    private TechniqueDemo demo;
    private long start;
    private Page page;
    private int scroll;

    private TechniquePreview(Screen screen, List<ResourceLocation> choices, Source source, int comprehension) {
        this.screen = screen;
        this.choices = List.copyOf(choices);
        this.source = source;
        this.comprehension = comprehension;
    }

    public static void quest(ItemStack stack, List<String> tags) {
        questBooks = questChoices(stack, tags);
    }

    private static List<ResourceLocation> questChoices(ItemStack stack, List<String> tags) {
        // 来源章用剑、枪等实物做图标，一项可能对应数门功法。图鉴章直接读取秘籍组件。
        var books = tags.stream().filter(tag -> tag.startsWith(QUEST_TECHNIQUE))
                .map(tag -> ResourceLocation.tryBuild(YuanxianMod.MOD_ID, tag.substring(QUEST_TECHNIQUE.length())))
                .filter(java.util.Objects::nonNull).toList();
        var level = Minecraft.getInstance().level;
        if (books.isEmpty() && level != null && stack.getItem() instanceof TechniqueManualItem)
            return TechniqueManualItem.technique(stack, level.registryAccess()).map(List::of).orElse(List.of());
        return books;
    }

    /** 在任务弹窗自身的图层上绘制。打开的图鉴已经在播演示，标题旁只补数值。 */
    public static void questTitle(GuiGraphics g, ItemStack stack, List<String> tags, int mouseX, int mouseY,
                                  int panelRight, boolean playing) {
        if (Screen.hasAltDown()) return;
        int anchor = playing && panelRight + 8 + STATS_WIDTH <= g.guiWidth() ? panelRight - 6 : mouseX;
        show(g, questChoices(stack, tags), playing ? Source.OPEN_ATLAS : Source.CATALOGUE, 0, anchor, mouseY);
    }

    /** 图鉴打开条目时沿用同一门功法的演示，播放进度和悬浮窗分开。 */
    public static TechniqueDemo manualDemo(ItemStack stack) {
        var c = PanelContext.capture(Minecraft.getInstance(), PanelFonts.get());
        var key = TechniqueManualItem.technique(stack, c.registries()).orElse(null);
        if (key == null) return null;
        var learned = c.profile() == null ? null : c.profile().learnedTechniques().get(key);
        return c.technique(key).map(d -> TechniqueTiles.demo(c, key, d, learned)).orElse(null);
    }

    @SubscribeEvent
    public static void beforeScreen(ScreenEvent.Render.Pre event) {
        visible = false;
        questBooks = List.of();
    }

    @SubscribeEvent
    public static void afterScreen(ScreenEvent.Render.Post event) {
        // 名称已经绘在图上时，FTB 不再发送文字提示。
        if (!visible && !questBooks.isEmpty() && !Screen.hasAltDown())
            show(event.getGuiGraphics(), questBooks, event.getMouseX(), event.getMouseY());
        questBooks = List.of();
        if (!visible) current = null;
    }

    @SubscribeEvent
    public static void closed(ScreenEvent.Closing event) {
        current = null;
        visible = false;
        questBooks = List.of();
    }

    @SubscribeEvent
    public static void itemTooltip(RenderTooltipEvent.Pre event) {
        var stack = event.getItemStack();
        var books = questBooks;
        questBooks = List.of();
        // 原版高级信息、其他模组附注以及任务编辑信息仍可按 Alt 查阅。
        if (Screen.hasAltDown()) return;
        if (!books.isEmpty() && stack.isEmpty()
                && show(event.getGraphics(), books, event.getX(), event.getY())) {
            event.setCanceled(true);
            return;
        }
        if (stack.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var registries = mc.level.registryAccess();
        Source source = Source.MANUAL;
        ResourceLocation technique;
        if (stack.getItem() instanceof BasicBreathingManualItem) {
            technique = ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID;
        } else if (stack.getItem() instanceof TechniqueFragmentItem) {
            technique = stack.get(ModDataComponents.TECHNIQUE.get());
            if (technique == null || !TechniqueFragmentItem.eligible(technique,
                    ModCultivationRegistries.technique(registries, technique).orElse(null))) return;
            source = Source.FRAGMENT;
        } else if (stack.getItem() instanceof TechniqueManualItem) {
            technique = TechniqueManualItem.technique(stack, registries).orElse(null);
            if (technique == null) return;
        } else return;
        if (show(event.getGraphics(), List.of(technique), source, ManualStacks.comprehension(stack),
                event.getX(), event.getY())) event.setCanceled(true);
    }

    public static boolean show(GuiGraphics g, List<ResourceLocation> choices, int x, int y) {
        return show(g, choices, Source.CATALOGUE, 0, x, y);
    }

    private static boolean show(GuiGraphics g, List<ResourceLocation> choices, Source source, int points, int x, int y) {
        var mc = Minecraft.getInstance();
        if (choices.isEmpty() || mc.screen == null || mc.level == null || mc.player == null) return false;
        if (current == null || current.screen != mc.screen || current.source != source
                || current.comprehension != points || !current.choices.equals(choices))
            current = new TechniquePreview(mc.screen, choices, source, points);
        var c = PanelContext.capture(mc, PanelFonts.get());
        var id = choices.get(current.selected);
        var definition = c.technique(id).orElse(null);
        if (definition == null) return false;
        var learned = c.profile() == null ? null : c.profile().learnedTechniques().get(id);
        if (!id.equals(current.id) || definition != current.definition || !java.util.Objects.equals(current.progress, learned)) {
            current.id = id;
            current.definition = definition;
            current.progress = learned;
            current.page = null;
            current.scroll = 0;
            current.demo = source == Source.OPEN_ATLAS ? null : TechniqueTiles.demo(c, id, definition, learned);
            current.start = Util.getMillis();
        }
        visible = true;
        current.draw(g, c, x, y);
        return true;
    }

    @SubscribeEvent
    public static void scroll(ScreenEvent.MouseScrolled.Pre event) {
        if (current == null || current.screen != event.getScreen() || !visible || !Screen.hasShiftDown()
                || current.page == null || current.page.overflow() == 0 || event.getScrollDeltaY() == 0) return;
        int step = (int) Math.copySign(Math.ceil(Math.abs(event.getScrollDeltaY()) * 2), event.getScrollDeltaY());
        current.scroll = Math.clamp(current.scroll - step, 0, current.page.overflow());
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void browse(ScreenEvent.KeyPressed.Pre event) {
        if (current == null || current.screen != event.getScreen() || !visible || current.choices.size() <= 1) return;
        int key = event.getKeyCode();
        if (key != GLFW.GLFW_KEY_LEFT && key != GLFW.GLFW_KEY_RIGHT) return;
        current.selected = Math.floorMod(current.selected + (key == GLFW.GLFW_KEY_RIGHT ? 1 : -1), current.choices.size());
        event.setCanceled(true);
    }

    record Placement(int x, int y, int width) {}
    static Placement place(int screenWidth, int screenHeight, int mouseX, int mouseY, int cardHeight, Source source) {
        int width = Math.min(source == Source.OPEN_ATLAS ? STATS_WIDTH : 248, screenWidth / 2 - 14);
        int x = mouseX + 10 + width <= screenWidth - 4 ? mouseX + 10 : mouseX - 10 - width;
        int y = Math.clamp(mouseY - 14, 4, Math.max(4, screenHeight - 4 - cardHeight));
        return new Placement(Math.clamp(x, 4, screenWidth - width - 4), y, width);
    }

    private record Row(FormattedCharSequence text, int color) {}
    private record Page(TechniqueReading reading, List<Row> rows, int capacity, int height, int stageHeight,
                        int width, int screenHeight, Object snapshot, Font font, boolean expanded) {
        int overflow() { return rows.size() - capacity; }
    }

    private Page layout(PanelContext c, int width, int height, Object snapshot, boolean expanded) {
        var reading = TechniqueReading.read(c, id, definition, source, comprehension, expanded);
        var rows = new ArrayList<Row>();
        for (var line : reading.lines()) {
            for (String text : StoryLayout.readingLines(line.text(), width - PAD * 2 - 5, c.font()::width))
                rows.add(new Row(book(text).getVisualOrderText(), line.color()));
        }
        int fixed = (demo == null ? PAD : 37) + 20 + (choices.size() > 1 ? LINE : 0);
        int stage = demo == null ? 0 : Math.clamp(height / 4, 54, 104);
        int capacity = Math.min(rows.size(), Math.max(1, (height - 8 - fixed - stage) / LINE));
        int total = fixed + stage + capacity * LINE;
        return new Page(reading, rows, capacity, total, stage, width, height, snapshot, c.font(), expanded);
    }

    private void draw(GuiGraphics g, PanelContext c, int mouseX, int mouseY) {
        var font = c.font();
        var snapshot = ClientCultivationState.snapshot().orElse(null);
        boolean expanded = Screen.hasShiftDown();
        int width = place(g.guiWidth(), g.guiHeight(), mouseX, mouseY, 0, source).width();
        if (page != null && page.expanded() != expanded) scroll = 0;
        if (page == null || page.width() != width || page.screenHeight() != g.guiHeight()
                || page.snapshot() != snapshot || page.font() != font || page.expanded() != expanded) {
            page = layout(c, width, g.guiHeight(), snapshot, expanded);
            scroll = Math.min(scroll, page.overflow());
        }
        var position = place(g.guiWidth(), g.guiHeight(), mouseX, mouseY, page.height(), source);
        int x = position.x(), y = position.y(), right = x + width, bottom = y + page.height();
        var reading = page.reading();
        var grade = PanelAssets.grade(definition.grade());
        // FTB 在绘制提示前把整个着色器的透明度设为 0.8，纸面下会透出任务名称。
        float[] oldColor = RenderSystem.getShaderColor().clone();
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        try {
            g.setColor(1, 1, 1, 1);
            g.fill(x + 2, y + 3, right + 2, bottom + 2, 0x59000000);
            g.fillGradient(x, y, right, bottom, 0xfffaf5e7, 0xffe8dfc6);
            g.renderOutline(x, y, width, page.height(), 0xff314e43);
            g.fill(x + 1, y + 1, x + 3, bottom - 1, grade.color());
            int top = y + PAD;
            if (demo != null) {
                PanelAssets.draw(g, TechniqueTiles.icon(c, id), x + PAD, y + 6, 22);
                title(g, font, reading.title(), x + 33, y + 8, width - 40);
                text(g, font, reading.kind(), x + 33, y + 20, width - 40, grade.text());
                top = y + 33;
            }
            if (choices.size() > 1) {
                centered(g, font, (selected + 1) + "/" + choices.size() + " · 左右键换书",
                        x + PAD, top, width - 2 * PAD, false, JADE);
                top += LINE;
            }
            if (demo != null) {
                demo.draw(g, x + PAD, top, width - 2 * PAD, page.stageHeight(), (Util.getMillis() - start) / 50.0);
                top += page.stageHeight() + 4;
            }
            int body = top;
            for (int i = 0; i < page.capacity(); i++) {
                var row = page.rows().get(scroll + i);
                g.drawString(font, row.text(), x + PAD, body + LINE * i, row.color(), false);
            }
            if (page.overflow() > 0) {
                int length = page.capacity() * LINE - 2;
                int knob = Math.max(5, length * page.capacity() / page.rows().size());
                int at = body + scroll * (length - knob) / page.overflow();
                g.fill(right - 6, body, right - 4, body + length, RULE);
                g.fill(right - 6, at, right - 4, at + knob, JADE);
            }
            String hint = !expanded ? "Shift 详情" : page.overflow() > 0 ? "滚轮翻阅" : "";
            g.fill(x + PAD, bottom - 19, right - PAD, bottom - 18, RULE);
            int hintWidth = font.width(book(hint));
            text(g, font, reading.status(), x + PAD, bottom - 14, width - 2 * PAD - hintWidth - 3, reading.statusColor());
            g.drawString(font, book(hint), right - PAD - hintWidth, bottom - 14, MUTED, false);
        } finally {
            g.flush();
            g.setColor(oldColor[0], oldColor[1], oldColor[2], oldColor[3]);
            g.pose().popPose();
        }
    }
}
