package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.client.combat.ClientCombatKeyMappings;
import com.example.yuanxian.client.combat.ClientSkillBindings;
import com.example.yuanxian.client.combat.ClientSwordSpirit;
import com.example.yuanxian.client.cultivation.ClientCultivationIntentSender;
import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.client.cultivation.panel.TechniqueFacts;
import com.example.yuanxian.client.cultivation.panel.TechniqueTiles;
import com.example.yuanxian.client.hmenu.Skin.Node;
import com.example.yuanxian.client.hmenu.Skin.Tech;
import com.example.yuanxian.combat.SkillBindingRules;
import com.example.yuanxian.combat.SkillBindingRules.Kind;
import com.example.yuanxian.combat.SkillBindings;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.definition.BasicCombat;
import com.example.yuanxian.combat.elemental.ElementalCombos;
import com.example.yuanxian.combat.network.SkillBindingPayload;
import com.example.yuanxian.combat.runtime.AirMovementRules;
import com.example.yuanxian.combat.session.SwordLesson;
import com.example.yuanxian.cultivation.data.HeartMethod.Slot;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.RealmDefinition;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.fate.ability.FateAbilityDefinition;
import com.example.yuanxian.cultivation.fate.FateReworkRules;
import com.example.yuanxian.cultivation.fate.SwordSpiritNetwork;
import com.example.yuanxian.cultivation.network.MeditationIntentAction;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import com.example.yuanxian.equipment.immortal.ArmorSetEquipment;
import com.example.yuanxian.equipment.immortal.ArmorSetRules;
import com.example.yuanxian.exploration.treasure.FragmentFocusPayload;
import com.example.yuanxian.exploration.treasure.FragmentSearch;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/** 功法：左边是学会的，右边是选中的一门，底下是装着的。 */
final class ArtPage extends MenuPage {
    private static final String[] GROUPS = {"心法", "绝技", "身法"};
    private static final Slot[] HEARTS = {Slot.ATTACK, Slot.DEFENSE, Slot.SPIRIT};
    private static final String[] HEART_NAMES = {"攻击", "防守", "灵力"};
    /** 铜镜三圈：外圈绝技，中圈心法，内圈身法。 */
    private static final int[] RING_GROUP = {1, 0, 2}, RING_SEATS = {8, 7, 3}, RING_TURN = {4, 3, 1};
    private static final double[] RING = {446, 300, 146}, RING_SIZE = {46, 40, 40}, RING_ARC = {376, 224, 74};
    private static final int ROWS = 3, COLUMNS = 6;

    private static ResourceLocation selected, realm;
    private static int filter = -1;
    private int row, most;
    private final int[] turn = new int[3], held = new int[3];

    ArtPage(HMenuScreen menu) { super(menu); }

    private record Art(ResourceLocation id, TechniqueDefinition definition, String name, Tech look, Kind kind, int group, int grade) { }

    /** 图标、灵根漆色和品阶边。没有条目的神通按玄色处理。 */
    static Tech look(PanelContext c, ResourceLocation id) {
        if (FateReworkRules.SWORD_ART.equals(id)) return new Tech("swordring", "", 3);
        var d = c.technique(id).orElse(null);
        String element = d == null || d.elements().isEmpty() ? "" : d.elements().getFirst().getPath();
        return new Tech(Glyphs.technique(id.getPath()), element, d == null ? 2 : Math.clamp(d.grade() - 1, 0, 3));
    }

    /** 名称、品阶、演示、效果，功法在哪里悬停都是这一份。 */
    static Tip tip(PanelContext c, ResourceLocation id) {
        var reading = TechniqueFacts.of(c, id);
        var tip = Tip.of(TechniqueFacts.name(c, id), reading.kind()).tech(look(c, id));
        for (var fact : reading.facts()) switch (fact.tone()) {
            case LEAD -> tip.text(fact.text(), 0xff9fe0cc);
            case DIM -> tip.dim(fact.text());
            case BAD -> tip.text(fact.text(), Board.BAD);
            default -> tip.text(fact.text());
        }
        var definition = c.technique(id).orElse(null);
        if (definition != null && !definition.isCore()) tip.demo(() -> TechniqueFacts.demo(c, id));
        return tip;
    }

    private static boolean assignable(PanelContext c, ResourceLocation id) {
        var armor = ArmorSetRules.skill(id);
        if (armor.isPresent()) return ArmorSetEquipment.eligible(c.minecraft().player, c.profile(), armor.get().kind(), 4);
        return SkillBindingRules.assignable(id, c.profile().learnedTechniques().keySet(), c.technique(id).orElse(null), c.fates(), c.fateDefinitions());
    }

    /** 学会的功法，加上天命神通和法衣特性。 */
    private static List<Art> arts(PanelContext c) {
        var ids = new LinkedHashSet<>(c.profile().learnedTechniques().keySet());
        for (var ability : FateAbilityDefinition.all()) if (ability.granted(c.fates(), c.registries())) ids.add(ability.id());
        for (var armor : ArmorSetRules.skills()) if (assignable(c, armor.kind().source())) ids.add(armor.kind().source());
        var out = new ArrayList<Art>();
        for (var id : ids) {
            var d = c.technique(id).orElse(null);
            var kind = SkillBindingRules.kind(id, d);
            if (d == null && kind == Kind.NONE) continue;
            int group = d == null || d.category() == TechniqueCategory.ACTIVE ? 1 : d.category() == TechniqueCategory.MOVEMENT ? 2 : 0;
            out.add(new Art(id, d, TechniqueFacts.name(c, id), look(c, id), kind, group, d == null ? 3 : d.grade()));
        }
        out.sort(Comparator.comparingInt(Art::group).thenComparing(Comparator.comparingInt(Art::grade).reversed()).thenComparing(Art::name));
        return out;
    }

    private static boolean fits(Art art) {
        return realm == null || art.definition != null && art.definition.requirements().minimumRealm().filter(realm::equals).isPresent();
    }

    // 装着的

    /** 一格装备。slot 是发给服务端的栏位，心法和踏空是负数。 */
    private record Seat(String caption, ResourceLocation id, Supplier<Tip> tip, Runnable click, int gap) { }

    private static boolean held(ResourceLocation id) { return id != null && !id.equals(SkillBindings.EMPTY) && !id.equals(SkillBindings.AUTO); }
    private static String key(KeyMapping key) { return key.isUnbound() ? "未设" : key.getTranslatedKeyMessage().getString(); }
    /** 方便在选单里就近打开。 */
    private interface Near { double[] at(); }

    private static ResourceLocation air(PanelContext c) {
        return c.profile().learnedTechniques().keySet().stream().filter(AirMovementRules::isManual)
                .max(Comparator.comparingInt(id -> c.technique(id).flatMap(d -> d.requirements().minimumRealm()).flatMap(c::realm).map(RealmDefinition::sortOrder).orElse(0))).orElse(null);
    }

    private List<Seat> seats(PanelContext c, List<Art> arts, java.util.function.IntFunction<double[]> place) {
        var out = new ArrayList<Seat>();
        for (int i = 0; i < 3; i++) {
            var slot = HEARTS[i];
            int at = out.size();
            var id = c.profile().equippedHeart(slot).orElse(null);
            out.add(new Seat(HEART_NAMES[i], id, () -> id == null ? Tip.of(slot.title() + "心法", "空着") : tip(c, id),
                    () -> hearts(c, arts, slot, place.apply(at)), 0));
        }
        var bound = ClientSkillBindings.current();
        for (int i = 0; i < SkillBindings.SIZE; i++) {
            int slot = i, at = out.size();
            var raw = bound == null ? SkillBindings.EMPTY : bound.slots().get(i);
            var id = ClientSkillBindings.resolve(i).orElse(null);
            var conflicts = ClientSkillBindings.conflicts(i);
            var key = ClientCombatKeyMappings.SKILL_KEYS.get(i);
            out.add(new Seat(key(key), id, () -> {
                var tip = id == null ? Tip.of(key(key) + " 键", raw.equals(SkillBindings.AUTO) ? "随武器，手里的兵器没有绝技" : "空着") : tip(c, id);
                if (id != null && raw.equals(SkillBindings.AUTO)) tip.dim("随手里的兵器换。");
                if (key.isUnbound()) tip.text("这一格还没有设按键。", Board.BAD);
                else if (!conflicts.isEmpty()) tip.text("和" + String.join("、", conflicts) + "用了同一个键。", Board.BAD);
                return tip;
            }, () -> skills(c, arts, slot, place.apply(at)), 1));
        }
        for (boolean guard : new boolean[]{false, true}) {
            int at = out.size();
            var raw = ClientSkillBindings.defense(guard);
            var id = ClientSkillBindings.equippedDefense(guard);
            var key = guard ? ClientCombatKeyMappings.GUARD : ClientCombatKeyMappings.DODGE;
            String name = guard ? "护身" : "闪身";
            out.add(new Seat(name, held(id) ? id : null, () -> held(id) ? tip(c, id).dim((raw.equals(SkillBindings.AUTO) ? "自动选用，" : "") + "按键 " + key(key))
                    : Tip.of(name, "空着").pair("按键", key(key)), () -> defense(c, arts, guard, place.apply(at)), 2));
        }
        var air = air(c);
        out.add(new Seat("御空", air, () -> air == null ? Tip.of("御空", "还没学会").text("金丹期起可以学踏空的身法，学会自动生效。") : tip(c, air),
                air == null ? null : () -> choose(air), 2));
        var books = ElementalCombos.learned(c.profile());
        if (!books.isEmpty()) {
            int at = out.size();
            var now = ElementalCombos.selected(c.profile(), ClientSkillBindings.handArt()).orElse(null);
            out.add(new Seat("掐诀", now, () -> now == null ? Tip.of("掐诀", "关着").text("空手或拿法器时，左键连打法术。") : tip(c, now).dim("空手或拿法器时按左键施放。"),
                    () -> hands(c, books, now, place.apply(at)), 2));
        }
        var forms = BasicCombat.choices(c.profile());
        if (forms.size() > 1) {
            int at = out.size();
            var now = ClientSkillBindings.basicForm();
            out.add(new Seat("普攻", null, () -> Tip.of("普攻：" + form(c, now)).icon("slash").text("左键普通攻击用哪一种形态。"), () -> forms(c, forms, now, place.apply(at)), 2));
        }
        return out;
    }

    private static String form(PanelContext c, ResourceLocation choice) {
        return switch (BasicCombat.tier(c.profile(), choice)) {
            case BASIC -> "基础";
            case GOLDEN -> "外放";
            case IMMORTAL -> "通玄";
            case TRANSFORMATION -> "化神";
        };
    }

    private void choose(ResourceLocation id) {
        selected = id;
        menu.refresh();
    }

    private static Popup.Entry entry(PanelContext c, ResourceLocation id, boolean chosen, Runnable click) {
        return new Popup.Entry(look(c, id), TechniqueFacts.name(c, id), chosen, () -> tip(c, id), click);
    }

    private void grid(String title, double[] near, List<Popup.Entry> entries) {
        if (!entries.isEmpty()) menu.popup(new Popup(title, near[0], near[1], Math.clamp(entries.size(), 5, 9), entries));
    }

    private void hearts(PanelContext c, List<Art> arts, Slot slot, double[] near) {
        var now = c.profile().equippedHeart(slot).orElse(null);
        grid(slot.title() + "心法", near, arts.stream().filter(a -> a.definition != null && a.definition.isCore() && HeartTechniques.slot(a.definition) == slot)
                .map(a -> entry(c, a.id, a.id.equals(now), () -> {
                    choose(a.id);
                    ClientCultivationIntentSender.sendCoreSwitch(a.id);
                })).toList());
    }

    private static boolean castable(Kind kind) { return kind != Kind.NONE && kind != Kind.MOVEMENT && kind != Kind.GUARD; }

    private void skills(PanelContext c, List<Art> arts, int slot, double[] near) {
        var raw = ClientSkillBindings.current() == null ? null : ClientSkillBindings.current().slots().get(slot);
        var entries = new ArrayList<Popup.Entry>();
        for (var art : arts) if (castable(art.kind)) entries.add(entry(c, art.id, art.id.equals(raw), () -> {
            choose(art.id);
            ClientSkillBindings.assign(slot, art.id);
        }));
        if (slot < 2) entries.add(new Popup.Entry("swap", "随武器", "", true, () -> Tip.of("随手里的兵器换绝技"), () -> ClientSkillBindings.assign(slot, SkillBindings.AUTO)).chosen(SkillBindings.AUTO.equals(raw)));
        entries.add(new Popup.Entry("minus", "清空", "", true, () -> Tip.of("清空这一格"), () -> ClientSkillBindings.assign(slot, SkillBindings.EMPTY)).chosen(SkillBindings.EMPTY.equals(raw)));
        entries.add(new Popup.Entry("gear", "全部还原", "", true, () -> Tip.of("七格都还原成默认"), () -> ClientSkillBindings.assign(SkillBindings.SIZE, SkillBindings.AUTO)));
        entries.add(new Popup.Entry("key", "改按键", "", true, () -> Tip.of("改按键"), () -> mc().setScreen(new KeyBindsScreen(mc().screen, mc().options))));
        grid(key(ClientCombatKeyMappings.SKILL_KEYS.get(slot)) + " 键", near, entries);
    }

    private void defense(PanelContext c, List<Art> arts, boolean guard, double[] near) {
        int slot = guard ? SkillBindingPayload.GUARD : SkillBindingPayload.DODGE;
        var raw = ClientSkillBindings.defense(guard);
        var entries = new ArrayList<Popup.Entry>();
        for (var art : arts) if (art.kind == (guard ? Kind.GUARD : Kind.MOVEMENT)) entries.add(entry(c, art.id, art.id.equals(raw), () -> {
            choose(art.id);
            ClientSkillBindings.assign(slot, art.id);
        }));
        entries.add(new Popup.Entry("swap", "自动", "", true, () -> Tip.of("自动选用"), () -> ClientSkillBindings.assign(slot, SkillBindings.AUTO)).chosen(SkillBindings.AUTO.equals(raw)));
        entries.add(new Popup.Entry("minus", "清空", "", true, () -> Tip.of("清空这一格"), () -> ClientSkillBindings.assign(slot, SkillBindings.EMPTY)).chosen(SkillBindings.EMPTY.equals(raw)));
        grid(guard ? "护身" : "闪身", near, entries);
    }

    private void hands(PanelContext c, List<ResourceLocation> books, ResourceLocation now, double[] near) {
        var entries = new ArrayList<Popup.Entry>();
        for (var book : books) entries.add(entry(c, book, book.equals(now), () -> ClientSkillBindings.assign(SkillBindingPayload.HAND, book)));
        entries.add(new Popup.Entry("minus", "关闭", "", true, () -> Tip.of("关掉掐诀"), () -> ClientSkillBindings.assign(SkillBindingPayload.HAND, SkillBindings.EMPTY)).chosen(now == null));
        grid("掐诀", near, entries);
    }

    private void forms(PanelContext c, List<ResourceLocation> forms, ResourceLocation now, double[] near) {
        var entries = new ArrayList<Popup.Entry>();
        for (var choice : forms) entries.add(new Popup.Entry("slash", form(c, choice), choice.equals(SkillBindings.AUTO) ? "随境界升" : "", true, null,
                () -> ClientSkillBindings.assign(SkillBindingPayload.BASIC_FORM, choice)).chosen(choice.equals(now)));
        menu.popup(new Popup("普攻", near[0], near[1], 1, entries));
    }

    // 选中的一门

    /** 选中这门在哪儿装着，写在小键帽上。 */
    private static String mark(PanelContext c, Art art) {
        if (art.definition != null && art.definition.isCore())
            return c.profile().equippedHeart(HeartTechniques.slot(art.definition)).filter(art.id::equals).isPresent() ? "装" : "";
        if (art.kind == Kind.MOVEMENT || art.kind == Kind.GUARD) return ClientSkillBindings.equippedDefense(art.kind == Kind.GUARD).equals(art.id) ? "装" : "";
        if (art.id.equals(air(c))) return "装";
        for (int i = 0; i < SkillBindings.SIZE; i++)
            if (ClientSkillBindings.resolve(i).filter(art.id::equals).isPresent()) return key(ClientCombatKeyMappings.SKILL_KEYS.get(i));
        return "";
    }

    private record Button(String text, boolean on, boolean ready, Runnable click) { }

    /** 不能分配到按键的功法，只有一个大按钮。 */
    private static Button single(PanelContext c, Art art) {
        boolean ready = ClientSkillBindings.current() != null && !ClientSkillBindings.pending();
        if (art.definition != null && art.definition.isCore()) {
            boolean on = c.profile().equippedHeart(HeartTechniques.slot(art.definition)).filter(art.id::equals).isPresent();
            return new Button(on ? "运转中" : "装上", on, !on, () -> ClientCultivationIntentSender.sendCoreSwitch(art.id));
        }
        if (AirMovementRules.isManual(art.id)) return new Button("自动生效", true, false, null);
        if (ElementalCombos.books().contains(art.id) && !castable(art.kind)) {
            boolean on = ElementalCombos.selected(c.profile(), ClientSkillBindings.handArt()).filter(art.id::equals).isPresent();
            return new Button(on ? "停用" : "用来掐诀", on, ready, () -> ClientSkillBindings.assign(SkillBindingPayload.HAND, on ? SkillBindings.EMPTY : art.id));
        }
        if (art.kind == Kind.MOVEMENT || art.kind == Kind.GUARD) {
            boolean guard = art.kind == Kind.GUARD, on = ClientSkillBindings.equippedDefense(guard).equals(art.id);
            return new Button(on ? "卸下" : "装上", on, ready, () -> ClientSkillBindings.assign(guard ? SkillBindingPayload.GUARD : SkillBindingPayload.DODGE, on ? SkillBindings.EMPTY : art.id));
        }
        return new Button("一直生效", true, false, null);
    }

    private void keys(Board b, PanelContext c, Art art, double x, double y, double step, double w, double h, double wide) {
        if (!castable(art.kind)) {
            var button = single(c, art);
            double left = wide < 0 ? x + (step * 7 - (step - w)) / 2 - 120 : x, width = Math.abs(wide);
            b.button(left, y, width, h, button.on);
            b.text(left + width / 2, y + h / 2, button.text, 28).centre().middle().color(button.on ? Board.ACCENT : button.ready ? 0xffe8e4dd : Board.OFF);
            var spot = b.spot(left, y, width, h);
            if (button.ready && button.click != null) spot.click(button.click);
            return;
        }
        var bound = ClientSkillBindings.current();
        boolean ready = bound != null && !ClientSkillBindings.pending();
        for (int i = 0; i < SkillBindings.SIZE; i++) {
            int slot = i;
            var key = ClientCombatKeyMappings.SKILL_KEYS.get(i);
            boolean on = ClientSkillBindings.resolve(i).filter(art.id::equals).isPresent(), clash = !ClientSkillBindings.conflicts(i).isEmpty();
            double left = x + step * i;
            b.button(left, y, w, h, on);
            b.text(left + w / 2, y + h / 2, key(key), 28).centre().middle().shrink(w - 14).color(clash ? Board.BAD : on ? Board.ACCENT : ready ? 0xffe8e4dd : Board.OFF);
            var spot = b.spot(left, y, w, h).tip(() -> {
                var tip = Tip.of(on ? "从 " + key(key) + " 键取下" : "放到 " + key(key) + " 键");
                if (clash) tip.text("和" + String.join("、", ClientSkillBindings.conflicts(slot)) + "用了同一个键。", Board.BAD);
                return tip;
            });
            if (ready) spot.click(() -> ClientSkillBindings.assign(slot, on ? SkillBindings.EMPTY : art.id));
        }
    }

    /** 修习和参悟。 */
    private void train(Board b, PanelContext c, Art art, ArtGrowth growth, double x, double y, double x2, double y2, double r) {
        if (growth == null) return;
        var status = c.meditation();
        boolean busy = status != null && status.state().active(), running = busy && status.practice().filter(art.id::equals).isPresent();
        boolean ready = running || !busy && status != null && growth.ready(c);
        double share = running && status.refinementDuration() > 0 ? 1 - status.refinementRemaining() / (double) status.refinementDuration()
                : growth.mastered() ? 1 : growth.at() - growth.stage();
        b.node(x, y, r, "cave", Node.PLAIN.gauge(share, "#8fe0c8").dim(!ready && !growth.mastered()).now(running));
        b.text(x, y + r + 26, running ? "收功" : growth.action(c), 20).centre().middle().color(running ? Board.ACCENT : ready ? 0xffe8e4dd : Board.OFF);
        var spot = b.circle(x, y, r + 8).tip(() -> growth.practiceTip(c, running));
        if (running) spot.click(() -> ClientCultivationIntentSender.send(MeditationIntentAction.STOP));
        else if (ready) spot.click(() -> ClientCultivationIntentSender.sendGrowth(art.id, growth.mastered() ? 3 : 0, growth.progress().revision()));
        if (growth.spec().insights().size() < 2) return;
        boolean done = !growth.progress().insight().isEmpty(), open = growth.choosable(c, 0) || growth.choosable(c, 1);
        b.node(x2, y2, r, "lotus", Node.PLAIN.on(done).dim(!done && !open).now(open && !done));
        b.text(x2, y2 + r + 26, "参悟", 20).centre().middle().color(done ? Board.ACCENT : open ? 0xffe8e4dd : Board.OFF);
        b.circle(x2, y2, r + 8).tip(() -> {
            var tip = Tip.of("参悟", done ? growth.spec().insight(growth.progress().insight()).map(i -> i.name()).orElse("") : "还没选").icon("lotus");
            tip.pair("现有心得", Integer.toString(com.example.yuanxian.cultivation.growth.TechniqueGrowth.availableInsight(ArtGrowth.RULES, growth.spec(), growth.progress())));
            for (var insight : growth.spec().insights()) tip.rule().head(insight.name()).text(TechniqueFacts.effectText(insight.bonuses()));
            growth.lineage(tip.rule(), c);
            return tip;
        }).click(() -> {
            var entries = new ArrayList<Popup.Entry>();
            for (int i = 0; i < 2; i++) {
                int index = i;
                var insight = growth.spec().insights().get(i);
                entries.add(new Popup.Entry(i == 0 ? "sit" : "lotus", insight.name(), TechniqueFacts.effectText(insight.bonuses()), growth.choosable(c, i),
                        () -> growth.insightTip(c, index), () -> ClientCultivationIntentSender.sendGrowth(art.id, index + 1, growth.progress().revision()))
                        .chosen(insight.id().equals(growth.progress().insight())));
            }
            menu.popup(new Popup("参悟", x2 - 460, y2 + 40, 1, entries));
        });
    }

    private void beads(Board b, PanelContext c, ArtGrowth growth, double x, double y, double step, double small, double large, double textY, double size) {
        if (growth == null) return;
        b.beads(x, y, step, 5, growth.at(), growth.stage(), small, large);
        b.text(x + growth.stage() * step, textY, ArtGrowth.stageName(growth.stage()), size).centre().color(Board.ACCENT);
        for (int i = 0; i < 5; i++) {
            int at = i;
            b.circle(x + i * step, y, Math.min(34, step / 2)).tip(() -> growth.stageTip(c, at));
        }
    }

    private static String kind(PanelContext c, Art art) {
        if (art.id.equals(FateReworkRules.SWORD_ART)) {
            var state = ClientSwordSpirit.local();
            if (state == null || state.form() < 0) return "炼气后可唤出灵剑";
            var stage = FateReworkRules.get().stages().get(state.form());
            return c.realmName(stage.realm()).getString() + "　剑灵灵力 "
                    + Math.min(state.bond().power(), stage.capacity()) + " / " + stage.capacity();
        }
        if (art.definition == null) return art.kind == Kind.ARMOR_SET ? "法衣特性" : "天命神通";
        return TechniqueTiles.grade(c, art.definition) + "　" + (art.definition.isCore() ? HeartTechniques.slot(art.definition).title() + "心法" : TechniqueTiles.category(c, art.definition));
    }

    private static String brief(PanelContext c, Art art) {
        if (art.id.equals(FateReworkRules.SWORD_ART)) {
            String lock = key(ClientCombatKeyMappings.TARGET_LOCK);
            var state = ClientSwordSpirit.local();
            return "按 " + lock + " 锁定后派剑，再按技能键召回。"
                    + (state != null && state.form() == FateReworkRules.get().stages().size() - 1 ? "潜行施放可五剑同出。" : "");
        }
        String text = TechniqueFacts.brief(art.id);
        if (!text.isBlank()) return text;
        var facts = TechniqueFacts.of(c, art.id).facts();
        return facts.isEmpty() ? "" : facts.getFirst().text();
    }

    private void swordLessons(Board b, PanelContext c, List<Art> all, double x, double y, double width) {
        var state = ClientSwordSpirit.local();
        if (state == null || state.form() < 0) return;
        int slots = FateReworkRules.get().stages().get(state.form()).lessons();
        if (!state.ready() || slots == 0) {
            b.text(x + width / 2, y + 32, !state.ready() ? "请将伴生灵剑放进快捷栏。" : "灵剑进化到金丹形态后可传法。", 24)
                    .centre().middle().color(Board.SOFT);
            return;
        }
        double step = (width + 12) / 3;
        for (int i = 0; i < slots; i++) {
            int slot = i;
            var id = state.bond().lessons().get(i);
            boolean filled = !id.equals(SkillBindings.EMPTY);
            double left = x + step * (i + (3 - slots) / 2.0);
            b.button(left, y, step - 12, 64, filled);
            if (filled) b.tech(left + 34, y + 32, 46, look(c, id), false);
            else b.icon("plus", left + 34, y + 32, 30);
            b.text(left + 65, y + 32, filled ? TechniqueFacts.name(c, id) : "传授剑法", 24).middle()
                    .shrink(step - 89).color(filled ? Board.ACCENT : Board.SOFT);
            b.spot(left, y, step - 12, 64).tip(() -> filled ? lessonTip(c, id) : Tip.of("传授剑法").text("从已学剑法中选一门。"))
                    .click(() -> lessons(c, all, slot, id, x, y));
        }
    }

    private Tip lessonTip(PanelContext c, ResourceLocation id) {
        var tip = Tip.of(TechniqueFacts.name(c, id), "剑灵").tech(look(c, id));
        var lesson = SwordLesson.learned(c.registries(), c.profile(), id).orElse(null);
        if (lesson == null) return tip.text("当前无法施展，点击更换。", Board.BAD);
        String when = switch (lesson.role()) {
            case WARD -> "有箭射向你时护身。";
            case SANCTUARY -> "你被围攻、失衡或遇到箭矢时布阵。";
            case CLOSE -> "优先对近身敌人施展。";
            case RANGED -> "优先攻击远处敌人。";
            case AREA -> "优先攻击聚在一起的敌人。";
        };
        return tip.text(when).pair("剑灵耗灵", Integer.toString(lesson.cost()))
                .pair("冷却", java.math.BigDecimal.valueOf(lesson.cooldown() / 20.0).stripTrailingZeros().toPlainString() + " 秒");
    }

    private void lessons(PanelContext c, List<Art> all, int slot, ResourceLocation current, double x, double y) {
        List<Popup.Entry> entries = new ArrayList<>();
        for (var art : all) {
            if (SwordLesson.learned(c.registries(), c.profile(), art.id).isEmpty()) continue;
            entries.add(new Popup.Entry(art.look, art.name, current.equals(art.id), () -> lessonTip(c, art.id),
                    () -> PacketDistributor.sendToServer(new SwordSpiritNetwork.Teach(slot, art.id))));
        }
        if (!current.equals(SkillBindings.EMPTY))
            entries.add(new Popup.Entry("minus", "清空", "", true, () -> Tip.of("清空这一格"),
                    () -> PacketDistributor.sendToServer(new SwordSpiritNetwork.Teach(slot, SkillBindings.EMPTY))));
        if (entries.isEmpty()) {
            entries.add(new Popup.Entry("scroll", "还没有可传授的剑法", "", false, null, null));
        }
        int columns = entries.size() <= 8 ? 1 : 6;
        double height = 70 + 66 * Math.ceilDiv(entries.size(), columns);
        menu.popup(new Popup("传授剑法", x, y - height - 12, columns, entries));
    }

    // 三个小功能：按境界筛、寻卷、正在做的事

    private void realms(Board b, PanelContext c, double x, double y, double r) {
        b.node(x, y, r, "xw", Node.PLAIN.on(realm != null));
        b.circle(x, y, r + 5).tip(() -> Tip.of("按境界筛选", realm == null ? "全部" : c.realmName(realm).getString())).click(() -> {
            var entries = new ArrayList<Popup.Entry>();
            entries.add(new Popup.Entry("self", "全部", "", true, null, () -> pickRealm(null)).chosen(realm == null));
            c.registries().registry(ModCultivationRegistries.REALMS).ifPresent(all -> all.entrySet().stream()
                    .sorted(Comparator.comparingInt(e -> e.getValue().sortOrder())).map(e -> e.getKey().location()).forEach(id -> {
                        int at = List.of(SelfPage.REALMS).indexOf(id.getPath());
                        if (at >= 0) entries.add(new Popup.Entry(SelfPage.REALM_ICONS[at], c.realmName(id).getString(), "", true, null, () -> pickRealm(id)).chosen(id.equals(realm)));
                    }));
            menu.popup(new Popup("按境界筛选", x + 40, y - 20, 1, entries));
        });
    }

    private void pickRealm(ResourceLocation id) {
        realm = id;
        row = 0;
        java.util.Arrays.fill(turn, 0);
    }

    private void seek(Board b, double x, double y, double r) {
        if (mc().player == null) return;
        var now = FragmentSearch.of(mc().player).focus();
        b.node(x, y, r, "search", Node.PLAIN.on(now != FragmentSearch.Focus.ANY));
        b.circle(x, y, r + 5).tip(() -> Tip.of("寻卷", now.title()).text("想多找哪一派的残卷。从下一只没开过的奖励箱起生效。")).click(() -> {
            String[] icons = {"scroll", "swordring", "spear", "fist", "metal", "wood", "water", "fire", "earth"};
            var entries = new ArrayList<Popup.Entry>();
            for (var focus : FragmentSearch.Focus.values()) entries.add(new Popup.Entry(icons[focus.ordinal()], focus.title(), "", true, () -> Tip.of(focus.title()),
                    () -> PacketDistributor.sendToServer(new FragmentFocusPayload(focus.ordinal()))).chosen(focus == now));
            menu.popup(new Popup("寻卷", x + 40, y - 20, 5, entries));
        });
    }

    private void session(Board b, PanelContext c, double x, double y, double r) {
        var status = c.meditation();
        if (status == null || !status.state().active()) return;
        var study = status.study().orElse(null);
        var id = study != null ? study.techniqueId() : status.practice().orElse(null);
        if (id == null) return;
        double share = study != null ? study.points() / (double) study.totalPoints()
                : status.refinementDuration() > 0 ? 1 - status.refinementRemaining() / (double) status.refinementDuration() : 0;
        b.node(x, y, r, look(c, id).icon(), Node.PLAIN.gauge(share, "#8fe0c8").now(true));
        b.circle(x, y, r + 8).tip(() -> {
            var tip = Tip.of(c.sessionText(), "《" + TechniqueFacts.name(c, id) + "》").icon(look(c, id).icon());
            if (study != null) {
                tip.pair("进度", study.points() + " / " + study.totalPoints());
                if (study.nextGatePoints() >= 0) tip.pair("下一关", study.nextGatePoints() + "，耗稳定度 " + study.gateStabilityCost());
            }
            return tip.dim("点一下停止。");
        }).click(() -> ClientCultivationIntentSender.send(MeditationIntentAction.STOP));
    }

    private void feedback(Board b, double x, double y) {
        String text = ClientSkillBindings.feedback();
        if (!text.isEmpty()) b.text(x, y, text, 20).right().color(Board.SOFT);
    }

    /** 已领取但还没读完的卷不能装配，和已学功法分开列在抄本记录里。 */
    private void copies(Board b, PanelContext c, double x, double y) {
        var origins = menu.mentorNotes.roster().origins();
        if (origins.isEmpty()) return;
        b.node(x, y, 27, "master", Node.PLAIN);
        b.circle(x, y, 32).tip(() -> {
            var tip = Tip.of("师承抄本").icon("master");
            origins.keySet().stream().sorted().forEach(key -> {
                var id = ResourceLocation.tryParse(key);
                if (id != null) tip.text(TechniqueFacts.name(c, id), Board.ACCENT).text(origins.get(key));
            });
            return tip;
        });
    }

    private void provenance(Board b, Art art, double x, double y, double width) {
        String origin = menu.mentorNotes.roster().origins().get(art.id.toString());
        if (origin == null || origin.isBlank()) return;
        b.icon("master", x + 14, y, 27);
        b.text(x + 40, y, origin, 21).middle().shrink(width - 40).color(Board.ACCENT);
        b.spot(x, y - 20, width, 40).tip(() -> Tip.of("《" + art.name + "》的师承").text(origin));
    }

    @Override void build(Board b, PanelContext c) {
        boolean lacquer = b.skin.lacquer();
        if (c.profile() == null) {
            b.dim(lacquer ? 176 : 1088, lacquer ? 106 : 448, c.text("screen.yuanxian.cultivation.waiting"), 26);
            return;
        }
        var all = arts(c);
        var shown = all.stream().filter(ArtPage::fits).filter(a -> !lacquer || filter < 0 || a.group == filter).toList();
        if (selected == null || all.stream().noneMatch(a -> a.id.equals(selected))) selected = shown.isEmpty() ? null : shown.getFirst().id;
        var now = all.stream().filter(a -> a.id.equals(selected)).findFirst().orElse(null);
        if (lacquer) lacquer(b, c, all, shown, now);
        else bronze(b, c, all, shown, now);
    }

    // 螺钿漆

    private void lacquer(Board b, PanelContext c, List<Art> all, List<Art> shown, Art now) {
        for (int i = 0; i < 4; i++) {
            int group = i - 1;
            boolean on = filter == group;
            var label = b.text(176 + i * 104, 106, i == 0 ? "全部" : GROUPS[group], 30);
            if (on) label.title().color(Board.ACCENT);
            else label.color(Tip.argb(b.skin.dim));
            b.spot(166 + i * 104, 96, 84, 56).click(() -> {
                filter = group;
                row = 0;
            });
        }
        copies(b, c, 786, 122);
        session(b, c, 860, 122, 27);
        seek(b, 934, 122, 27);
        realms(b, c, 1008, 122, 27);
        most = Math.max(0, Math.ceilDiv(shown.size(), COLUMNS) - ROWS);
        row = Math.clamp(row, 0, most);
        if (shown.isEmpty()) b.dim(176, 200, all.isEmpty() ? "还没学会功法。" : "这一类还没有。", 26);
        for (int i = 0; i < ROWS * COLUMNS && row * COLUMNS + i < shown.size(); i++) {
            var art = shown.get(row * COLUMNS + i);
            double x = 176 + i % COLUMNS * 148, y = 182 + i / COLUMNS * 176;
            b.tech(x + 60, y + 60, 120, art.look, false);
            var growth = ArtGrowth.of(c, art.id);
            if (growth != null) b.custom(List.of("dots", x, y, growth.stage()), (g, skin) -> {
                for (int j = 0; j < 5; j++) {
                    var dot = Draw.circle(x + 60 + (j - 2) * 15, y + 136, 3.6);
                    if (j <= growth.stage()) g.shell(dot, skin.accent);
                    else g.wire(dot, 1.1, .4);
                }
            });
            if (art == now) b.custom(List.of("select", x, y), (g, skin) -> skin.select(g, skin.around(x + 60, y + 60, 120)));
            String mark = mark(c, art);
            if (!mark.isEmpty()) b.cap(x + 112, y + 8, mark, 19);
            b.spot(x, y, 120, 120).tip(() -> tip(c, art.id)).click(() -> choose(art.id));
        }
        if (most > 0) {
            double height = 472, part = height * ROWS / (most + ROWS), top = 182 + (height - part) * row / most;
            b.custom(List.of("scroll", row, most), (g, skin) -> {
                g.wire(Draw.line(1056, 182, 1056, 182 + height), 1.4, .4);
                g.shell(Draw.line(1056, top, 1056, top + part), skin.accent, 4);
            });
        }
        b.line(176, 738, 1036, 738);
        double[][] box = new double[16][];
        var seats = seats(c, all, i -> new double[]{box[i][0] - 60, 330});
        double step = Math.min(70, (860 + 7 - 26) / seats.size() + 0.0), size = step - 7;
        for (int i = 0; i < seats.size(); i++) {
            var seat = seats.get(i);
            double x = 176 + i * step + seat.gap * 13;
            box[i] = new double[]{x, 802};
            seat(b, c, seat, x + size / 2, 802 + 31, size, 802 + 84);
        }
        feedback(b, 1036, 920);
        b.panel(1080, 64, 776, 952);
        if (now == null) return;
        b.custom(List.of("disc", now.look), (g, skin) -> ((LacquerSkin) skin).disc(g, 1468, 322, now.look.icon()));
        b.circle(1468, 322, 205).tip(() -> tip(c, now.id));
        b.text(1468, 552, now.name, 58).title().centre().shrink(680);
        b.dim(1468, 628, kind(c, now), 22).centre();
        var growth = ArtGrowth.of(c, now.id);
        beads(b, c, growth, 1186, 694, 141, 8, 12, 716, 20);
        train(b, c, now, growth, 1158, 142, 1778, 142, 33);
        if (now.id.equals(FateReworkRules.SWORD_ART)) swordLessons(b, c, all, 1132, 678, 672);
        boolean copy = menu.mentorNotes.roster().origins().containsKey(now.id.toString());
        b.text(1132, 770, brief(c, now), 25).within(672).lines(copy ? 2 : 3).color(Board.SOFT);
        provenance(b, now, 1132, 868, 672);
        keys(b, c, now, 1132, 900, 97.5, 88, 66, -240);
    }

    private void seat(Board b, PanelContext c, Seat seat, double x, double y, double size, double captionY) {
        if (seat.id != null) b.tech(x, y, size, look(c, seat.id), false);
        else if (seat.caption.equals("普攻")) b.tech(x, y, size, new Tech("slash", "", 1), false);
        else b.tech(x, y, size, null, false);
        b.text(x, captionY, seat.caption, 20).centre().shrink(size + 4).color(seat.gap == 1 ? 0xffe8e4dd : Tip.argb(b.skin.dim));
        var spot = b.spot(x - size / 2, y - size / 2, size, captionY + 24 - (y - size / 2)).tip(seat.tip);
        if (seat.click != null) spot.click(seat.click);
    }

    // 铜镜

    private static double[] seatOn(int ring, int i) {
        double shift = ring == 0 ? Math.PI / 8 : ring == 1 ? -3 * 2 * Math.PI / 7 : 0;
        return Draw.around(480, 540, RING[ring], i * 2 * Math.PI / RING_SEATS[ring] + shift);
    }

    private void bronze(Board b, PanelContext c, List<Art> all, List<Art> shown, Art now) {
        b.custom("rings", (g, skin) -> {
            double[][] rings = {{376, 14, 40}, {390, 2, -24}, {224, 10, 40}, {212, 2, -24}, {74, 8, 40}};
            for (double[] r : rings) BronzeSkin.ring(g, 480, 540, r[0], r[1], r[2]);
            g.groove(Draw.comb(480, 540, 240, 357, 366), 1.8, 26, .4);
            BronzeSkin.ring(g, 480, 540, 354, 2, 24);
        });
        for (int ring = 0; ring < 3; ring++) {
            int group = RING_GROUP[ring], seats = RING_SEATS[ring];
            var list = shown.stream().filter(a -> a.group == group).toList();
            held[ring] = list.size();
            if (list.size() <= seats) turn[ring] = 0;
            else {
                turn[ring] = Math.floorMod(turn[ring], list.size());
                double from = turn[ring] / (double) list.size() * 2 * Math.PI, room = seats / (double) list.size() * 2 * Math.PI, r = RING_ARC[ring];
                b.custom(List.of("turn", ring, turn[ring], list.size()), (g, skin) -> g.shell(Draw.arc(480, 540, r, from - Math.PI / 2, from + room - Math.PI / 2), skin.accent, 4));
            }
            for (int i = 0; i < Math.min(seats, list.size()); i++) {
                var art = list.get((turn[ring] + i) % list.size());
                double[] p = seatOn(ring, i);
                double r = RING_SIZE[ring];
                b.tech(p[0], p[1], r * 2, art.look, false);
                if (art == now) b.custom(List.of("select", p[0], p[1]), (g, skin) -> skin.select(g, Draw.circle(p[0], p[1], r + 16)));
                String mark = mark(c, art);
                if (!mark.isEmpty()) b.cap(p[0] + r - 6, p[1] - r + 8, mark, 20);
                b.circle(p[0], p[1], r + 4).tip(() -> tip(c, art.id)).click(() -> choose(art.id));
            }
        }
        realms(b, c, 78, 84, 28);
        seek(b, 78, 996, 28);
        session(b, c, 890, 84, 28);
        copies(b, c, 890, 996);
        b.line(1088, 416, 1752, 416);
        b.line(1088, 728, 1752, 728);
        double[][] box = new double[16][];
        var seats = seats(c, all, i -> new double[]{Math.min(1380, box[i][0]), 330});
        int extras = seats.size() - SkillBindings.SIZE;
        double step = Math.min(96, 664.0 / extras), size = Math.min(72, step - 12);
        for (int i = 0; i < seats.size(); i++) {
            boolean key = i >= 3 && i < 3 + SkillBindings.SIZE;
            double x = key ? 1092 + (i - 3) * 96 : 1092 + (i < 3 ? i : i - SkillBindings.SIZE) * step, y = key ? 898 : 762, s = key ? 72 : size;
            box[i] = new double[]{x, y};
            seat(b, c, seats.get(i), x + s / 2, y + 36, s, y + 82);
        }
        feedback(b, 1752, 996);
        if (now == null) {
            b.dim(1088, 448, all.isEmpty() ? "还没学会功法。" : "这一类还没有。", 27);
            return;
        }
        b.custom("badge", (g, skin) -> BronzeSkin.ring(g, 1204, 226, 126, 8, 40));
        b.tech(1204, 226, 208, now.look, false);
        b.circle(1204, 226, 112).tip(() -> tip(c, now.id));
        b.text(1386, 138, now.name, 66).title().shrink(370);
        b.dim(1390, 234, kind(c, now), 25);
        var growth = ArtGrowth.of(c, now.id);
        beads(b, c, growth, 1392, 330, 88, 7, 11, 352, 21);
        if (now.id.equals(FateReworkRules.SWORD_ART)) {
            swordLessons(b, c, all, 1088, 438, 664);
            b.text(1088, 521, brief(c, now), 24).within(664).lines(2).color(Board.SOFT);
        } else b.text(1088, 448, brief(c, now), 27).within(500).lines(3).color(Board.SOFT);
        train(b, c, now, growth, 1640, 478, 1722, 478, 28);
        keys(b, c, now, 1088, 592, 96, 84, 62, 230);
        provenance(b, now, 1088, 690, 664);
    }

    @Override boolean wheel(double x, double y, double amount) {
        int by = amount > 0 ? -1 : 1;
        if (menu.skin().lacquer()) {
            if (x > 1066 || y > 738) return false;
            int next = Math.clamp(row + by, 0, most);
            if (next == row) return false;
            row = next;
            return true;
        }
        double r = Math.hypot(x - 480, y - 540);
        int ring = r > 550 ? -1 : r > 370 ? 0 : r > 218 ? 1 : 2;
        if (ring < 0 || held[ring] <= RING_SEATS[ring]) return false;
        turn[ring] += by * RING_TURN[ring];
        return true;
    }
}
