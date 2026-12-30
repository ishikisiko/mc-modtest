package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.client.combat.ClientMartialFates;
import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.client.cultivation.ClientSpiritBodies;
import com.example.yuanxian.client.cultivation.panel.FatePresentation;
import com.example.yuanxian.client.cultivation.panel.PanelContext;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.fate.EverlastingRules;
import com.example.yuanxian.cultivation.fate.FatePointGrant;
import com.example.yuanxian.cultivation.fate.FateReworkRules;
import com.example.yuanxian.cultivation.fate.MartialLegacy.Form;
import com.example.yuanxian.cultivation.fate.MartialNetwork;
import com.example.yuanxian.cultivation.fate.FateDefinition;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/** 天命的图标和说明。 */
final class Fates {
    private static final Map<String, String> ICONS = Map.ofEntries(
            Map.entry("alchemist_descendant", "gourd"), Map.entry("alchemy_prodigy", "pill"), Map.entry("beast_forms", "beast"),
            Map.entry("beast_hunter", "target"), Map.entry("bright", "star"), Map.entry("burning_star", "meteor"), Map.entry("clod", "rock"),
            Map.entry("earth_affinity", "earth"), Map.entry("earth_spirit_body", "pillar"), Map.entry("everlasting_embryo", "turtle"),
            Map.entry("fire_affinity", "fire"), Map.entry("fire_spirit_body", "firewheel"), Map.entry("flawless_dao_heart", "timind"),
            Map.entry("forging_prodigy", "anvil"), Map.entry("general_star", "flag"), Map.entry("heavy_hand", "hammer"),
            Map.entry("herbal_lore", "herb"), Map.entry("hold_the_pass", "gate2"), Map.entry("innate_strength", "fist"),
            Map.entry("innate_sword_heart", "swordlotus"), Map.entry("keen_senses", "search"), Map.entry("lightfoot", "feather"),
            Map.entry("martial_courage", "crown"), Map.entry("metal_affinity", "metal"), Map.entry("metal_spirit_body", "armor"),
            Map.entry("open_meridians", "qi"), Map.entry("phoenix_body", "phoenix"), Map.entry("piercing_spear", "spear"),
            Map.entry("pill_aegis", "tidan"), Map.entry("primordial_sword_bone", "swordring"), Map.entry("robust", "hp"),
            Map.entry("sacred_earth_embryo", "quake"), Map.entry("school_insight", "scroll"), Map.entry("sect_kinship", "torii"),
            Map.entry("starter_wealth", "stone"), Map.entry("sword_obsession", "slash"), Map.entry("tempered_bones", "bone"),
            Map.entry("treasure_sense", "chest"), Map.entry("unyielding", "def"), Map.entry("water_affinity", "water"),
            Map.entry("water_spirit_body", "tide"), Map.entry("wind_step", "airstep"), Map.entry("wood_affinity", "wood"),
            Map.entry("wood_spirit_body", "tiwood"));

    private Fates() { }

    static String icon(String id) { return ICONS.getOrDefault(ResourceLocation.parse(id).getPath(), "star"); }

    static String color(PanelContext c, String id) {
        var def = c.fateDefinitions().get(id);
        return def == null || !active(c, id) ? null : tint(def);
    }

    static boolean active(PanelContext c, String id) {
        var def = c.fateDefinitions().get(id);
        return def != null && c.profile() != null && def.active(c.profile().spiritualRoot());
    }

    static String tint(FateDefinition def) { return String.format("#%06x", FatePresentation.color(def.tier()) & 0xffffff); }

    /** 名字、作用和逐条数值，不带玩家自己的进度。 */
    static Tip describe(String id, FateDefinition def, String warning) {
        if (def == null) return Tip.of("失传的天命", id).icon("star");
        var lines = FatePresentation.description(def);
        var tip = Tip.of(lines.getFirst().getString(), warning, Board.BAD).icon(icon(id));
        tip.text(lines.get(1).getString());
        if (lines.size() > 2) tip.rule();
        for (var line : lines.subList(2, lines.size())) {
            String text = line.getString();
            int colon = text.lastIndexOf(": "), plus = text.lastIndexOf(" +");
            if (colon > 0) tip.pair(text.substring(0, colon), text.substring(colon + 2));
            else if (plus > 0) tip.pair(text.substring(0, plus), text.substring(plus + 1));
            else tip.text(text);
        }
        return tip;
    }

    static Tip tip(PanelContext c, String id) {
        var def = c.fateDefinitions().get(id);
        if (def == null) return Tip.of("失传的天命", id).icon("star");
        var tip = describe(id, def, active(c, id) ? "" : "当前灵根不合，没有生效");
        var snapshot = ClientCultivationState.snapshot().orElse(null);
        if (snapshot == null) return tip;
        switch (ResourceLocation.parse(id).getPath()) {
            case "school_insight" -> {
                String school = snapshot.schoolInsight().school();
                if (!school.isEmpty()) tip.rule().pair("已定流派", ModCultivationRegistries.school(c.registries(), ResourceLocation.parse(school))
                        .map(each -> c.text(each.translationKey())).orElse(school));
            }
            case "general_star" -> {
                var state = ClientMartialFates.local();
                if (state == null || !state.banner()) break;
                var names = new ArrayList<String>();
                var stages = FateReworkRules.get().stages();
                for (int i = 0; i < stages.size(); i++)
                    if ((state.stages() & 1 << i) != 0) names.add(c.text("cultivation.realm.yuanxian." + stages.get(i).realm().getPath()));
                tip.rule().pair("幡中战影", names.isEmpty() ? "还没有" : String.join("、", names));
            }
            case "beast_forms" -> {
                var state = ClientMartialFates.local();
                if (state == null) break;
                tip.rule();
                for (var form : Form.values()) tip.pair(form.title, form == state.selected() && form.known(state.forms()) ? "正用着"
                        : form.known(state.forms()) ? "已悟出" : "还没悟出");
            }
            case "everlasting_embryo" -> {
                var rules = EverlastingRules.get();
                var value = snapshot.everlasting();
                double step = rules.creditStep();
                tip.rule().head("已经攒下").pair("生命上限", StatSheet.signed(value.health().points(step)))
                        .pair("肉身防御", StatSheet.signed(value.defense().points(step))).pair("攻击", StatSheet.signed(value.attack().points(step)));
                var annual = rules.at(c.profile().realmId().toString());
                if (annual.empty()) tip.text("进入炼气后开始成长。");
                else tip.head("现在每年").pair("生命上限", StatSheet.signed(annual.health() * step))
                        .pair("肉身防御", StatSheet.signed(annual.defense() * step)).pair("攻击", StatSheet.signed(annual.attack() * step));
            }
            case "phoenix_body" -> {
                var phoenix = ClientSpiritBodies.phoenix();
                if (phoenix == null) break;
                tip.rule().pair(phoenix.label(), phoenix.value());
                phoenix.notes().forEach(tip::text);
            }
            case "metal_spirit_body" -> {
                var details = ClientSpiritBodies.details();
                if (!details.isEmpty()) tip.rule();
                details.forEach(line -> tip.text(line.getString()));
            }
            default -> { }
        }
        for (String key : AptitudeRules.get().ids()) {
            if (!def.effects().containsKey(key + com.example.yuanxian.aptitude.FateAptitudes.SUFFIX)) continue;
            long points = FatePointGrant.credited(snapshot.aptitudes(), key);
            if (points > 0) tip.dim(c.text("fate.yuanxian.effect." + key + com.example.yuanxian.aptitude.FateAptitudes.SUFFIX) + "已计入 " + points + " 点");
        }
        return tip;
    }

    /** 万兽真形能换形态，其余天命点了没有动作。 */
    static List<Popup.Entry> forms() {
        var state = ClientMartialFates.local();
        var out = new ArrayList<Popup.Entry>();
        if (state == null || state.forms() == 0) return out;
        var icons = Map.of(Form.WOLF, "beast", Form.TIGER, "bolt", Form.APE, "quake", Form.DRAGON, "dragon");
        for (var form : Form.values()) {
            boolean known = form.known(state.forms());
            out.add(new Popup.Entry(icons.get(form), form.title, known ? form.effect : form.requirement, known, null,
                    () -> PacketDistributor.sendToServer(new MartialNetwork.Select(form))).chosen(form == state.selected() && known));
        }
        return out;
    }
}
