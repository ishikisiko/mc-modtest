package com.example.yuanxian.client.cultivation.panel;

import com.example.yuanxian.cultivation.fate.FateDefinition;
import com.example.yuanxian.aptitude.FateAptitudes;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;

/** Full, unshortened descriptions shared by result rows and awakening tooltips. */
public final class FatePresentation {
    private static final Set<String> DESCRIBED_SWITCHES = Set.of("jingang_adaptation", "phoenix", "everlasting",
            "opening_gift", "sect_kinship", "harm_immunity", "companion_sword", "sacred_heart", "beast_forms");
    private static final Set<String> ATTACK_FRACTIONS = Set.of("muster_fraction", "spear_wound_fraction",
            "fist_crash_fraction", "fist_boss_fraction");

    private FatePresentation() { }
    public static int color(int tier) {
        return switch (tier) {
            case 1 -> 0xff78ba94; case 2 -> 0xff79aade; case 3 -> 0xffbd9ce2;
            case 4 -> 0xffecad66; case 5 -> 0xffee8886; default -> PanelTheme.TEXT;
        };
    }
    private static Component aptitude(String effect, int points) {
        return Component.translatable("fate.yuanxian.effect." + effect).append(" +" + points);
    }
    public static String bonus(FateDefinition def) {
        for (var effect : def.effects().entrySet()) {
            if (effect.getKey().endsWith(FateAptitudes.SUFFIX))
                return aptitude(effect.getKey(), effect.getValue().intValue()).getString();
        }
        return "";
    }
    public static List<Component> description(FateDefinition def) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(def.translationKey()));
        lines.add(Component.translatable(def.descriptionKey()));
        for (var e : new TreeMap<>(def.effects()).entrySet()) {
            if (e.getKey().endsWith(FateAptitudes.SUFFIX)) {
                lines.add(aptitude(e.getKey(), e.getValue().intValue()));
                continue;
            }
            if (DESCRIBED_SWITCHES.contains(e.getKey())) continue;
            boolean ticks = e.getKey().endsWith("ticks") || e.getKey().endsWith("cooldown");
            String number=java.math.BigDecimal.valueOf(e.getValue()).stripTrailingZeros().toPlainString();
            String value = e.getKey().endsWith("initial_aptitude")?number+" 点"
                    : e.getKey().equals("crafting_mean_shift")?(e.getValue()>0?"+":"")+number
                    : e.getKey().equals("crafting_variance_multiplier")?"×"+number
                    : e.getKey().equals("spear_line_multiplier") || e.getKey().equals("fist_parry_limit") ? "×"+number
                    : e.getKey().endsWith("_targets") ? number+" 个"
                    : e.getKey().equals("muster_volleys") ? number+" 轮"
                    : e.getKey().equals("muster_target_hits") ? number+" 次"
                    : ATTACK_FRACTIONS.contains(e.getKey()) ? String.format(Locale.ROOT, "%.0f%%", e.getValue() * 100)
                    : e.getKey().endsWith("_range") ? number + " 格"
                    : ticks ? String.format(Locale.ROOT, "%.1fs", e.getValue() / 20)
                    : (e.getKey().endsWith("stacks") || e.getKey().endsWith("hits") || e.getKey().equals("air_dodge")) ? String.format(Locale.ROOT, "%.0f", e.getValue())
                    : e.getKey().endsWith("radius") ? String.format(Locale.ROOT, "%.1f", e.getValue())
                    : e.getKey().endsWith("strength") ? String.format(Locale.ROOT, "%.2f", e.getValue())
                    : String.format(Locale.ROOT, "%+.0f%%", e.getValue() * 100);
            lines.add(Component.translatable("fate.yuanxian.effect." + e.getKey()).append(": " + value));
        }
        return List.copyOf(lines);
    }
    /** 与觉醒选择页相同的完整说明，长文本会在视口内换行并缩放。 */
    public static void tooltip(net.minecraft.client.gui.GuiGraphics g, net.minecraft.client.gui.Font font,
            List<Component> content, int mouseX, int mouseY, int width, int height) {
        if (content.isEmpty()) return;
        int wrap = com.example.yuanxian.client.cultivation.AwakeningTooltipLayout.wrapWidth(width);
        var lines = font.split(join(content), wrap);
        int textHeight = lines.size() * 10 + 3;
        if (textHeight + 2 * com.example.yuanxian.client.cultivation.AwakeningTooltipLayout.PADDING > height - 2 * com.example.yuanxian.client.cultivation.AwakeningTooltipLayout.MARGIN) {
            lines = font.split(join(content), com.example.yuanxian.client.cultivation.AwakeningTooltipLayout.widestWrap(width));
            textHeight = lines.size() * 10 + 3;
        }
        int textWidth = lines.stream().mapToInt(font::width).max().orElse(1);
        var box = com.example.yuanxian.client.cultivation.AwakeningTooltipLayout.place(width, height, mouseX, mouseY, textWidth, textHeight);
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(box.x(), box.y(), box.right(), box.bottom(), 0xFE10191B);
        g.renderOutline(box.x(), box.y(), box.width(), box.height(), PanelTheme.JADE_DARK);
        g.pose().translate(box.x() + com.example.yuanxian.client.cultivation.AwakeningTooltipLayout.PADDING, box.y() + com.example.yuanxian.client.cultivation.AwakeningTooltipLayout.PADDING, 0);
        g.pose().scale((float)box.textScale(), (float)box.textScale(), 1);
        for (int i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), 0, i * 10 + (i == 0 ? 0 : 3),
                i == 0 ? PanelTheme.GOLD_BRIGHT : PanelTheme.TEXT, false);
        g.pose().popPose();
    }
    private static Component join(List<Component> lines) {
        var result = Component.empty();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) result.append("\n");
            result.append(lines.get(i));
        }
        return result;
    }

}
