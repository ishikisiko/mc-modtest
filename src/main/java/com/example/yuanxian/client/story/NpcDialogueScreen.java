package com.example.yuanxian.client.story;

import com.example.yuanxian.client.cultivation.panel.CultivationInkTheme;
import com.example.yuanxian.client.cultivation.panel.NpcFateCards;
import com.example.yuanxian.client.cultivation.panel.NpcFateLayout;
import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.client.cultivation.panel.PanelFonts;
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

/** A bottom-anchored conversation with an independent read-only detail sheet. */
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
    private final NpcFateCards fateCards = new NpcFateCards();
    private final UUID entity;
    private final int person;
    private final ClientLevel world;
    private final LocalPlayer viewer;
    private final List<NpcScrollButton> buttons = new ArrayList<>();
    private StoryLayout.Rect roll, speech;
    private StoryLayout.Dossier dossier;
    private NpcTechniqueBook techniques;
    StoryLayout.Rect detailBody;
    private List<FormattedCharSequence> speechRows = List.of();
    private boolean detailsOpen, awaitingReply;
    private Section section = Section.TECHNIQUES;
    private int speechScroll, detailScroll, contentHeight;
    private boolean closeSent;
    private boolean dismissing;

    private NpcDialogueScreen(NpcDialoguePayload payload, NpcEntity npc) {
        super(Component.literal(payload.page().title()));
        this.page = payload.page();
        this.fates = payload.fates();
        this.details = payload.details();
        entity = npc.getUUID();
        person = npc.ledgerPersonId();
        world = Minecraft.getInstance().level; viewer = Minecraft.getInstance().player;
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
                open.page = page;
                open.fates = payload.fates();
                open.details = payload.details();
                open.closeSent = false;
                open.awaitingReply = false;
                open.speechScroll = 0;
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
        techniques = null;
        if (detailsOpen) {
            detailWidgets();
            return;
        }
        addRenderableWidget(new NpcScrollButton(roll.x() + 15, roll.bottom() - 26, 44, 17,
                "详情", true, button -> showDetails(true, section)));
        int count = page.options().size();
        if (count > 0) {
            int choiceWidth = Math.min(101, (right - left - (count - 1) * 3) / count);
            for (int i = 0; i < count; i++) {
                var option = page.options().get(i);
                int x = option.id().equals("close") && i == count - 1 ? right - choiceWidth : left + i * (choiceWidth + 3);
                var button = new NpcScrollButton(x, roll.bottom() - 28, choiceWidth, 24,
                        option.text(), false, pressed -> choose(option.id()));
                button.active = !awaitingReply || option.id().equals("close");
                if (font.split(button.getMessage(), choiceWidth - 8).size() > 2)
                    button.setTooltip(Tooltip.create(button.getMessage()));
                buttons.add(addRenderableWidget(button));
            }
        }
    }

    private void detailWidgets() {
        dossier = StoryLayout.dossier(width, height, details.attributes().size());
        detailBody = dossier.body();
        if (dossier.sidebar() && section == Section.ATTRIBUTES) section = Section.TECHNIQUES;
        int x = detailBody.x();
        int y = detailBody.y() - 27;
        for (var next : Section.values()) {
            if (next == Section.ATTRIBUTES && dossier.sidebar()) continue;
            String label = next == Section.TECHNIQUES ? "功法 " + details.techniques().size() : next.label;
            int buttonWidth = Math.min(78, Math.max(47, font.width(CultivationInkTheme.book(label)) + 18));
            addRenderableWidget(new NpcScrollButton(x, y, buttonWidth, 19, label, section == next,
                    button -> showDetails(true, next)));
            x += buttonWidth + 4;
        }
        addRenderableWidget(new NpcScrollButton(detailBody.right() - 64, y, 64, 19,
                "返回交谈", false, button -> showDetails(false, section)));
        if (section == Section.TECHNIQUES)
            techniques = new NpcTechniqueBook(PanelContext.capture(minecraft, font), details, dossier);
        contentHeight = switch (section) {
            case ATTRIBUTES -> statHeight();
            case TECHNIQUES -> 0;
            case FATES -> fates == null ? ROW : NpcFateLayout.height(detailBody.width() - 5);
        };
        detailScroll = StoryLayout.scroll(detailScroll, contentHeight, detailBody.height());
    }

    void showDetails(boolean open, Section next) {
        if (!detailsOpen || section != next) detailScroll = 0;
        detailsOpen = open;
        section = next;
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
        PacketDistributor.sendToServer(new NpcDialogueIntent(new StoryIntentPayload(page.entityId(), page.nonce(), option)));
        awaitingReply = true;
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
        if (detailsOpen) showDetails(false, section);
        else closeConversation();
    }

    @Override public void removed() { sendClose(); super.removed(); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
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
        if (techniques != null) techniques.page(key);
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
            drawStats(g, r.x() + 10, py + size + 40, r.width() - 20, true);
        } else {
            g.drawString(font, CultivationInkTheme.fit(font, page.name(), r.width() - 55, true), px + 38, py + 1, PAPER, false);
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
        if (section == Section.ATTRIBUTES) {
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
        int h = 0;
        for (var stat : details.attributes()) h += stat.fraction() < 0 ? 16 : 22;
        return h;
    }

    private void drawStats(GuiGraphics g, int x, int y, int w, boolean dark) {
        for (var stat : details.attributes()) {
            CultivationInkTheme.pair(g, font, stat.label(), stat.value(), x, y, w, dark ? PAPER : CultivationInkTheme.INK);
            if (stat.fraction() >= 0) {
                int color = stat.label().equals("气血") ? 0xffce8163 : 0xff70bdc2;
                g.fill(x, y + 12, x + w, y + 15, dark ? 0xff577367 : 0xffcfc9b4);
                g.fill(x, y + 12, x + Math.round(w * stat.fraction()), y + 15, color);
                y += 6;
            }
            y += 16;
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
