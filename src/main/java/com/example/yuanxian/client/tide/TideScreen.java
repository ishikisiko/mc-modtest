package com.example.yuanxian.client.tide;

import com.example.yuanxian.client.cultivation.panel.PanelFonts;
import com.example.yuanxian.tide.TideViewFrame;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

final class TideScreen extends Screen {
    private static final ResourceLocation PENNANT = texture("pennant");
    private static final ResourceLocation JADE = texture("jade");
    private static final ResourceLocation GATE = texture("gate");
    private static final int CREAM = 0xFFF5ECD0, GOLD = 0xFFFFD496, JADE_INK = 0xFFC4E5D3, CORAL = 0xFFFFB49B;
    private final TideViewFrame original;
    private Button action;

    TideScreen(TideViewFrame original) {
        super(Component.literal("州城兽潮"));
        this.original = original;
    }

    private static ResourceLocation texture(String stem) {
        return ResourceLocation.fromNamespaceAndPath("yuanxian", "textures/gui/beast_tide/" + stem + ".png");
    }

    private boolean warning() { return original.phase() == TideViewFrame.Phase.WARNING; }
    private float paperScale() { return Math.min(1.12F, Math.min((width - 18) / 154F, (height - 14) / 192F)); }
    private int paperTop() { return (height - (int)(192 * paperScale())) / 2; }
    private int disc() { return Math.min(226, Math.min(width - 12, height - 12)); }

    @Override protected void init() {
        action = addRenderableWidget(new LinkButton(warning() ? "定位防线" : "合上关令", button -> {
            var current = TideClient.latest(original);
            if (warning() && current != null && current.live()) TideClient.locate(current);
            onClose();
        }));
        positionAction();
    }

    private void positionAction() {
        float scale = paperScale();
        int centre = warning() ? 9 + (int)(77 * scale) : width / 2;
        int y = warning() ? paperTop() + (int)(154 * scale) : height / 2 + disc() * 23 / 100;
        action.setPosition(centre - action.getWidth() / 2, y);
    }

    @Override public void tick() {
        var current = TideClient.latest(original);
        if (current == null || current.phase() != original.phase()) onClose();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (TideClient.KEY.matches(key, scanCode)) { onClose(); return true; }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        var frame = TideClient.latest(original);
        if (frame == null || frame.phase() != original.phase()) return;
        g.fill(0, 0, width, height, warning() ? 0x22201518 : 0x4D152521);
        if (warning()) pennant(g, PanelFonts.get(), frame, 9, paperTop(), paperScale(), true);
        else report(g, frame);
        positionAction();
        super.render(g, mx, my, partial);
    }

    @Override public void renderBackground(GuiGraphics g, int x, int y, float tick) {}

    static void pennant(GuiGraphics g, Font font, TideViewFrame f, int x, int y, float s, boolean opened) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(s, s, 1);
        g.blit(PENNANT, 0, 0, 0, 0, 154, 192, 154, 192);
        g.blit(GATE, 65, 25, 24, 24, 0F, 0F, 32, 32, 32, 32);
        centered(g, font, f.city(), 77, 54, 110, GOLD, 1);
        centered(g, font, "兽潮预警", 77, 69, 110, CREAM, 1.5F);
        String countdown = f.trial() ? "试演 · 到场开打" : f.days() == 0 ? "已到来袭日" : f.days() + " 个修炼日后";
        centered(g, font, countdown, 77, 96, 110, GOLD, 1.14F);
        centered(g, font, "集合点：城外防线", 77, 116, 110, CREAM, 1);
        centered(g, font, "第 " + f.leaderWave() + " 波出现首领", 77, 134, 110, GOLD, 1);
        if (!opened) centered(g, font, TideClient.KEY.getTranslatedKeyMessage().getString() + " 查看军帖",
                77, 157, 113, CREAM, 1);
        g.pose().popPose();
    }

    static void badge(GuiGraphics g, Font font, TideViewFrame f, int x, int y, int size) {
        disc(g, x, y, size);
        int mid = x + size / 2, limit = size * 64 / 100;
        String title = f.phase() == TideViewFrame.Phase.BATTLE
                ? "第 " + f.wave() + " / " + f.waves() + " 波" : outcome(f);
        centered(g, font, title, mid, y + size / 2 - 9, limit, CREAM, 1);
        String detail = f.phase() == TideViewFrame.Phase.BATTLE ? "城防 " + f.wall() + "/" + f.wallMax()
                : TideClient.KEY.getTranslatedKeyMessage().getString() + " 查看";
        centered(g, font, detail, mid, y + size / 2 + 4, limit, GOLD, .89F);
    }

    private void report(GuiGraphics g, TideViewFrame f) {
        int size = disc(), mid = width / 2, y = (height - size) / 2;
        disc(g, (width - size) / 2, y, size);
        int top = y + size * 28 / 100, limit = size * 61 / 100;
        int spacing = Math.max(8, size * 6 / 100);
        var font = PanelFonts.get();
        centered(g, font, f.city(), mid, top, limit, JADE_INK, 1);
        boolean fighting = f.phase() == TideViewFrame.Phase.BATTLE;
        String title = fighting ? "第 " + f.wave() + " / " + f.waves() + " 波" : outcome(f);
        centered(g, font, title, mid, top + spacing, limit, f.phase() == TideViewFrame.Phase.LOST ? CORAL : CREAM,
                Math.min(1.45F, size / 128F));
        int row = top + 3 * spacing;
        if (fighting) {
            centered(g, font, "城防 " + f.wall() + " / " + f.wallMax(), mid, row, limit, GOLD, 1);
            centered(g, font, "本波还剩 " + f.remaining() + " 只", mid, row + spacing, limit, JADE_INK, 1);
            centered(g, font, "守军 " + f.guards() + " / " + f.guardLimit() + " 人", mid, row + 2 * spacing, limit, JADE_INK, 1);
        } else {
            centered(g, font, "城防 " + f.wall() + " / " + f.wallMax(), mid, row, limit, JADE_INK, 1);
            if (f.reputation() > 0) {
                centered(g, font, "江湖声望 +" + f.reputation(), mid, row + spacing, limit, GOLD, 1);
            } else if (f.days() > 0) {
                centered(g, font, "修缮还需 " + f.days() + " 个修炼日", mid, row + spacing, limit, GOLD, 1);
            }
            if (f.rank() > 0) centered(g, font, "城镇繁荣 " + f.rank() + " 级", mid, row + 2 * spacing, limit, JADE_INK, 1);
        }
    }

    private static String outcome(TideViewFrame f) {
        return switch (f.phase()) {
            case WON -> "兽潮已击退";
            case LOST -> "守城失败";
            case STOPPED -> f.trial() ? "试演已结束" : "兽潮已中止";
            default -> "";
        };
    }

    private static void disc(GuiGraphics g, int x, int y, int size) {
        g.blit(JADE, x, y, size, size, 0F, 0F, 226, 226, 226, 226);
    }

    private static void centered(GuiGraphics g, Font font, String text, int x, int y, int max, int color, float scale) {
        scale = Math.min(scale, Math.max(1, max) / (float)Math.max(1, font.width(text)));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawCenteredString(font, text, 0, 0, color);
        g.pose().popPose();
    }

    private static final class LinkButton extends Button {
        LinkButton(String label, OnPress press) {
            super(0, 0, 78, 16, Component.literal(label), press, DEFAULT_NARRATION);
        }

        @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
            var font = PanelFonts.get();
            int mid = getX() + getWidth() / 2, y = getY() + 3;
            int color = isHoveredOrFocused() ? 0xFFFFE8B9 : CREAM;
            g.drawCenteredString(font, getMessage(), mid, y, color);
            int half = font.width(getMessage()) / 2;
            g.fill(mid - half, y + 10, mid + half, y + 11, color);
        }
    }
}
