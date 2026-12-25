package com.example.yuanxian.client.item;

import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.client.cultivation.panel.TechniquePreview;
import com.example.yuanxian.cultivation.TechniqueProgress;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.fate.FateReworkRules;
import com.example.yuanxian.cultivation.growth.TechniqueGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules;
import com.example.yuanxian.item.QualityPicker;
import com.example.yuanxian.item.TechniquePicker;
import com.example.yuanxian.network.TechniquePickerPayload;
import com.example.yuanxian.network.TechniquePickerPayload.Action;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

final class TechniquePickerScreen extends Screen {
    private static final int ROWS = 7;
    private static final int WIDTH = 308, HEIGHT = 224;
    private static final TechniqueGrowthRules RULES = TechniqueGrowthRules.bundled();
    private record Entry(ResourceLocation id, TechniqueDefinition definition, String name, int order,
                         String realm, String grade, String category, String school) {}

    private final Screen parent;
    private final List<Entry> catalogue = new ArrayList<>();
    private final List<Filter> filters = List.of(new Filter("境界", Entry::realm), new Filter("品阶", Entry::grade),
            new Filter("类别", Entry::category), new Filter("流派", Entry::school));
    private final List<Button> rows = new ArrayList<>(), stages = new ArrayList<>();
    private List<Entry> filtered = List.of();
    private Entry selected;
    private ItemStack manual = ItemStack.EMPTY;
    private TechniqueGrowthRules.Technique growth;
    private TechniqueProgress progress;
    private Button previous, next, take, learn, apply;
    private EditBox points;
    private int left, top, page;
    private String query = "", feedback = "";

    TechniquePickerScreen(Screen parent) {
        super(Component.literal("功法"));
        this.parent = parent;
        TechniquePickerPayload.Feedback.installReceiver(reply -> {
            if (Minecraft.getInstance().screen instanceof TechniquePickerScreen screen
                    && screen.selected != null && screen.selected.id().equals(reply.technique()))
                screen.feedback = reply.message();
        });
    }

    private void loadCatalogue() {
        var access = minecraft.level.registryAccess();
        var techniques = access.registryOrThrow(ModCultivationRegistries.TECHNIQUES);
        var realms = access.registryOrThrow(ModCultivationRegistries.REALMS);
        for (var id : techniques.keySet()) {
            var definition = techniques.get(id);
            var realm = definition.requirements().minimumRealm().map(realms::get).orElse(null);
            String school = definition.school().flatMap(key -> ModCultivationRegistries.school(access, key))
                    .map(value -> translated(value.translationKey())).orElse("无流派");
            catalogue.add(new Entry(id, definition, translated(definition.translationKey()),
                    realm == null ? -1 : realm.sortOrder(), realm == null ? "不限境界" : translated(realm.translationKey()),
                    translated("screen.yuanxian.cultivation.grade_name." + definition.grade()),
                    translated("screen.yuanxian.cultivation.technique_group." + definition.category().serializedName()), school));
        }
        catalogue.sort(Comparator.comparingInt(Entry::order).thenComparingInt(e -> e.definition().grade())
                .thenComparing(Entry::name));
    }

    private static String translated(String key) { return Component.translatable(key).getString(); }

    private Button button(String label, int x, int y, int width, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run())
                .bounds(left + x, top + y, width, 18).build());
    }

    @Override protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        if (catalogue.isEmpty()) loadCatalogue();
        rows.clear();
        stages.clear();
        var hint = Component.literal("搜索功法名称或 ID");
        var search = addRenderableWidget(new EditBox(font, left + 9, top + 8, 211, 17, hint));
        search.setHint(hint);
        search.setMaxLength(64);
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            filter();
        });
        button("返回取物器", 226, 7, 74, this::onClose);
        for (int i = 0; i < filters.size(); i++) filters.get(i).add(8 + i * 74);
        for (int i = 0; i < ROWS; i++) {
            int row = i;
            rows.add(button("", 8, 55 + i * 20, 139, () -> select(filtered.get(page * ROWS + row))));
        }
        previous = button("<", 8, 198, 34, () -> showPage(page - 1));
        next = button(">", 113, 198, 34, () -> showPage(page + 1));
        take = button("取秘籍", 154, 94, 70, () -> send(Action.MANUAL, 0));
        learn = button("直接学会", 228, 94, 72, () -> send(Action.LEARN, 0));
        for (int i = 0; i < RULES.stageNames().size(); i++) {
            int stage = i;
            stages.add(button(RULES.stageNames().get(i), 154 + i * 30, 136, 26,
                    () -> points.setValue(Integer.toString(growth.thresholds().get(stage)))));
        }
        points = addRenderableWidget(new EditBox(font, left + 155, top + 161, 69, 17, Component.literal("熟练度")));
        points.setMaxLength(7);
        points.setFilter(value -> value.matches("[0-9]{0,7}"));
        apply = button("应用", 230, 160, 70, () -> send(Action.MASTERY, Integer.parseInt(points.getValue())));
        points.setResponder(value -> apply.active = progress != null && growth != null
                && !value.isEmpty() && Integer.parseInt(value) <= growth.cap());
        if (filtered.isEmpty()) filter();
        else select(selected);
    }

    private final class Filter {
        private final String label;
        private final Function<Entry, String> field;
        private List<String> options;
        private int index;

        Filter(String label, Function<Entry, String> field) {
            this.label = label;
            this.field = field;
        }

        void add(int x) {
            options = catalogue.stream().map(field).distinct().toList();
            addRenderableWidget(Button.builder(Component.literal(text()), button -> {
                index = (index + 1) % (options.size() + 1);
                button.setMessage(Component.literal(text()));
                filter();
            }).bounds(left + x, top + 31, 70, 18).build());
        }
        String text() { return index == 0 ? "全部" + label : options.get(index - 1); }
        boolean matches(Entry entry) { return index == 0 || field.apply(entry).equals(text()); }
    }

    private void filter() {
        String key = query.strip().toLowerCase(Locale.ROOT);
        filtered = catalogue.stream().filter(e -> e.name().toLowerCase(Locale.ROOT).contains(key)
                        || e.id().toString().contains(key))
                .filter(e -> filters.stream().allMatch(f -> f.matches(e))).toList();
        showPage(0);
    }

    private void showPage(int index) {
        page = index;
        select(filtered.isEmpty() ? null : filtered.get(page * ROWS));
    }

    private void select(Entry entry) {
        selected = entry;
        feedback = "";
        previous.active = page > 0;
        next.active = (page + 1) * ROWS < filtered.size();
        for (int i = 0; i < ROWS; i++) {
            int index = page * ROWS + i;
            var row = rows.get(i);
            row.visible = index < filtered.size();
            if (!row.visible) continue;
            var option = filtered.get(index);
            String label = (option == selected ? "• " : "") + option.name();
            row.setMessage(Component.literal(font.plainSubstrByWidth(label, 132)));
        }
        manual = entry == null ? ItemStack.EMPTY : TechniquePicker.manual(minecraft.level.registryAccess(), entry.id());
        growth = entry == null ? null : TechniqueGrowth.definition(RULES, entry.id(), ignored -> entry.definition()).orElse(null);
        take.visible = learn.visible = entry != null;
        take.active = !manual.isEmpty();
        refreshProgress();
    }

    private TechniqueProgress currentProgress() {
        return selected == null ? null : ClientCultivationState.latest()
                .map(profile -> profile.learnedTechniques().get(selected.id())).orElse(null);
    }

    private void refreshProgress() {
        progress = currentProgress();
        learn.active = selected != null && progress == null && !selected.id().equals(FateReworkRules.HEART_ID);
        learn.setMessage(Component.literal(progress == null ? "直接学会" : "已学会"));
        boolean editable = progress != null && growth != null;
        for (var stage : stages) stage.visible = editable;
        points.visible = apply.visible = editable;
        if (editable) points.setValue(Long.toString(Math.min(progress.masteryPoints(), growth.cap())));
    }

    private void send(Action action, int value) {
        PacketDistributor.sendToServer(new TechniquePickerPayload(selected.id(), action, value));
    }

    @Override public void tick() {
        if (minecraft.player == null || !minecraft.player.isAlive() || !QualityPicker.held(minecraft.player)) {
            minecraft.setScreen(null);
        } else if (!Objects.equals(progress, currentProgress())) {
            refreshProgress();
        }
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (dy > 0 && previous.active) showPage(page - 1);
        else if (dy < 0 && next.active) showPage(page + 1);
        else return super.mouseScrolled(x, y, dx, dy);
        return true;
    }

    private void line(GuiGraphics g, String text, int y) {
        g.drawString(font, font.plainSubstrByWidth(text, 146), left + 154, top + y, 0xffe5d5af, false);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        renderBackground(g, mouseX, mouseY, delta);
        g.fill(left - 2, top - 2, left + WIDTH + 2, top + HEIGHT + 2, 0xff786346);
        g.fill(left, top, left + WIDTH, top + HEIGHT, 0xff252823);
        for (var widget : renderables) widget.render(g, mouseX, mouseY, delta);
        if (selected == null) {
            g.drawCenteredString(font, "没有匹配的功法", width / 2, top + 106, 0xffe5d5af);
            return;
        }
        int pages = (filtered.size() + ROWS - 1) / ROWS;
        g.drawCenteredString(font, (page + 1) + " / " + pages, left + 77, top + 203, 0xffe5d5af);
        g.renderItem(manual, left + 154, top + 54);
        g.drawString(font, font.plainSubstrByWidth(selected.name(), 126), left + 174, top + 58, 0xffffe0a0, false);
        line(g, String.join("  ", selected.realm(), selected.grade(), selected.category(), selected.school()), 77);
        if (progress != null && growth != null) {
            line(g, RULES.stageNames().get(growth.stage(progress.masteryPoints())) + "  熟练度 "
                    + progress.masteryPoints() + "/" + growth.cap(), 120);
            if (!points.getValue().isEmpty() && Integer.parseInt(points.getValue()) > growth.cap())
                line(g, "熟练度上限为 " + growth.cap(), 186);
        } else if (selected.id().equals(FateReworkRules.HEART_ID)) {
            line(g, "由厚土圣胎传承。", 120);
        }
        line(g, feedback, 202);
        for (int i = 0; i < rows.size(); i++) {
            if (!rows.get(i).isMouseOver(mouseX, mouseY)) continue;
            var entry = filtered.get(page * ROWS + i);
            if (hasAltDown() || !TechniquePreview.show(g, List.of(entry.id()), mouseX, mouseY))
                g.renderComponentTooltip(font, List.of(Component.literal(entry.name()), Component.literal(entry.id().toString())),
                        mouseX, mouseY);
            return;
        }
        if (!manual.isEmpty() && mouseX >= left + 154 && mouseX < left + 170 && mouseY >= top + 54 && mouseY < top + 70)
            g.renderTooltip(font, manual, mouseX, mouseY);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
