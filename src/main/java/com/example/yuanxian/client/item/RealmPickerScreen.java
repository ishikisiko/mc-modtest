package com.example.yuanxian.client.item;

import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.client.hud.HealthBarLayout;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.CultivationStats;
import com.example.yuanxian.item.QualityPicker;
import com.example.yuanxian.item.RealmPicker;
import com.example.yuanxian.item.RealmPicker.Choice;
import com.example.yuanxian.item.RealmPicker.Option;
import com.example.yuanxian.network.RealmPickerPayload;
import com.example.yuanxian.stats.CultivationStatsRules;
import com.example.yuanxian.stats.StatsRules;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

final class RealmPickerScreen extends Screen {
    private static final int WIDTH = 304, ROW = 22;
    private static final List<String> LABELS = List.of("筑基", "结丹", "结婴", "化神");
    private static final List<List<String>> ROUTES = List.of(
            List.of(CultivationStats.foundationName(1), CultivationStats.foundationName(2),
                    CultivationStats.foundationName(3), CultivationStats.foundationName(4)),
            List.of(CultivationStats.goldenName(1), CultivationStats.goldenName(2), CultivationStats.goldenName(3)),
            List.of("下品·凝婴丹", "中品·炼妖丹", "上品·斩心魔"),
            List.of("下品·守婴渡劫", "中品·三雷后散婴", "上品·散尽渡劫"));

    private final Screen parent;
    private final int[] grades = new int[ROUTES.size()];
    private List<Option> options;
    private CultivationProfile profile;
    private Choice current, pending;
    private Option selected;
    private int left, top, rows;
    private String feedback = "", preview = "";

    RealmPickerScreen(Screen parent) {
        super(Component.literal("我的境界"));
        this.parent = parent;
        RealmPickerPayload.Feedback.installReceiver(reply -> {
            if (Minecraft.getInstance().screen instanceof RealmPickerScreen screen && reply.selection().equals(screen.pending)) {
                screen.pending = null;
                screen.feedback = reply.message();
                screen.rebuildWidgets();
            }
        });
    }

    @Override protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - 204) / 2;
        if (options == null) options = RealmPicker.options(minecraft.level.registryAccess());
        button("返回取物器", 222, 6, 74, this::onClose);
        profile = ClientCultivationState.latest().orElse(null);
        if (profile == null) return;
        var snapshot = RealmPicker.current(options, profile);
        if (!snapshot.equals(current)) {
            current = snapshot;
            if (current.slot() < 0) return;
            selected = options.get(current.slot());
            var rules = CultivationStatsRules.bundled();
            grades[0] = current.foundation() == 0 ? rules.defaultFoundation() : current.foundation();
            grades[1] = current.golden() == 0 ? rules.defaultGolden() : current.golden();
            grades[2] = Math.max(1, current.nascent());
            grades[3] = Math.max(1, current.spirit());
        }
        if (current.slot() < 0) return;
        rows = Math.max(0, selected.order());
        var apply = button(profile.awakened() ? "应用修改" : "觉醒并应用", 144, 6, 74, this::apply);
        apply.active = pending == null && !selected.unawakened() && !selection().equals(current.through(selected.order()));
        addStages();
        for (int i = 0; i < rows; i++) addRoutes(i);
        var key = StatsRules.bundled().playerKey(selected.realm().toString(), selected.stage().id().toString());
        var body = CultivationStatsRules.bundled().at(key, grades[0], grades[1], grades[2], grades[3]);
        preview = "基础属性    生命 " + HealthBarLayout.number(body.health()) + "    攻击 " + HealthBarLayout.number(body.attack())
                + "    防御 " + HealthBarLayout.number(body.defense()) + "    灵力 " + body.power();
    }

    private void addStages() {
        var realms = options.stream().map(Option::realm).distinct().toList();
        for (int i = 0; i < realms.size(); i++) {
            var id = realms.get(i);
            var first = options.stream().filter(option -> option.realm().equals(id) && !option.unawakened())
                    .findFirst().orElseThrow();
            var original = options.get(current.slot());
            boolean chosen = selected.realm().equals(id);
            option(Component.translatable(first.realmKey()).getString(), 8, 30, i, realms.size(), chosen,
                    () -> selected = id.equals(original.realm()) ? original : first);
        }
        var stages = options.stream().filter(option -> option.realm().equals(selected.realm()))
                .filter(option -> !profile.awakened() || !option.unawakened()).toList();
        String realm = Component.translatable(selected.realmKey()).getString();
        for (int i = 0; i < stages.size(); i++) {
            var stage = stages.get(i);
            String name = Component.translatable(stage.stage().translationKey()).getString();
            if (name.startsWith(realm)) name = name.substring(realm.length());
            option(name, 8, 52, i, stages.size(), selected == stage, () -> selected = stage);
        }
    }

    private void addRoutes(int row) {
        var routes = ROUTES.get(row);
        for (int i = 0; i < routes.size(); i++) {
            int grade = i + 1;
            option(routes.get(i), 40, 78 + row * ROW, i, routes.size(), grades[row] == grade, () -> grades[row] = grade);
        }
    }

    private Button button(String label, int x, int y, int width, Runnable click) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> click.run())
                .bounds(left + x, top + y, width, 18).build());
    }

    private void option(String label, int start, int y, int index, int count, boolean chosen, Runnable select) {
        int span = WIDTH - start - 5;
        int x = start + span * index / count;
        int end = start + span * (index + 1) / count;
        var button = button(label, x, y, end - x - 3, () -> {
            if (chosen) return;
            select.run();
            feedback = "";
            rebuildWidgets();
        });
        button.active = pending == null;
        if (chosen) button.setMessage(Component.literal(label).withStyle(ChatFormatting.GOLD, ChatFormatting.UNDERLINE));
    }

    private Choice selection() {
        return new Choice(selected.slot(), grades[0], grades[1], grades[2], grades[3]).through(selected.order());
    }

    private void apply() {
        pending = selection();
        PacketDistributor.sendToServer(new RealmPickerPayload(current, pending));
        feedback = "正在提交修改…";
        rebuildWidgets();
    }

    @Override public void tick() {
        if (minecraft.player == null || !QualityPicker.canEdit(minecraft.player)) {
            minecraft.setScreen(null);
            return;
        }
        var latest = ClientCultivationState.latest().orElse(null);
        if (latest != null && latest != profile) {
            profile = latest;
            if (!RealmPicker.current(options, latest).equals(current)) rebuildWidgets();
        }
    }

    private String status() {
        if (!feedback.isEmpty() || profile == null || selected == null || current.slot() == selected.slot()) return feedback;
        if (!profile.awakened()) return "觉醒时会学会基础吐纳。";
        long progress = selected.progressAfter(profile);
        int stability = selected.stabilityAfter(profile);
        if (progress < profile.cultivationProgress() || stability < profile.stability())
            return "新阶段的上限较低，应用后修为 " + progress + "，稳定度 " + stability + "。";
        return "";
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        renderBackground(g, mouseX, mouseY, delta);
        int statsY = top + 82 + rows * ROW;
        String status = status();
        int bottom = statsY + (status.isEmpty() ? 17 : 32);
        g.fill(left - 2, top - 2, left + WIDTH + 2, bottom + 2, 0xff786346);
        g.fill(left, top, left + WIDTH, bottom, 0xff252823);
        for (var widget : renderables) widget.render(g, mouseX, mouseY, delta);
        if (profile == null || current.slot() < 0) {
            g.drawString(font, profile == null ? "正在读取修炼档案…" : "当前境界没有可用的数值。", left + 9, top + 11, 0xffe5d5af, false);
            return;
        }
        var stage = options.get(current.slot()).stage();
        g.drawString(font, Component.literal("当前：").append(Component.translatable(stage.translationKey())),
                left + 9, top + 11, 0xffe5d5af, false);
        for (int row = 0; row < rows; row++)
            g.drawString(font, LABELS.get(row), left + 10, top + 83 + row * ROW, 0xffe5d5af, false);
        g.drawString(font, preview, left + 9, statsY, 0xffe5d5af, false);
        if (!status.isEmpty()) g.drawString(font, status, left + 9, statsY + 15, 0xffc5c6b7, false);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
