package com.example.yuanxian.client.story;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.NpcFateCards;
import com.example.yuanxian.client.cultivation.panel.NpcFateLayout;
import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import com.example.yuanxian.npc.MentorPage;
import com.example.yuanxian.npc.NpcDialogueDetails;
import com.example.yuanxian.sim.fate.NpcFateRoll;
import com.example.yuanxian.sim.runtime.player.SectTournamentRuntime;
import com.example.yuanxian.client.portrait.PortraitTextures;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.npc.NpcDialogueIntent;
import com.example.yuanxian.npc.NpcDialogueOptions;
import com.example.yuanxian.npc.NpcDialoguePayload;
import com.example.yuanxian.story.net.StoryDialoguePayload;
import com.example.yuanxian.story.net.StoryIntentPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** A conversation and character sheet sharing the same NPC and one server-issued page. */
public final class NpcDialogueScreen extends Screen {
    private StoryDialoguePayload page;
    private static final ResourceLocation LANDSCAPE =
            ResourceLocation.fromNamespaceAndPath("yuanxian", "textures/gui/story/dialogue_landscape.png");
    private static final int ROW = 13;
    private static final int PAPER = 0xfff3e8cd;

    enum Section {
        TECHNIQUES("功法"), ATTRIBUTES("属性"), FATES("天赋");
        final String label;
        Section(String label) { this.label = label; }
    }

    private NpcFateRoll fates;
    private NpcDialogueDetails details;
    private MentorPage mentorship;
    private final NpcFateCards fateCards = new NpcFateCards();
    private final UUID entity;
    private final int person;
    private final ClientLevel world;
    private final LocalPlayer viewer;
    private final List<NpcScrollButton> buttons = new ArrayList<>();
    private final List<NpcScrollButton> behindDialog = new ArrayList<>();
    private StoryLayout.Rect roll, speech;
    private StoryLayout.Dossier dossier;
    private NpcTechniqueBook techniques;
    StoryLayout.Rect detailBody;
    private List<FormattedCharSequence> speechRows = List.of();
    private boolean detailsOpen, awaitingReply;
    private String tab = Section.TECHNIQUES.label;
    private String focus = "";
    private int firstRow;
    private MentorPage.Action confirmation;
    private StoryLayout.Rect dialog, prompt;
    private List<FormattedCharSequence> promptRows;
    private int promptScroll;
    private int speechScroll, detailScroll, contentHeight;
    private boolean closeSent;
    private boolean dismissing;

    private NpcDialogueScreen(NpcDialoguePayload payload, NpcEntity npc) {
        super(Component.literal(payload.page().title()));
        applyPage(payload);
        entity = npc.getUUID();
        person = npc.ledgerPersonId();
        world = Minecraft.getInstance().level; viewer = Minecraft.getInstance().player;
    }

    private void applyPage(NpcDialoguePayload payload) {
        page = payload.page();
        fates = payload.fates();
        details = payload.details();
        mentorship = payload.mentorship();
        detailsOpen = !mentorship.openTab().isBlank()
                && mentorship.rows().stream().anyMatch(row -> row.tab().equals(mentorship.openTab()));
        tab = detailsOpen ? mentorship.openTab() : Section.TECHNIQUES.label;
        focus = mentorship.focus();
        confirmation = null;
        firstRow = detailScroll = speechScroll = 0;
        closeSent = awaitingReply = false;
    }
    public static void install() {
        NpcDialoguePayload.installReceiver(NpcDialogueScreen::receive);
        NeoForge.EVENT_BUS.addListener(NpcDialogueScreen::onClientTick);
        NeoForge.EVENT_BUS.addListener(NpcDialogueScreen::logout);
    }
    private static NpcEntity npc(int id) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.player.isAlive() || mc.player.isSpectator()) return null;
        return mc.level.getEntity(id) instanceof NpcEntity n && n.isAlive() && !n.isRemoved()
                && !n.combatEngaged() && n.distanceToSqr(mc.player) <= 100 ? n : null;
    }
    private boolean valid() {
        var mc = Minecraft.getInstance(); var npc = npc(page.entityId());
        return mc.level == world && mc.player == viewer && npc != null
                && npc.getUUID().equals(entity) && npc.ledgerPersonId() == person;
    }
    private static void receive(NpcDialoguePayload payload) {
        var mc = Minecraft.getInstance(); var page = payload.page(); var npc = npc(page.entityId());
        if (npc == null) return;
        if (mc.screen instanceof NpcDialogueScreen open) {
            if (open.valid() && open.entity.equals(npc.getUUID())) {
                open.applyPage(payload);
                open.rebuildWidgets();
            } else {
                open.dismiss(); mc.setScreen(new NpcDialogueScreen(payload, npc));
            }
        } else if (mc.screen == null) mc.setScreen(new NpcDialogueScreen(payload, npc));
    }
    private static void onClientTick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().screen instanceof NpcDialogueScreen open && !open.valid()) open.dismiss();
    }
    private static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (Minecraft.getInstance().screen instanceof NpcDialogueScreen open) open.dismiss();
    }
    @Override protected void init() {
        font = PanelFonts.get();
        int w = Math.min(560, width - 16);
        roll = new StoryLayout.Rect((width - w) / 2, height - 104, w, 94);
        int left = roll.x() + 72, right = roll.right() - 13;
        speech = new StoryLayout.Rect(left, roll.y() + 27, right - left, 36);
        speechRows = wrap(page.lines(), speech.width());
        speechScroll = StoryLayout.scroll(speechScroll, speechRows.size() * ROW, speech.height());

        buttons.clear();
        behindDialog.clear();
        techniques = null;
        if (detailsOpen) {
            detailWidgets();
            return;
        }
        addRenderableWidget(new NpcScrollButton(roll.x() + 15, roll.bottom() - 26, 44, 17,
                "详情", true, button -> showDetails(true, Section.TECHNIQUES)));
        var options = page.options();
        var widths = options.stream().map(option -> font.width(CultivationInkTheme.book(option.text()))).toList();
        var replies = StoryLayout.replies(speech, widths, !options.isEmpty() && options.getLast().id().equals("close"));
        for (int i = 0; i < options.size(); i++) {
            var option = options.get(i);
            var rect = replies.get(i);
            var button = new NpcScrollButton(rect.x(), rect.y(), rect.width(), rect.height(),
                    option.text(), false, pressed -> choose(option.id()));
            button.active = !awaitingReply || option.id().equals("close");
            if (font.split(button.getMessage(), rect.width() - 8).size() > 2)
                button.setTooltip(Tooltip.create(button.getMessage()));
            buttons.add(addRenderableWidget(button));
        }
    }

    private void detailWidgets() {
        int stats = details.attributes().size() + (mentorship.specialty().isBlank() ? 0 : 1);
        var base = StoryLayout.dossier(width, height, stats);
        var names = new ArrayList<String>();
        for (var section : Section.values()) {
            if (section != Section.ATTRIBUTES || !base.sidebar()) names.add(section.label);
        }
        mentorship.rows().stream().map(MentorPage.Row::tab).distinct().forEach(names::add);
        if (!names.contains(tab)) tab = Section.TECHNIQUES.label;
        var labels = names.stream().map(name -> name.equals(Section.TECHNIQUES.label)
                ? name + " " + details.techniques().size() : name).toList();
        var tabs = StoryLayout.tabs(base, labels.stream().map(label -> font.width(CultivationInkTheme.book(label))).toList());
        dossier = tabs.dossier();
        detailBody = dossier.body();
        for (int i = 0; i < names.size(); i++) {
            String next = names.get(i);
            control(tabs.buttons().get(i), labels.get(i), tab.equals(next), true, () -> openTab(next));
        }
        control(tabs.back(), "返回交谈", false, true, this::onClose);
        if (tab.equals(Section.ATTRIBUTES.label)) {
            contentHeight = statHeight();
        } else if (tab.equals(Section.FATES.label)) {
            contentHeight = fates == null ? ROW : NpcFateLayout.height(detailBody.width() - 5);
        } else {
            var offers = mentorship.rows().stream().filter(row -> row.tab().equals(tab)).toList();
            techniques = new NpcTechniqueBook(PanelContext.capture(minecraft, font), details, dossier, offers, focus, firstRow);
            var choices = techniques.choices();
            for (int i = 0; i < choices.size(); i++) {
                var action = choices.get(i);
                control(techniques.button(i), action.label(), i == choices.size() - 1 && action.enabled(),
                        action.enabled() && !awaitingReply, () -> request(action));
            }
            if (confirmation != null) confirmationWidgets();
            return;
        }
        detailScroll = StoryLayout.scroll(detailScroll, contentHeight, detailBody.height());
    }

    private void control(StoryLayout.Rect area, String label, boolean marked, boolean enabled, Runnable press) {
        var button = new NpcScrollButton(area.x(), area.y(), area.width(), area.height(), label, marked, b -> press.run());
        button.active = enabled;
        if (font.width(button.getMessage()) > area.width() - 8) button.setTooltip(Tooltip.create(button.getMessage()));
        if (confirmation == null) addRenderableWidget(button);
        else behindDialog.add(button);
    }

    private void request(MentorPage.Action action) {
        if (!action.enabled() || awaitingReply) return;
        if (action.confirm().isBlank()) {
            choose(action.id());
            return;
        }
        confirmation = action;
        promptScroll = 0;
        firstRow = techniques.first();
        rebuildWidgets();
    }

    private void confirmationWidgets() {
        int w = Math.min(width - 32, 310);
        promptRows = wrap(List.of(confirmation.confirm()), w - 28);
        int h = Math.min(height - 32, Math.max(100, 70 + promptRows.size() * ROW));
        dialog = new StoryLayout.Rect((width - w) / 2, (height - h) / 2, w, h);
        prompt = new StoryLayout.Rect(dialog.x() + 14, dialog.y() + 30, w - 28, h - 70);
        promptScroll = StoryLayout.scroll(promptScroll, promptRows.size() * ROW, prompt.height());
        addRenderableWidget(new NpcScrollButton(dialog.right() - 152, dialog.bottom() - 32, 64, 21,
                "取消", false, button -> onClose()));
        var action = confirmation;
        addRenderableWidget(new NpcScrollButton(dialog.right() - 82, dialog.bottom() - 32, 70, 21,
                "确认", true, button -> choose(action.id())));
    }

    void showDetails(boolean open, Section next) {
        detailsOpen = open;
        openTab(next.label);
    }

    private void openTab(String next) {
        if (!tab.equals(next)) {
            firstRow = detailScroll = 0;
            focus = mentorship.focus();
        }
        tab = next;
        confirmation = null;
        rebuildWidgets();
    }

    private List<FormattedCharSequence> wrap(List<String> paragraphs, int width) {
        var lines = new ArrayList<FormattedCharSequence>();
        for (String paragraph : paragraphs) {
            lines.addAll(font.split(CultivationInkTheme.book(paragraph), Math.max(1, width - 6)));
        }
        return List.copyOf(lines);
    }

    private void choose(String option) {
        if (option.equals("close")) { closeConversation(); return; }
        if (awaitingReply) return;
        if (!valid()) { dismiss(); return; }
        // Trials and lessons can start without a reply. Do not send "close" for the nonce being used.
        awaitingReply = true;
        if (option.startsWith("mentor_")) dismiss();
        PacketDistributor.sendToServer(new NpcDialogueIntent(new StoryIntentPayload(page.entityId(), page.nonce(), option)));
        if (dismissing) return;
        for (int i = 0; i < buttons.size(); i++) buttons.get(i).active = page.options().get(i).id().equals("close");
        if (option.equals("trade") || option.equals("story") || option.equals("sect_office") || option.equals(NpcDialogueOptions.FIGHT_CONFIRM)
                || option.equals(SectTournamentRuntime.NEXT_BOUT)) dismiss();
    }

    private void sendClose() {
        if (!closeSent && !dismissing && minecraft != null && minecraft.getConnection() != null) {
            closeSent = true;
            PacketDistributor.sendToServer(new NpcDialogueIntent(new StoryIntentPayload(page.entityId(), page.nonce(), "close")));
        }
    }

    private void dismiss() {
        dismissing = true;
        if (Minecraft.getInstance().screen == this) Minecraft.getInstance().setScreen(null);
    }

    private void closeConversation() { sendClose(); super.onClose(); }

    @Override public void onClose() {
        if (confirmation != null) {
            confirmation = null;
            rebuildWidgets();
        } else if (detailsOpen) showDetails(false, Section.TECHNIQUES);
        else closeConversation();
    }

    @Override public void removed() { sendClose(); super.removed(); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && confirmation == null && techniques != null) {
            String next = techniques.clicked(x, y);
            if (next != null) {
                firstRow = techniques.first();
                focus = next;
                rebuildWidgets();
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (confirmation != null) {
            promptScroll = StoryLayout.scroll(promptScroll - (int)Math.round(vertical * ROW * 2),
                    promptRows.size() * ROW, prompt.height());
            return true;
        }
        if (techniques != null) return techniques.scroll((int)x, (int)y, vertical);
        if (detailsOpen && detailBody.contains((int)x, (int)y)) {
            detailScroll = StoryLayout.scroll(detailScroll - (int)Math.round(vertical * ROW * 2), contentHeight, detailBody.height());
            return true;
        }
        if (!detailsOpen && speech.contains((int)x, (int)y)) {
            speechScroll = StoryLayout.scroll(speechScroll - (int)Math.round(vertical * ROW * 2),
                    speechRows.size() * ROW, speech.height());
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (key != GLFW.GLFW_KEY_PAGE_UP && key != GLFW.GLFW_KEY_PAGE_DOWN
                && key != GLFW.GLFW_KEY_HOME && key != GLFW.GLFW_KEY_END)
            return super.keyPressed(key, scan, modifiers);
        if (confirmation != null) promptScroll = byKey(key, promptScroll, promptRows.size() * ROW, prompt.height());
        else if (techniques != null) techniques.page(key);
        else if (detailsOpen) detailScroll = byKey(key, detailScroll, contentHeight, detailBody.height());
        else speechScroll = byKey(key, speechScroll, speechRows.size() * ROW, speech.height());
        return true;
    }

    static int byKey(int key, int position, int content, int visible) {
        int step = Math.max(ROW, visible - ROW);
        int next = switch (key) {
            case GLFW.GLFW_KEY_HOME -> 0;
            case GLFW.GLFW_KEY_END -> content;
            case GLFW.GLFW_KEY_PAGE_UP -> position - step;
            default -> position + step;
        };
        return StoryLayout.scroll(next, content, visible);
    }

    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!detailsOpen) {
            g.fillGradient(0, height * 2 / 3, width, height, 0x000f1d19, 0x64121c19);
            drawRoll(g);
            return;
        }
        var sheet = dossier.sheet();
        // 演示模型和物品都写深度。确认时把整张人物页移到弹窗和按钮后面。
        if (confirmation != null) {
            g.pose().pushPose();
            g.pose().translate(0, 0, -400);
        }
        g.fill(0, 0, width, height, 0x76101c1a);
        g.fill(sheet.x() + 3, sheet.y() + 4, sheet.right() + 3, sheet.bottom() + 4, 0x60111a17);
        CultivationInkTheme.paper(g, sheet.x(), sheet.y(), sheet.width(), sheet.height());
        int artWidth = Math.min(260, dossier.description().width());
        int artHeight = Math.min(detailBody.height() / 2, artWidth / 2);
        int right = sheet.right() - 5, bottom = sheet.bottom() - 5;
        g.blit(LANDSCAPE, right - artWidth, bottom - artHeight, artWidth, artHeight, 0, 0, 256, 128, 256, 128);
        g.fillGradient(right - artWidth, bottom - artHeight, right, bottom, CultivationInkTheme.PAPER, 0x71e9e2ce);
        g.fill(detailBody.x(), detailBody.y() - 5, detailBody.right(), detailBody.y() - 4, CultivationInkTheme.RULE);
        drawIdentity(g);
        if (confirmation != null) {
            techniques.draw(g, -1, -1);
            for (var button : behindDialog) button.render(g, -1, -1, partialTick);
            g.flush();
            g.pose().popPose();
            g.fill(0, 0, width, height, 0x96101c1a);
            CultivationInkTheme.paper(g, dialog.x(), dialog.y(), dialog.width(), dialog.height());
            CultivationInkTheme.title(g, font, confirmation.label(), prompt.x(), dialog.y() + 10, prompt.width());
            drawRows(g, prompt, promptRows, promptScroll);
        }
    }

    private void drawIdentity(GuiGraphics g) {
        var r = dossier.identity();
        g.fillGradient(r.x(), r.y(), r.right(), r.bottom(), 0xff31554f, 0xff193c3a);
        g.renderOutline(r.x() + 2, r.y() + 2, r.width() - 4, r.height() - 4, 0xff8f926c);
        int size = dossier.sidebar() ? Math.min(76, r.height() - statHeight() - 51) : 30;
        int px = r.x() + (dossier.sidebar() ? (r.width() - size) / 2 : 7);
        int py = r.y() + (dossier.sidebar() ? 11 : 4);
        g.fillGradient(px, py, px + size, py + size, 0xff94af9a, 0xff4a6b61);
        g.renderOutline(px - 2, py - 2, size + 4, size + 4, 0xffcebb89);
        PortraitTextures.draw(g, page.portrait(), px, py, size);
        String role = (NpcProdigyLabel.visible(page.entityId()) ? "天骄 · " : "") + page.role();
        if (dossier.sidebar()) {
            CultivationInkTheme.centered(g, font, page.name(), r.x() + 5, py + size + 6, r.width() - 10, true, PAPER);
            CultivationInkTheme.centered(g, font, role, r.x() + 5, py + size + 22, r.width() - 10, false, 0xffded19e);
            g.fill(r.x() + 10, py + size + 36, r.right() - 10, py + size + 37, 0xff88916f);
            int inset = r.width() < 120 ? 6 : 10;
            drawStats(g, r.x() + inset, py + size + 40, r.width() - inset * 2, true);
        } else {
            int nameWidth = r.width() - 55;
            if (!mentorship.specialty().isBlank()) {
                int extra = Math.min(nameWidth / 2, font.width(CultivationInkTheme.book(mentorship.specialty())));
                CultivationInkTheme.text(g, font, mentorship.specialty(), r.right() - extra - 9, py + 3, extra, PAPER);
                nameWidth -= extra + 6;
            }
            g.drawString(font, CultivationInkTheme.fit(font, page.name(), nameWidth, true), px + 38, py + 1, PAPER, false);
            CultivationInkTheme.text(g, font, role, px + 38, py + 17, r.width() - 55, 0xffded19e);
        }
    }

    private void drawRoll(GuiGraphics g) {
        int x = roll.x(), y = roll.y(), right = roll.right(), bottom = roll.bottom();
        g.fill(x + 2, y + 5, right + 2, bottom + 3, 0x6017150f);
        g.fillGradient(x + 4, y + 2, right - 4, bottom - 2, PAPER, 0xffe5d4ad);
        int artWidth = Math.min(270, roll.width() * 3 / 5);
        g.blit(LANDSCAPE, right - 5 - artWidth, y + 3, artWidth, roll.height() - 6, 0, 0, 256, 128, 256, 128);
        g.fill(x + 7, y + 3, x + 66, bottom - 3, 0xff2c4b4b);
        for (int fiber = x + 10; fiber < x + 66; fiber += 3)
            g.fill(fiber, y + 5, fiber + 1, bottom - 5, 0x206b8c7b);
        g.renderOutline(x + 9, y + 4, 55, roll.height() - 8, 0xffaa976c);
        g.fillGradient(x + 14, y + 8, x + 60, y + 63, 0xff759786, 0xff334f4b);
        PortraitTextures.draw(g, page.portrait(), x + 10, y + 7, 54);
        roller(g, x, y, bottom);
        roller(g, right - 8, y, bottom);

        int titleWidth = Math.min(speech.width() * 3 / 5, font.width(CultivationInkTheme.brush(page.name())));
        CultivationInkTheme.title(g, font, page.name(), speech.x(), y + 8, titleWidth);
        int roleX = NpcProdigyLabel.draw(g, font, page.entityId(), speech.x() + titleWidth + 7, y + 11);
        CultivationInkTheme.text(g, font, page.role(), roleX, y + 12, speech.right() - roleX, 0xff8d4d40);
        g.fill(speech.x(), bottom - 31, speech.right(), bottom - 30, 0xffb6a580);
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

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (confirmation != null) return;
        if (!detailsOpen) {
            drawRows(g, speech, speechRows, speechScroll);
            return;
        }
        if (techniques != null) {
            techniques.draw(g, mouseX, mouseY);
            return;
        }
        var r = detailBody;
        boolean over = r.contains(mouseX, mouseY);
        fateCards.reset();
        g.enableScissor(r.x(), r.y(), r.right(), r.bottom());
        if (tab.equals(Section.ATTRIBUTES.label)) {
            drawStats(g, r.x() + 5, r.y() - detailScroll, r.width() - 15, false);
        } else if (fates != null) {
            fateCards.draw(g, font, world.registryAccess(), fates, r.x(), r.y() - detailScroll,
                    r.width() - 5, over ? mouseX : -1, over ? mouseY : -1);
        } else {
            CultivationInkTheme.text(g, font, "暂无天赋记录", r.x(), r.y() + 4, r.width(), CultivationInkTheme.MUTED);
        }
        g.disableScissor();
        scrollbar(g, r, detailScroll, contentHeight);
        fateCards.tooltip(g, font, mouseX, mouseY, width, height);
    }

    private int statHeight() {
        int h = mentorship.specialty().isBlank() ? 0 : 20;
        for (var stat : details.attributes()) h += StoryLayout.statPitch(height) + (stat.fraction() < 0 ? 0 : 6);
        return h;
    }

    private void drawStats(GuiGraphics g, int x, int y, int w, boolean dark) {
        for (var stat : details.attributes()) {
            String value = stat.value();
            if (stat.fraction() >= 0 && font.width(value) > w * 2 / 3) value = value.replace(" / ", "/");
            CultivationInkTheme.pair(g, font, stat.label(), value, x, y, w, dark ? PAPER : CultivationInkTheme.INK);
            if (stat.fraction() >= 0) {
                int color = stat.label().equals("气血") ? 0xffce8163 : 0xff70bdc2;
                g.fill(x, y + 12, x + w, y + 15, dark ? 0xff577367 : 0xffcfc9b4);
                g.fill(x, y + 12, x + Math.round(w * stat.fraction()), y + 15, color);
                y += 6;
            }
            y += StoryLayout.statPitch(height);
        }
        String specialty = mentorship.specialty();
        if (!specialty.isBlank()) {
            int color = dark ? PAPER : CultivationInkTheme.INK;
            g.fill(x, y, x + w, y + 1, dark ? 0xff88916f : CultivationInkTheme.RULE);
            int split = specialty.lastIndexOf(' ');
            if (split > 0) CultivationInkTheme.pair(g, font, specialty.substring(0, split),
                    specialty.substring(split + 1), x, y + 5, w, color);
            else CultivationInkTheme.text(g, font, specialty, x, y + 5, w, color);
        }
    }

    private void drawRows(GuiGraphics g, StoryLayout.Rect r, List<FormattedCharSequence> rows, int scroll) {
        g.enableScissor(r.x(), r.y(), r.right(), r.bottom());
        int first = scroll / ROW;
        int end = Math.min(rows.size(), (scroll + r.height() + ROW - 1) / ROW);
        for (int i = first; i < end; i++)
            g.drawString(font, rows.get(i), r.x(), r.y() + i * ROW - scroll, CultivationInkTheme.INK, false);
        g.disableScissor();
        scrollbar(g, r, scroll, rows.size() * ROW);
    }

    static void scrollbar(GuiGraphics g, StoryLayout.Rect r, int scroll, int content) {
        if (content <= r.height()) return;
        int knob = Math.max(5, r.height() * r.height() / content);
        int y = r.y() + scroll * (r.height() - knob) / (content - r.height());
        g.fill(r.right() - 2, r.y(), r.right() - 1, r.bottom(), CultivationInkTheme.RULE);
        g.fill(r.right() - 3, y, r.right(), y + knob, CultivationInkTheme.JADE);
    }
}
