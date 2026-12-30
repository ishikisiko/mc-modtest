package com.example.yuanxian.client.cultivation.panel;

import com.example.yuanxian.combat.runtime.PoiseRules;
import com.example.yuanxian.cultivation.technique.DefenseHeartText;
import com.example.yuanxian.client.combat.ClientSkillBindings;
import com.example.yuanxian.client.combat.TechniqueDemo;
import com.example.yuanxian.client.cultivation.ManualIcons;
import com.example.yuanxian.cultivation.TechniqueProgress;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules;
import com.example.yuanxian.npc.NpcDialogueDetails;
import com.example.yuanxian.cultivation.data.HeartMethod;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.SchoolDefinition;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueTraits;
import com.example.yuanxian.cultivation.fate.ability.FateAbilityDefinition;
import com.example.yuanxian.cultivation.fate.MartialRuntime;
import com.example.yuanxian.client.combat.ClientMartialFates;
import com.example.yuanxian.equipment.immortal.ArmorSetEquipment;
import com.example.yuanxian.equipment.immortal.ArmorSetRules;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Only reads synchronized definitions/progress. Palette and art are independent presentation resources. */
public final class TechniqueTiles {
    record Hit(ResourceLocation id, int x, int y, int width, int height) {
        boolean contains(double px, double py) { return px >= x && px < x+width && py >= y && py < y+height; }
    }
    private TechniqueTiles() {}
    static String name(PanelContext c, ResourceLocation id) {
        var set = ArmorSetRules.skill(id);
        if (set.isPresent()) return set.get().name();
        var ability=FateAbilityDefinition.find(id);
        if (ability.isPresent()) {
            var state = ClientMartialFates.local();
            return MartialRuntime.TRUE_FORM.equals(id) && state != null
                    ? ability.get().name() + "·" + state.selected().title : ability.get().name();
        }
        return c.technique(id).map(d -> c.text(d.translationKey())).orElse(id.toString());
    }
    public static String category(PanelContext c, TechniqueDefinition d) {
        return d == null ? "未知" : c.text("screen.yuanxian.cultivation.category."+d.category().serializedName());
    }
    public static String grade(PanelContext c, TechniqueDefinition d) {
        return d == null ? "未知" : c.text(TechniqueShelf.gradeNameKey(d.grade()));
    }
    static PanelAssets.Grade palette(PanelContext c, ResourceLocation id) {
        return PanelAssets.grade(c.technique(id).map(TechniqueDefinition::grade).orElse(0));
    }
    public static PanelAssets.Icon icon(PanelContext c, ResourceLocation id) {
        if (FateAbilityDefinition.find(id).isPresent() || ArmorSetRules.skill(id).isPresent())
            return ClientMartialFates.skillIcon(id, PanelAssets.category(TechniqueCategory.ACTIVE));
        var technique = c.technique(id).orElse(null);
        if (technique == null) return PanelAssets.technique(id, null);
        if (technique.category() == TechniqueCategory.MOVEMENT && technique.effects().isPresent()
                || com.example.yuanxian.combat.art.MentorshipSwordArt.find(id).isPresent())
            return new PanelAssets.Icon(ResourceLocation.fromNamespaceAndPath(id.getNamespace(),
                    "textures/gui/advanced_arts/" + id.getPath() + ".png"), 32);
        var texture = ManualIcons.texture(id, technique);
        return texture != null ? new PanelAssets.Icon(texture, ManualIcons.SIZE) : PanelAssets.technique(id, technique.category());
    }
    static void draw(GuiGraphics g, PanelContext c, Hit hit, boolean selected, boolean hovered) {
        var f = c.font();var d = c.technique(hit.id()).orElse(null);var p = palette(c,hit.id());
        int x=hit.x(), y=hit.y(), w=hit.width(), h=hit.height();
        g.fillGradient(x,y,x+w,y+h,0xFFF1EBDD,p.wash());
        g.renderOutline(x,y,w,h,p.edge());g.fill(x,y+h-2,x+w,y+h,p.color());
        if (hovered) g.renderOutline(x+1,y+1,w-2,h-2,InkPanelTheme.JADE);
        if (selected) {
            g.renderOutline(x+1,y+1,w-2,h-2,InkPanelTheme.TEXT);
            g.fill(x+w-7,y+h-8,x+w-1,y+h-2,InkPanelTheme.JADE);
            g.fill(x+w-6,y+h-6,x+w-5,y+h-4,CultivationInkTheme.PAPER);
            g.fill(x+w-5,y+h-5,x+w-3,y+h-4,CultivationInkTheme.PAPER);
        }
        int size=Math.min(30,Math.max(8,w-8));
        PanelAssets.draw(g,icon(c,hit.id()),x+(w-size)/2,y+12,size);
        String label=ArmorSetRules.skill(hit.id()).isPresent()?"套装":FateAbilityDefinition.find(hit.id()).isPresent()?"天命":grade(c,d);int chipWidth=Math.min(w-4,f.width(label)+4);
        g.fill(x+w-chipWidth-2,y+2,x+w-2,y+12,p.color());
        g.drawString(f,InkPanelTheme.fit(f,label,chipWidth-3),x+w-chipWidth,y+2,p.label(),false);
        String bound = "";
        var config = ClientSkillBindings.current();
        if (config != null) {
            if (hit.id().equals(ClientSkillBindings.equippedDefense(false))) bound = "闪";
            if (hit.id().equals(ClientSkillBindings.equippedDefense(true))) bound = "护";
            for (int i = 0; i < config.slots().size(); i++) {
                if (config.slots().get(i).equals(hit.id())) {
                    bound = com.example.yuanxian.client.combat.ClientCombatKeyMappings.SKILL_KEYS.get(i).getTranslatedKeyMessage().getString();
                    break;
                }
            }
        }
        if (bound.isEmpty() && d != null && d.isCore()
                && c.profile().equippedHeart(HeartTechniques.slot(d)).filter(hit.id()::equals).isPresent()) {
            bound = HeartTechniques.slot(d) == HeartMethod.Slot.SPIRIT ? "主修" : "已装备";
        }
        if(!bound.isEmpty())g.drawString(f,InkPanelTheme.fit(f,bound,Math.max(1,w-chipWidth-5)),x+3,y+2,InkPanelTheme.JADE,false);
        String title=InkPanelTheme.fit(f,name(c,hit.id()),w-8);
        g.drawString(f,title,x+(w-f.width(title))/2,y+h-13,p.text(),false);
    }
    static void tooltip(GuiGraphics g, PanelContext c, ResourceLocation id, int x, int y) {
        if (!TechniquePreview.show(g, List.of(id), x, y))
            g.renderComponentTooltip(c.font(), details(c, id), x, y);
    }

    static List<Component> details(PanelContext c, ResourceLocation id) {
        var d=c.technique(id).orElse(null);var lines=new ArrayList<Component>();
        lines.add(Component.literal(name(c,id)).withStyle(s->s.withColor(palette(c,id).color()&0xFFFFFF)));
        var set = ArmorSetRules.skill(id);
        if (set.isPresent()) {
            var rules = set.get();
            lines.add(Component.literal(ArmorSetEquipment.realmName(rules.level()) + " · 四件特性"));
            for (String description : rules.fourDescription()) lines.add(Component.literal(description));
            lines.add(Component.literal("耗灵 " + rules.spiritCost(c.spiritualPowerCap()) + "（上限的 "
                    + rules.percent("qi_cost") + "） · 冷却 " + rules.seconds("cooldown") + " 秒"));
            return lines;
        }
        var ability=FateAbilityDefinition.find(id);
        if(ability.isPresent()) {
            var a=ability.get();
            String fateName=Optional.ofNullable(c.fateDefinitions().get(a.requiredFate().toString()))
                    .map(fate->c.text(fate.translationKey())).orElse(a.requiredFate().toString());
            lines.add(Component.literal("天命主动能力 · "+fateName));
            lines.add(Component.literal(a.description()));
            if (id.equals(com.example.yuanxian.cultivation.fate.FateReworkRules.SWORD_ART)) {
                var rules = com.example.yuanxian.cultivation.fate.FateReworkRules.get();
                var state = com.example.yuanxian.client.combat.ClientSwordSpirit.local();
                if (state == null || state.form() < 0) lines.add(Component.literal("炼气后可唤出灵剑。"));
                else {
                    var stage = rules.stages().get(state.form());
                    lines.add(Component.literal("追击范围 " + (int) stage.reach() + " 格，出剑耗灵 " + rules.sword().strikeCost()
                            + "，主人用剑命中时回灵 " + stage.charge() + "。"));
                    if (state.form() < rules.stages().size() - 1)
                        lines.add(Component.translatable("fate.yuanxian.sword.trial",
                                c.realmName(rules.stages().get(state.form() + 1).realm()), Math.round(rules.trialFraction() * 100)));
                    else lines.add(Component.literal("潜行时施放可唤出四柄旧剑形，消耗 " + rules.sword().volleyCost()
                            + " 点剑灵灵力，持续 " + rules.sword().volleyTicks() / 20 + " 秒，冷却 "
                            + rules.sword().volleyCooldown() / 20 + " 秒。"));
                }
                return lines;
            }
            long cap=c.spiritualPowerCap();
            lines.add(Component.literal(String.format(Locale.ROOT,"耗灵 %d（上限的 %s%%，向上取整，至少 %d） · 冷却 %.1f 秒",
                    a.cost(cap),java.math.BigDecimal.valueOf(a.costFraction()).movePointRight(2).stripTrailingZeros().toPlainString(),
                    a.minimumCost(),a.cooldownTicks()/20.0)));
            if (MartialRuntime.MUSTER.equals(id)) {
                var state = ClientMartialFates.local();
                lines.add(Component.literal("已记录战影：" + (state == null ? 0 : Integer.bitCount(state.stages()))
                        + " 道，刺击距离 " + (int) a.radius() + " 格"));
            } else if (MartialRuntime.TRUE_FORM.equals(id)) {
                var state = ClientMartialFates.local();
                if (state != null) lines.add(Component.literal(state.selected().title + "：" + state.selected().effect));
                lines.add(Component.literal("在「自身」页点开这条天命切换拳形。"));
            } else lines.add(Component.literal(String.format(Locale.ROOT,"范围半径 %.1f 格",a.radius())));
            if(!a.granted(c.fates(),c.registries()))lines.add(Component.literal("所需天命未确认、已禁用或不可用"));
            return lines;
        }
        if(d==null){lines.add(c.unavailable(id));return lines;}
        lines.add(Component.literal(grade(c,d)+" · "+category(c,d)));
        var progress=c.profile().learnedTechniques().get(id);
        if(progress!=null)lines.add(Component.translatable("screen.yuanxian.cultivation.mastery",progress.masteryPoints()));
        if(progress!=null)com.example.yuanxian.cultivation.growth.TechniqueGrowthRules.bundled().find(id).ifPresent(growth->{
            lines.add(Component.literal("修习阶段："+com.example.yuanxian.cultivation.growth.TechniqueGrowthRules.bundled().stageNames().get(growth.stage(progress.masteryPoints()))));
            String gain=TechniqueFacts.currentEffects(c,id);
            if(!gain.isEmpty())lines.add(Component.literal("成长收益："+gain));
        });
        school(c, d).ifPresent(lines::add);
        if (!d.elements().isEmpty()) lines.add(Component.literal(String.join(" · ", elements(c, d))));
        study(lines, c, id, d);
        effects(lines, c, id, d, progress, c.profile().realmId());
        for (var trait : TechniqueTraits.of(id))
            lines.add(Component.literal("特性 · " + trait.label() + " · " + trait.role())
                    .append(Component.literal("　" + trait.description())));
        return lines;
    }

    static TechniqueDemo demo(PanelContext c, ResourceLocation id, TechniqueDefinition definition, TechniqueProgress progress) {
        var growth = TechniqueCombatGrowth.fromProgress(progress, id, definition);
        int color = definition.elements().isEmpty() ? 0xffe9cb82 : c.elementColor(definition.elements().getFirst());
        return new TechniqueDemo(id, definition, growth, color);
    }

    public record NpcReading(String discipline, List<Component> practice, List<Component> effects, List<Component> study,
                             TechniqueDemo demo) {}

    /** This reader shares the H panel's definitions but never its player's progress, slots or controls. */
    public static NpcReading npcDetails(PanelContext c, NpcDialogueDetails.Technique row, ResourceLocation realm) {
        var id = row.id();
        var d = c.technique(id).orElse(null);
        var practice = new ArrayList<Component>();
        var lines = new ArrayList<Component>();
        var progress = row.mastery().map(TechniqueProgress::new).orElse(null);
        if (progress != null) {
            var rules = TechniqueGrowthRules.bundled();
            var spec = rules.find(id).orElse(null);
            String stage = spec == null ? "" : rules.stageNames().get(spec.stage(progress.masteryPoints())) + "　";
            practice.add(Component.literal(stage + "熟练度 " + progress.masteryPoints()));
            String gain = TechniqueFacts.currentEffects(spec, progress);
            if (!gain.isEmpty()) practice.add(Component.literal("修习加成：" + gain));
        }
        if (d == null) {
            lines.add(Component.literal("当前无法读取这门功法的资料。"));
            return new NpcReading("", practice, lines, List.of(), null);
        }
        String brief = PanelAssets.brief(id);
        if (!brief.isBlank()) lines.add(Component.literal(brief));
        HeartTechniques.method(d).ifPresent(heart ->
                lines.add(Component.literal("栏位 " + heart.slot().title() + " · " + heart.direction().title())));
        effects(lines, c, id, d, progress, realm);
        var traits = new ArrayList<TechniqueReading.Line>();
        TechniqueReading.traits(traits, id);
        for (var line : traits) lines.add(Component.literal(line.text()));
        var conditions = new ArrayList<Component>();
        study(conditions, c, id, d);
        String school = school(c, d).map(Component::getString).orElse("");
        var disciplines = new ArrayList<String>();
        if (!school.isEmpty()) disciplines.add(school);
        for (String element : elements(c, d)) {
            if (!school.equals(element) && !school.equals(element + "法")) disciplines.add(element);
        }
        return new NpcReading(String.join(" · ", disciplines), practice, lines, conditions, demo(c, id, d, progress));
    }

    static Optional<Component> school(PanelContext c, TechniqueDefinition d) {
        return d.school().flatMap(school -> ModCultivationRegistries.school(c.registries(), school))
                .map(SchoolDefinition::translationKey).map(Component::translatable);
    }

    static List<String> elements(PanelContext c, TechniqueDefinition d) {
        return d.elements().stream().map(e -> c.elementName(e).getString()).toList();
    }

    static void heritage(List<Component> lines, PanelContext c, ResourceLocation id) {
        for (var heritage : ModCultivationRegistries.heritagesContaining(c.registries(), id)) {
            var definition = heritage.getValue();
            var chain = definition.techniques();
            int index = definition.indexOf(id);
            String tag = TechniqueTraits.heritageTag(heritage.getKey());
            lines.add(Component.literal(c.text(definition.translationKey()) + " "
                    + TechniqueShelf.chainPosition(index, chain.size()) + (tag.isEmpty() ? "" : " · " + tag)));
            if (!tag.isEmpty() && index + 1 < chain.size())
                lines.add(Component.literal("进阶篇 " + name(c, chain.get(index + 1))));
        }
    }

    private static void study(List<Component> lines, PanelContext c, ResourceLocation id, TechniqueDefinition d) {
        heritage(lines, c, id);
        var conditions=new ArrayList<String>();
        d.requirements().minimumRealm().ifPresent(realm -> conditions.add(d.requirements().minimumStage()
                .map(stage -> c.stageName(realm, stage)).orElseGet(() -> c.realmName(realm)).getString()));
        d.requirements().minimumElementAptitudes().forEach((element, points) ->
                conditions.add(c.elementName(element).getString() + " ≥ " + points + " 点"));
        lines.add(Component.literal("修习条件："+(conditions.isEmpty()?"无":String.join(" · ",conditions))));
    }

    static void effects(List<Component> lines, PanelContext c, ResourceLocation id, TechniqueDefinition d,
                                TechniqueProgress progress, ResourceLocation realmId) {
        if (com.example.yuanxian.combat.runtime.AirMovementRules.isManual(id)) {
            lines.add(Component.translatable("combat.yuanxian.art." + id.getPath() + ".description"));
            lines.add(Component.literal("学会后自动生效，不占用闪身和护身栏。"));
            return;
        }
        if (com.example.yuanxian.cultivation.fate.FateReworkRules.HEART_ID.equals(id)) {
            heartDetails(lines, c, d, com.example.yuanxian.cultivation.fate.SacredHeart.defenseAt(realmId));
        } else {
            HeartTechniques.method(d).ifPresent(heart -> heartDetails(lines, c, d, heart));
        }
        if (d.category() == TechniqueCategory.MOVEMENT || d.category() == TechniqueCategory.ACTIVE)
            TechniqueArtText.append(lines, id, d, TechniqueCombatGrowth.fromProgress(progress, id, d));
        if (d.category() == TechniqueCategory.ACTIVE) {
            int poise = PoiseRules.get().techniques().getOrDefault(id.getPath(), 0);
            int limit = (int) PoiseRules.get().castLimit(poise);
            if (poise > 0) lines.add(Component.literal("每段削韧 " + poise + (limit > poise ? "，每次施放最多 " + limit : "")));
        }
    }

    private static void heartDetails(List<Component> lines, PanelContext c, TechniqueDefinition definition, HeartMethod heart) {
        String elements = definition.elements().isEmpty() ? "五行"
                : String.join("、", elements(c, definition));
        switch (heart) {
            case HeartMethod.Attack attack -> {
                bonus(lines, "常驻攻击", attack.attack(), " 点");
                bonus(lines, "常驻固定破防", attack.flatPenetration(), " 点");
                attack.extra().ifPresent(extra -> {
                    String action = attack.direction() == HeartMethod.Direction.SPELL ? elements + "法术"
                            : attack.direction().weapon() ? attack.direction().title() + "系" : "";
                    action += extra.paidOnly() ? "耗灵绝技" : extra.artOnly() ? "绝技"
                            : attack.direction().weapon() ? "攻击" : "";
                    bonus(lines, action + "命中额外伤害基数", extra.amount(), " 点");
                });
            }
            case HeartMethod.Defense defense -> {
                DefenseHeartText.appendBonuses(lines, defense);
                defense.extra().ifPresent(extra -> {
                    String hold = defense.direction().weapon() ? "持" + defense.direction().title() + "受到" : "受到";
                    String incoming = defense.direction() == HeartMethod.Direction.SPELL ? elements + "伤害" : switch (extra.guard()) {
                        case NONE -> "攻击";
                        case MELEE -> "近战攻击";
                        case RANGED -> "投射物或五行法术";
                    };
                    bonus(lines, hold + incoming + "时额外防御", extra.amount(), " 点");
                });
            }
            case HeartMethod.Spirit spirit -> {
                bonus(lines, "常驻灵力上限", spirit.capacity(), " 点");
                bonus(lines, "常驻自然回灵", spirit.recoveryQuarters() / 4.0, " 点/秒");
                bonus(lines, "每批基础修为", spirit.cultivation(), " 点");
                bonus(lines, "灵石修炼每批额外修为", spirit.stoneExtra(), " 点");
            }
        }
    }

    private static void bonus(List<Component> lines, String label, double value, String unit) {
        if (value > 0) lines.add(Component.literal(label + " +" + java.math.BigDecimal.valueOf(value)
                .stripTrailingZeros().toPlainString() + unit));
    }
}
