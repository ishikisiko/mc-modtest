package com.example.yuanxian.sim.runtime.economy;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.exploration.treasure.TechniqueFragmentItem;
import com.example.yuanxian.legacy.RubbingItem;
import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.sim.commerce.SupplyRules;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** 一本秘籍有哪些来路，供 JEI 的信息页显示。上架、竞拍和订购条件直接取天衡殿的规则。 */
public final class ManualSources {
    private record City(String region, String name) { }

    private static final List<City> CITIES = List.of(
            new City("donghuang", "东荒"), new City("lingyue", "灵岳"), new City("beiyuan", "北原"),
            new City("donghai", "东海"), new City("ximo", "西漠"), new City("nanjiang", "南疆"),
            new City("moyu", "魔域"), new City("zhongzhou", "中州"));
    private static final int LEGACY_TIER = SupplyRules.tierOf(2, 4);
    private static final int FINAL_ART_TIER = SupplyRules.tierOf(4, 4);
    private static final Set<String> SECT_PUBLIC = sectPublic();

    private ManualSources() { }

    public static List<String> of(RegistryAccess registry, ResourceLocation id, boolean craftable) {
        var definition = ModCultivationRegistries.technique(registry, id).orElseThrow();
        var realm = definition.requirements().minimumRealm().orElseThrow().getPath();
        int grade = definition.grade();
        var band = TianhengMarkets.rules().bands().get(realm);
        var cities = CITIES.stream().filter(city -> realm.equals(TianhengMarkets.rules().regions().get(city.region())))
                .map(City::name).collect(Collectors.joining("、"));
        var lines = new ArrayList<String>();
        definition.previous().ifPresent(previous -> lines.add("研读前要先学会《" + name(registry, previous) + "》。"));
        if (com.example.yuanxian.combat.art.MentorshipSwordArt.find(id).isPresent()) {
            lines.add("拜入传授这门剑术的师父门下，向师父领取抄本。");
            return List.copyOf(lines);
        }
        if (com.example.yuanxian.combat.definition.BasicCombat.manual(id)) {
            lines.add("目前由管理员命令发放。");
            return List.copyOf(lines);
        }
        if (craftable) lines.add("可以在工作台合成，配方见合成页。");
        if (SECT_PUBLIC.contains(id.getPath())) lines.add("加入任何宗门后，都能在宗门经架免费借阅。");
        var heritage = registry.registryOrThrow(ModCultivationRegistries.HERITAGES).stream()
                .filter(chain -> chain.exclusive() && chain.contains(id)).findFirst();
        if (heritage.isPresent()) {
            var chain = heritage.get();
            lines.add(Component.translatable(chain.translationKey()).getString() + "传承第 " + (chain.indexOf(id) + 1)
                    + " 卷。拜入传承这一脉的宗门，到经架借阅。外宗修士可以攒交情和供货信誉，在宗门琳琅阁办客卿传法。");
        } else if (TianhengMarkets.legacy(id)) {
            if (id.getPath().equals("fenying_bu")) lines.add("击败照影妖会掉水显绢卷，拿到水里右键就变成这本秘籍。照影妖在沼泽和河岸。");
            var rubbing = RubbingItem.of(id);
            if (rubbing != null) lines.add("击败守护者后用纸拓下碑文，拿着" + rubbing.getDescription().getString() + "右键制符案，誊写成这本秘籍。需要 "
                    + RubbingItem.PAPER + " 张素符纸和 " + RubbingItem.INK + " 份朱砂灵墨。");
            lines.add("东海、西漠、南疆、魔域、中州的琳琅阁能办暗市遗迹寻访，需商行信誉 " + LEGACY_TIER + " 档，等七天。");
        } else if (TianhengMarkets.finalArt(id)) {
            lines.add("参加中州远征并击败化神首领，领报酬时可以选这一本。信誉满 " + FINAL_ART_TIER + " 档后，也能在中州琳琅阁办化神绝技特订。");
        } else {
            int tier = TianhengMarkets.manualTier(realm, grade, false);
            int shelf = TianhengMarkets.manualTier(realm, grade, true);
            // 炼气绝技只上拍，筑基到元婴的绝技常年在架，其余功法每日轮换。
            var art = ArtDefinition.find(id).flatMap(ArtDefinition::realmTimeline);
            boolean entry = TianhengMarkets.rules().entry().contains(id);
            if (entry) lines.add(cities + "琳琅阁的入门常备，每天都有，不看商行信誉。");
            else if (band.stocks(grade) && art.filter(spec -> spec.realm() == 0).isEmpty())
                lines.add(cities + "琳琅阁" + (art.isPresent() ? "常年有货" : "轮换上架")
                        + (shelf == 0 ? "，不看商行信誉。" : "，需商行信誉 " + shelf + " 档。"));
            if (grade > band.shopGrade()) lines.add(cities + "拍卖厅可能上拍，出价需商行信誉 " + tier + " 档。");
            lines.add("想直接订这一本，到" + cities + "或更高境界的州城，在琳琅阁办" + (grade == 4 ? "天品订购" : "指名订购")
                    + "，需商行信誉 " + TianhengMarkets.manualTier(realm, Math.max(3, grade), false) + " 档。");
        }
        if (TechniqueFragmentItem.eligible(id, definition))
            lines.add("三张同名残卷可以合成一本。残卷出自" + cities + "的古迹赤匣、野外宝箱和兽潮首领。");
        if (heritage.isEmpty()) lines.add(grade == 4 ? "天骄邪修偶尔掉落。" : "邪修偶尔掉落。");
        lines.add("各种途径的做法见《修行入门录》的「怎样得到功法」。");
        return List.copyOf(lines);
    }

    private static String name(RegistryAccess registry, ResourceLocation id) {
        return ModCultivationRegistries.technique(registry, id)
                .map(definition -> Component.translatable(definition.translationKey()).getString()).orElse(id.toString());
    }

    private static Set<String> sectPublic() {
        try (var stream = BuiltinResources.open("/data/yuanxian/world_sim/rules.json")) {
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonObject("player").getAsJsonObject("scripture_hall").getAsJsonArray("public_techniques")
                    .asList().stream().map(value -> value.getAsString()).collect(Collectors.toUnmodifiableSet());
        } catch (IOException failure) {
            throw new IllegalStateException("无法读取宗门公开功法", failure);
        }
    }
}
