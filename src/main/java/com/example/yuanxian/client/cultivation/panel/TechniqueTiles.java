package com.example.yuanxian.client.cultivation.panel;

import com.example.yuanxian.combat.runtime.DefenseRules;
import com.example.yuanxian.combat.runtime.PoiseRules;
import com.example.yuanxian.cultivation.technique.DefenseHeartText;
import com.example.yuanxian.client.combat.ClientSkillBindings;
import com.example.yuanxian.client.cultivation.ManualIcons;
import com.example.yuanxian.combat.SkillBindingRules;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.cultivation.TechniqueProgress;
import com.example.yuanxian.cultivation.data.TechniqueEffects;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules;
import com.example.yuanxian.npc.NpcDialogueDetails;
import com.example.yuanxian.cultivation.data.HeartMethod;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.SchoolDefinition;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueTraits;
import com.example.yuanxian.cultivation.fate.ability.FateAbilityDefinition;
import com.example.yuanxian.cultivation.observation.ObservationRules;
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
        if(ObservationRules.ID.equals(id))return ObservationRules.bundled().name();
        var set = ArmorSetRules.skill(id);
        if (set.isPresent()) return set.get().name();
        var ability=FateAbilityDefinition.find(id);
        if(ability.isPresent())return ability.get().name();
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
        if (ObservationRules.ID.equals(id) || FateAbilityDefinition.find(id).isPresent() || ArmorSetRules.skill(id).isPresent())
            return PanelAssets.category(TechniqueCategory.ACTIVE);
        var technique = c.technique(id).orElse(null);
        if (technique == null) return PanelAssets.technique(id, null);
        if (technique.category() == TechniqueCategory.MOVEMENT && technique.effects().isPresent())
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
        String label=ArmorSetRules.skill(hit.id()).isPresent()?"套装":ObservationRules.ID.equals(hit.id())?"基础":FateAbilityDefinition.find(hit.id()).isPresent()?"天命":grade(c,d);int chipWidth=Math.min(w-4,f.width(label)+4);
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
        if(ObservationRules.ID.equals(id)) {
            var rules=ObservationRules.bundled();
            lines.add(Component.literal("达到").append(com.example.yuanxian.exploration.ExplorationRuntime.realmText(rules.unlock()))
                    .append("后自动获得，需自行分配技能槽位。"));
            lines.add(Component.literal("观察准星指向且无遮挡的目标，判断其修为。"));
            lines.add(Component.literal("对方修为不高于你时，能看清具体修为。"));
            lines.add(Component.literal("同一大境界内，高出 "+rules.exactDistance()+" 个小境界以内仍能看清，再高只显示区间。"));
            lines.add(Component.literal("对方的大境界高于你时，无法看清修为。"));
            lines.add(Component.literal(String.format(Locale.ROOT,"观察距离 %.1f 格 · 冷却 %.1f 秒 · 不消耗灵力",rules.range(),rules.cooldownTicks()/20.0)));
            return lines;
        }
        var ability=FateAbilityDefinition.find(id);
        if(ability.isPresent()) {
            var a=ability.get();
            String fateName=Optional.ofNullable(c.fateDefinitions().get(a.requiredFate().toString()))
                    .map(fate->c.text(fate.translationKey())).orElse(a.requiredFate().toString());
            lines.add(Component.literal("天命主动能力 · "+fateName));
            lines.add(Component.literal(a.description()));
            long cap=c.spiritualPowerCap();
            lines.add(Component.literal(String.format(Locale.ROOT,"耗灵 %d（上限的 %s%%，向上取整，至少 %d） · 冷却 %.1f 秒",
                    a.cost(cap),java.math.BigDecimal.valueOf(a.costFraction()).movePointRight(2).stripTrailingZeros().toPlainString(),
                    a.minimumCost(),a.cooldownTicks()/20.0)));
            lines.add(Component.literal(String.format(Locale.ROOT,"范围半径 %.1f 格",a.radius())));
            if(!a.granted(c.fates(),c.registries()))lines.add(Component.literal("所需天命未确认、已禁用或不可用"));
            return lines;
        }
        if(d==null){lines.add(c.unavailable(id));return lines;}
        lines.add(Component.literal(grade(c,d)+" · "+category(c,d)));
        var progress=c.profile().learnedTechniques().get(id);
        if(progress!=null)lines.add(Component.translatable("screen.yuanxian.cultivation.mastery",progress.masteryPoints()));
        if(progress!=null)com.example.yuanxian.cultivation.growth.TechniqueGrowthRules.bundled().find(id).ifPresent(growth->{
            lines.add(Component.literal("修习阶段："+com.example.yuanxian.cultivation.growth.TechniqueGrowthRules.bundled().stageNames().get(growth.stage(progress.masteryPoints()))));
            lines.add(Component.literal("成长收益："+TechniqueGrowthPage.currentEffects(c,id)));
            lines.add(Component.literal("选择后点击「修习与参悟」查看潜力与承接关系"));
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

    public record NpcReading(String discipline, List<Component> practice, List<Component> effects, List<Component> study) {}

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
            if (spec != null && spec.stage(progress.masteryPoints()) > 0)
                practice.add(Component.literal("修习加成：" + TechniqueGrowthPage.currentEffects(spec, progress)));
        }
        if (d == null) {
            lines.add(Component.literal("当前无法读取这门功法的资料。"));
            return new NpcReading("", practice, lines, List.of());
        }
        d.effects().flatMap(TechniqueEffects::active).ifPresent(active -> {
            var wave = CombatStyles.bundled().skill(active.skill()).orElse(null);
            if (wave == null) return;
            var growth = TechniqueCombatGrowth.fromProgress(progress, id, d);
            var skill = growth.wave(wave, id);
            long low = TechniqueGrowth.cost(skill.qiCost(active.qiCost(), 0), growth.costMultiplier());
            long full = TechniqueGrowth.cost(skill.qiCost(active.qiCost(), 255), growth.costMultiplier());
            lines.add(Component.literal("耗灵 " + low + "，蓄满后 " + full + "，最多命中 " + skill.maximumTargets() + " 个目标"));
            lines.add(Component.literal(String.format(Locale.ROOT, "距离 %.1f 格，蓄满后 %.1f 格", skill.range(), skill.range(255))));
            lines.add(Component.literal(String.format(Locale.ROOT, "蓄满需 %.2f 秒，蓄满冷却 %.2f 秒",
                    skill.chargeTicks() / 20.0, skill.cooldownTicks(255) / 20.0)));
        });
        effects(lines, c, id, d, progress, realm);
        var conditions = new ArrayList<Component>();
        study(conditions, c, id, d);
        String school = school(c, d).map(Component::getString).orElse("");
        var disciplines = new ArrayList<String>();
        if (!school.isEmpty()) disciplines.add(school);
        for (String element : elements(c, d)) {
            if (!school.equals(element) && !school.equals(element + "法")) disciplines.add(element);
        }
        return new NpcReading(String.join(" · ", disciplines), practice, lines, conditions);
    }

    private static Optional<Component> school(PanelContext c, TechniqueDefinition d) {
        return d.school().flatMap(school -> ModCultivationRegistries.school(c.registries(), school))
                .map(SchoolDefinition::translationKey).map(Component::translatable);
    }

    private static List<String> elements(PanelContext c, TechniqueDefinition d) {
        return d.elements().stream().map(e -> c.elementName(e).getString()).toList();
    }

    private static void study(List<Component> lines, PanelContext c, ResourceLocation id, TechniqueDefinition d) {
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
        var conditions=new ArrayList<String>();
        d.requirements().minimumRealm().ifPresent(realm -> conditions.add(d.requirements().minimumStage()
                .map(stage -> c.stageName(realm, stage)).orElseGet(() -> c.realmName(realm)).getString()));
        d.requirements().minimumElementAptitudes().forEach((element, points) ->
                conditions.add(c.elementName(element).getString() + " ≥ " + points + " 点"));
        lines.add(Component.literal("修习条件："+(conditions.isEmpty()?"无":String.join(" · ",conditions))));
    }

    private static void effects(List<Component> lines, PanelContext c, ResourceLocation id, TechniqueDefinition d,
                                TechniqueProgress progress, ResourceLocation realmId) {
        if (com.example.yuanxian.cultivation.fate.FateReworkRules.HEART_ID.equals(id)) {
            heartDetails(lines, c, d, com.example.yuanxian.cultivation.fate.SacredHeart.defenseAt(realmId));
        } else {
            HeartTechniques.method(d).ifPresent(heart -> heartDetails(lines, c, d, heart));
        }
        if (d.category() == TechniqueCategory.MOVEMENT) {
            var growth = TechniqueCombatGrowth.fromProgress(progress, id, d);
            var rules = DefenseRules.get();
            d.effects().flatMap(e -> e.movement()).ifPresent(base -> {
                var move = growth.dodge(base);
                lines.add(Component.literal("闪身 · 保护 " + move.invulnerableTicks() + " 刻 · 冷却 "
                        + move.cooldownTicks() + " 刻 · 空闪耗灵 " + move.qiCost()));
            });
            d.effects().flatMap(e -> e.guard()).ifPresent(guard -> {
                String zone = guard.allAround() ? "全身" : "正面";
                String rate = Math.round(guard.reduction()*100) + "%";
                if (guard.ranged() != guard.reduction()) rate = "近战 " + rate + "，远程 " + Math.round(guard.ranged()*100) + "%";
                lines.add(Component.literal("护身 · " + zone + "减伤 " + rate));
                if (!id.getPath().equals("buhuai_shen"))
                    lines.add(Component.literal("单次上限 " + Math.round(growth.guardCap(rules.guardCap()))
                            + (guard.casting() ? " · 可以出招" : "")));
            });
            lines.add(Component.translatable("combat." + id.getNamespace() + ".art." + id.getPath() + ".description"));
            var effect = rules.specials().get(id.getPath());
            if (effect != null) lines.add(Component.literal((effect.cost() == 0 ? "" : "触发耗灵 " + effect.cost() + " · ")
                    + "间隔 " + effect.cooldown() / 20.0 + " 秒"));
        }
        ArtDefinition.find(id).ifPresent(art->{
            lines.add(Component.translatable("combat."+id.getNamespace()+".art."+id.getPath()+".description"));
            art.realmTimeline().ifPresent(spec -> {
                lines.add(Component.literal(spec.role() + "  全招最多 " + spec.targets() + " 敌，每敌最多 "
                        + spec.perEnemy() + " 段"));
                var byGroup = new java.util.LinkedHashMap<Integer, java.util.List<com.example.yuanxian.combat.art.RealmArtTimeline.Strike>>();
                for (var strike : spec.strikes()) byGroup.computeIfAbsent(strike.group(), ignored -> new ArrayList<>()).add(strike);
                for (var strikes : byGroup.values()) {
                    var strike = strikes.getFirst();
                    String rate = scale(strike.base()) + (strike.peak() > 0 ? "／" + scale(strike.peak()) : "");
                    lines.add(Component.literal(strike.label() + "  " + rate
                            + (strikes.size() > 1 ? "，共 " + strikes.size() + " 段" : "")));
                }
            });
            art.realmRange().ifPresent(reach -> {
                String range = "距离 " + String.format(Locale.ROOT, "%.1f", reach).replaceFirst("\\.0$", "") + " 格";
                lines.add(Component.literal(range));
            });
            lines.add(Component.literal("灵力 "+art.qiCost()+" · 冷却 "+String.format(Locale.ROOT,"%.1f",art.cooldownTicks()/20.0)+" 秒"));
        });
        if (d.category() == TechniqueCategory.ACTIVE) {
            int poise = PoiseRules.get().techniques().getOrDefault(id.getPath(), 0);
            int limit = (int) PoiseRules.get().castLimit(poise);
            if (poise > 0) lines.add(Component.literal("每段削韧 " + poise + (limit > poise ? "，每次施放最多 " + limit : "")));
        }
        if(!d.isCore() && SkillBindingRules.kind(id,d)==SkillBindingRules.Kind.NONE)
            lines.add(Component.literal("此功法没有主动施放入口"));
    }

    private static String scale(int percentage) {
        return java.math.BigDecimal.valueOf(percentage, 2).stripTrailingZeros().toPlainString() + "X";
    }

    private static void heartDetails(List<Component> lines, PanelContext c, TechniqueDefinition definition, HeartMethod heart) {
        lines.add(Component.literal("栏位 " + heart.slot().title() + " · " + heart.direction().title()));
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
