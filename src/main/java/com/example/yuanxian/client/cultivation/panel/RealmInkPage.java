package com.example.yuanxian.client.cultivation.panel;

import com.example.yuanxian.client.cultivation.ClientCultivationKeyMappings;
import com.example.yuanxian.cultivation.CultivationRecovery;
import com.example.yuanxian.cultivation.data.AdvancementDefinition;
import com.example.yuanxian.cultivation.data.RealmStageDefinition;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Read-only paper page. All values come from PanelContext; actions remain in MeditationPage. */
final class RealmInkPage {
    private final RealmInkView view = new RealmInkView();
    private static final int LADDER_HEIGHT = 24;
    private static final int INFO_HEIGHT = 90;
    private int pointerX = -1, pointerY = -1;
    private boolean showDetails;

    void hidden() { view.hidden(); }
    void pointer(int x, int y) { pointerX = x; pointerY = y; }

    void renderOverlay(GuiGraphics g, PanelContext c, int mouseX, int mouseY) {
        if (!showDetails) return;
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(CultivationInkTheme.tr("details")));
        int root=c.profile().foundationQuality();
        if (root > 0) lines.add(Component.literal("筑基来源：" + com.example.yuanxian.cultivation.CultivationStats.foundationName(root)));
        if (c.profile().goldenCoreQuality() > 0) lines.add(Component.literal("金丹品质：" + com.example.yuanxian.cultivation.CultivationStats.goldenName(c.profile().goldenCoreQuality())));
        for (String line : MeditationPage.gainDetails(c)) lines.add(Component.literal(line));
        g.renderComponentTooltip(c.font(), lines, mouseX, mouseY);
    }

    int render(GuiGraphics g, PanelContext c, int x, int y, int width, int viewport) {
        RealmInkStyle style = RealmInkStyle.forRealm(c.profile().realmId().toString());
        ladder(g, c, x + 3, y + 4, width - 6);
        int top = y + LADDER_HEIGHT;
        if (width >= 330) {
            int left = (int) (width * .44), gap = 9;
            int height = Math.max(INFO_HEIGHT, viewport - LADDER_HEIGHT);
            view.render(g, c, style, x, top, left, height);
            g.fill(x + left + 3, top, x + left + 4, top + height, CultivationInkTheme.RULE);
            info(g, c, style, x + left + gap, top + (height - INFO_HEIGHT) / 2, width - left - gap);
            return LADDER_HEIGHT + height;
        }
        int figureHeight = Math.max(125, Math.min(170, viewport - LADDER_HEIGHT));
        view.render(g, c, style, x, top, width, figureHeight);
        g.fill(x + 3, top + figureHeight + 4, x + width - 3, top + figureHeight + 5, CultivationInkTheme.RULE);
        info(g, c, style, x + 3, top + figureHeight + 11, width - 6);
        return LADDER_HEIGHT + figureHeight + 11 + INFO_HEIGHT;
    }

    private static void ladder(GuiGraphics g, PanelContext c, int x, int y, int width) {
        List<RealmStageDefinition> stages = c.currentRealmStages();
        if (stages.isEmpty()) return;
        int current = -1;
        for (int i = 0; i < stages.size(); i++) if (stages.get(i).id().equals(c.profile().stageId())) current = i;
        g.fill(x, y + 2, x + width, y + 3, CultivationInkTheme.RULE);
        for (int i = 0; i < stages.size(); i++) {
            int center = x + width * (2 * i + 1) / (2 * stages.size());
            int color = i == current ? CultivationInkTheme.GOLD : i < current ? CultivationInkTheme.JADE : CultivationInkTheme.FAINT;
            if (i <= current) PanelTheme.diamond(g, center, y + 2, 2, color);
            else PanelTheme.hollowDiamond(g, center, y + 2, 2, color, CultivationInkTheme.PAPER);
            // Ordinals are visual positions only; the synchronized stage list decides their count/order.
            CultivationInkTheme.centered(g, c.font(), Integer.toString(i + 1), center - 8, y + 6, 16, false, color);
        }
    }

    private static void meter(GuiGraphics g, PanelContext c, String label, String value, double fraction,
                              int x, int y, int width, int color) {
        CultivationInkTheme.pair(g, c.font(), label, value, x, y, width, CultivationInkTheme.INK);
        CultivationInkTheme.bar(g, x, y + 12, width, fraction, color);
    }

    private void info(GuiGraphics g, PanelContext c, RealmInkStyle style, int x, int y, int width) {
        meter(g, c, CultivationInkTheme.tr(style.key() + ".progress"), c.progressValue(), c.progressFraction(),
                x, y, width, CultivationInkTheme.JADE);
        meter(g, c, CultivationInkTheme.tr(style.key() + ".stability"), c.stabilityValue(), c.stabilityFraction(),
                x, y + 20, width, CultivationInkTheme.GOLD);
        CultivationInkTheme.pair(g, c.font(), CultivationInkTheme.tr("power"), c.spiritualPowerValue(),
                x, y + 39, width, CultivationInkTheme.MUTED);
        showDetails = pointerX >= x && pointerX < x + width && pointerY >= y && pointerY < y + 50;
        int modeY = y + 55;
        if (c.study().isPresent()) {
            var study = c.study().orElseThrow();
            CultivationInkTheme.pair(g, c.font(),
                    c.text("screen.yuanxian.cultivation.study.title", c.techniqueName(study.techniqueId())),
                    PanelReadouts.studyPercent(study) + "%", x + 3, modeY, width - 6, CultivationInkTheme.JADE);
            CultivationInkTheme.bar(g, x + 3, modeY + 11, width - 6, PanelReadouts.studyFraction(study), CultivationInkTheme.GOLD);
            CultivationInkTheme.text(g, c.font(), c.text(PanelReadouts.studyGateKey(study), study.nextGatePoints(), study.gateStabilityCost()),
                    x + 3, modeY + 17, width - 6, CultivationInkTheme.MUTED);
            return;
        }
        if (c.meditation() != null && c.meditation().practice().isPresent()) {
            var id = c.meditation().practice().get();
            var spec = com.example.yuanxian.cultivation.growth.TechniqueGrowthRules.bundled().find(id).orElse(null);
            var progress = c.profile().learnedTechniques().get(id);
            CultivationInkTheme.text(g, c.font(), "闭关修习：" + c.techniqueName(id).getString(), x + 3, modeY, width - 6, CultivationInkTheme.JADE);
            if (spec != null && progress != null) {
                CultivationInkTheme.text(g, c.font(), Math.min(spec.cap(), progress.masteryPoints()) + " / " + spec.cap(),
                        x + 3, modeY + 13, width - 6, CultivationInkTheme.MUTED);
            }
            return;
        }

        AdvancementDefinition advancement = c.currentStage().flatMap(RealmStageDefinition::advancement).orElse(null);
        if (advancement == null) {
            if (!c.profile().awakened()) {
                CultivationInkTheme.text(g, c.font(), CultivationInkTheme.tr("initiation"),
                        x, modeY, width, CultivationInkTheme.MUTED);
            }
            return;
        }
        g.fill(x, modeY - 4, x + width, modeY - 3, CultivationInkTheme.RULE);
        CultivationInkTheme.text(g, c.font(),
                CultivationInkTheme.tr("next", c.stageName(advancement.targetRealm(), advancement.targetStage())),
                x, modeY, width, CultivationInkTheme.INK);
        String detail;
        if (!c.progressFull()) {
            detail = CultivationInkTheme.tr("progress_short");
        } else if (CultivationRecovery.canRestore(c.registries(), c.profile())) {
            detail = "按 " + ClientCultivationKeyMappings.START_ADVANCEMENT.getTranslatedKeyMessage().getString()
                    + " 恢复原境界";
        } else if (c.profile().stability() < advancement.requiredStability()) {
            detail = CultivationInkTheme.tr("stability_short");
        } else {
            return;
        }
        CultivationInkTheme.text(g, c.font(), detail, x, modeY + 13, width, CultivationInkTheme.MUTED);
    }
}
