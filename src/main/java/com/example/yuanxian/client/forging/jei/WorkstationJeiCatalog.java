package com.example.yuanxian.client.forging.jei;

import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.alchemy.PillQuality;
import com.example.yuanxian.client.forging.jei.WorkstationJeiCategory.Station;
import com.example.yuanxian.enchanting.EnchantingRules;
import com.example.yuanxian.entity.flight.SwordRefinement;
import com.example.yuanxian.entity.flight.SwordTier;
import com.example.yuanxian.forging.ForgingRules;
import com.example.yuanxian.forging.FoundryRules;
import com.example.yuanxian.forging.IngotRecipes;
import com.example.yuanxian.forging.MaterialGrades;
import com.example.yuanxian.forging.SwordForge;
import com.example.yuanxian.forging.WeaponUpgrade;
import com.example.yuanxian.forging.WorkshopRules;
import com.example.yuanxian.forging.array.DingCrafting;
import com.example.yuanxian.forging.array.ForgingArrayRules.Tier;
import com.example.yuanxian.industry.IndustrialRecipe;
import com.example.yuanxian.industry.IndustryRules;
import com.example.yuanxian.kitchen.FoodTier;
import com.example.yuanxian.kitchen.KitchenRules;
import com.example.yuanxian.storagebag.StorageBagRules;
import com.example.yuanxian.talisman.TalismanContent;
import com.example.yuanxian.talisman.TalismanRules;
import com.example.yuanxian.talisman.array.TalismanArrayLayout;
import com.example.yuanxian.tempering.BodyTempering;
import com.example.yuanxian.tempering.TemperingRules;
import com.example.yuanxian.tempering.TubMenu;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

final class WorkstationJeiCatalog {
    static final String DING = "yuanxian:forging_table";
    static final String ARRAY = "yuanxian:forging_array_controller";
    private static final String ANVIL = "yuanxian:forging_anvil";
    private static final String ASSEMBLY = "yuanxian:assembly_table";
    private static final String DESK = "yuanxian:talisman_desk";
    private static final String PRESS = "yuanxian:talisman_array_core";
    private static final String TUB = "yuanxian:bath_tub";
    static final List<Station> STATIONS = stations();

    private WorkstationJeiCatalog() {}

    private static List<Station> stations() {
        var stations = new ArrayList<Station>();
        var processes = new LinkedHashMap<String, List<IndustrialRecipe>>();
        for (var recipe : IndustryRules.recipes()) {
            if (!recipe.equipment()) processes.computeIfAbsent(recipe.station(), key -> new ArrayList<>()).add(recipe);
        }
        processes.forEach((key, recipes) -> {
            // 同一工序可能由不同炉体执行，工坊图纸仍可打开全部设备页。
            var catalysts = new ArrayList<String>();
            recipes.stream().map(recipe -> IndustryRules.stationBlock(key, recipe.realm()))
                    .distinct().forEach(catalysts::add);
            catalysts.add("yuanxian:workshop_blueprint");
            stations.add(new Station("industry/" + key, IndustryRules.stationName(key), catalysts,
                    () -> processesFor(recipes)));
        });
        stations.add(new Station("furnace_orders", "炉方", List.of(DING, ARRAY), WorkstationJeiCatalog::furnace));
        stations.add(new Station("weapon_work", "器物改造", List.of(DING, ARRAY, ANVIL, ASSEMBLY),
                WorkstationJeiCatalog::improvements));
        stations.add(new Station("alchemy", "炼丹", List.of("yuanxian:alchemy_furnace", "yuanxian:alchemy_array_controller"),
                WorkstationJeiCatalog::alchemy));
        stations.add(new Station("talisman", "制符", List.of(DESK, PRESS), WorkstationJeiCatalog::talismans));
        stations.add(new Station("kitchen", "灵膳", List.of("yuanxian:kitchen_stove", "yuanxian:kitchen_board", "yuanxian:kitchen_mill"),
                WorkstationJeiCatalog::kitchen));
        stations.add(new Station("storage_bags", "储物袋炼制", List.of(DING, ARRAY), WorkstationJeiCatalog::bags));
        stations.add(new Station("array_stones", "炼制阵石", List.of(DING), WorkstationJeiCatalog::stones));
        stations.add(new Station("body_tempering", "淬体", List.of(TUB), WorkstationJeiCatalog::baths));
        return List.copyOf(stations);
    }

    static Component realm(ResourceLocation id) {
        return Component.translatable("cultivation.realm." + id.getNamespace() + "." + id.getPath());
    }

    private static MutableComponent text(String value) { return Component.literal(value); }

    private static ItemStack stack(String item) { return ForgingJeiCategory.stack(item); }

    private static String path(String item) { return ResourceLocation.parse(item).getPath(); }

    private static String furnace(Tier tier) { return tier == Tier.NONE ? DING : ARRAY; }

    private static Component tier(Tier tier) {
        return tier == Tier.NONE ? text("可用普通炼器鼎") : text("最低炉体 ").append(tier.label());
    }

    private static WorkstationJeiRecipe entry(String id, String operation, Map<String, Integer> costs,
                                               ItemStack result, String station, Component... notes) {
        return new WorkstationJeiRecipe(id, text(operation), costs, result, station, "", List.of(notes));
    }

    private static LinkedHashMap<String, Integer> withInput(String item, Map<String, Integer> materials) {
        var costs = new LinkedHashMap<String, Integer>();
        costs.put(item, 1);
        materials.forEach((key, amount) -> costs.merge(key, amount, Integer::sum));
        return costs;
    }

    private static List<WorkstationJeiRecipe> processesFor(List<IndustrialRecipe> recipes) {
        var entries = new ArrayList<WorkstationJeiRecipe>();
        for (var recipe : recipes) {
            var output = IndustryRules.stack(recipe.product(), recipe.count());
            var operation = output.getHoverName().copy();
            if (!recipe.variant().isEmpty()) operation.append(" · " + recipe.variant());
            var notes = new ArrayList<Component>();
            notes.add(text(recipe.seconds() + " 秒　" + recipe.watts() + " 工能/秒"));
            notes.add(text("境界 ").append(realm(ResourceLocation.parse(IndustryRules.config().classes().get(recipe.realm()))))
                    .append(recipe.station().equals("talisman") ? " · 每个印头一批" : " · 每台一批"));
            var grade = MaterialGrades.forIngot(recipe.product());
            if (grade != null) notes.add(text("材阶 " + grade.label() + "　定阶件 ").append(stack(grade.component()).getHoverName()));
            if (recipe.station().equals("talisman")) notes.add(text("每 "+IndustryRules.config().talismanYield()+" 张消耗 1 枚下品灵石"));
            if (recipe.station().equals("alchemy")) notes.add(text("显示满产数量，按回灵丹方逐颗判定品质"));
            if (recipe.station().equals("etching_table") && recipe.inputs().containsKey(IndustryRules.LIGHTNING))
                notes.add(text("每次自然落雷可代替一张引雷符"));
            var coProducts = recipe.outputs().entrySet().stream().filter(e -> !e.getKey().equals(recipe.product()))
                    .map(e -> IndustryRules.stack(e.getKey(),e.getValue())).toList();
            entries.add(new WorkstationJeiRecipe(recipe.id(), operation, recipe.inputs(), output,
                    IndustryRules.stationBlock(recipe.station(),recipe.realm()), "", notes, List.of(), coProducts));
        }
        return List.copyOf(entries);
    }

    private static List<WorkstationJeiRecipe> furnace() {
        return IngotRecipes.all().stream().map(recipe -> {
            String operation = switch (recipe.operation()) {
                case MELT -> "炼锭";
                case PACK -> "压块";
                case UNPACK -> "拆块";
                case EXPAND -> "铸造构件";
                case PATTERN -> "制作器谱";
            };
            var notes = new ArrayList<Component>();
            notes.add(tier(recipe.minimumTier()));
            recipe.realm().ifPresent(id -> notes.add(text("所需境界 ").append(realm(id))));
            if (recipe.operation() == IngotRecipes.Operation.PATTERN) notes.add(text("手持器谱右键研读"));
            if (!recipe.label().isEmpty()) operation += " · " + recipe.label();
            recipe.returns().forEach((item, count) -> notes.add(text("返还 ").append(stack(item).getHoverName()).append(" ×" + count)));
            String variant = recipe.variant().isEmpty() ? "" : "/" + recipe.variant();
            return new WorkstationJeiRecipe(recipe.operation().name().toLowerCase(java.util.Locale.ROOT)
                    + "/" + recipe.output().getPath() + variant, text(operation), recipe.costs(), recipe.result(),
                    furnace(recipe.minimumTier()), "", notes);
        }).toList();
    }

    private static void addGrades(List<WorkstationJeiRecipe> entries, String item) {
        var current = stack(item);
        var spec = MaterialGrades.piece(current);
        if (spec == null) return;
        var grade = spec.grade();
        while (grade.next() != null) {
            var next = grade.next();
            var output = MaterialGrades.advance(current);
            var costs = new LinkedHashMap<String,Integer>();
            costs.put(item,1);
            costs.put(next.component(), spec.cost());
            var notes = new ArrayList<Component>();
            notes.add(text(MaterialGrades.seconds()+" 秒　"+grade.watts()+" 工能/秒"));
            notes.add(text("保留原装备的特性、品质与磨损比例"));
            if (spec.kind().equals("pickaxe")) notes.add(text("采掘 "+grade.pickName()+" → "+next.pickName()));
            entries.add(new WorkstationJeiRecipe("grade/"+path(item)+"/"+next.rank(),
                    text("覆锻  "+grade.label()+" → "+next.label()), costs, output, grade.realm() >= 2 ? ARRAY : DING,
                    "", notes));
            current = output;
            grade = next;
        }
    }

    private static List<WorkstationJeiRecipe> improvements() {
        var entries = new ArrayList<WorkstationJeiRecipe>();
        var rules = WorkshopRules.get();
        for (var step : IndustryRules.recipes()) {
            if (!step.equipment()) continue;
            addGrades(entries, step.product());
        }
        addGrades(entries, "yuanxian:zhuji_baiqing_lingyun_gauntlet");
        var handles = FoundryRules.get().handles().stream().map(handle -> stack("yuanxian:" + handle.id() + "_handle")).toList();
        for (var spec : DingCrafting.recipes()) {
            var recipe = spec.definition();
            String item = recipe.output();
            addUpgrade(entries, item, WeaponUpgrade.RECAST);
            addUpgrade(entries, item, WeaponUpgrade.REFINE);
            if (!spec.craft().flyingSword() && !DingCrafting.requiresDing(recipe.id())) {
                for (String trait : recipe.traits()) {
                    entries.add(entry("infuse/" + recipe.id() + "/" + trait, "成品炼灵",
                            withInput(item, rules.infusionCosts(recipe, trait)), stack(item), DING,
                            Component.translatable("forging.yuanxian.trait." + trait),
                            tier(spec.tier()), text("原品质继承。可在完整鼎中同时使用辅助火。")));
                }
            }
            if (!spec.craft().flyingSword()) {
                entries.add(entry("repair/" + recipe.id(), "修补", withInput(item, ForgingRules.get().repairCosts(item)),
                        stack(item), ANVIL, text("放入已磨损的成品，修补量取决于耐久和专长。")));
                entries.add(entry("temper/" + recipe.id(), "再锻", withInput(item, rules.training_cost()),
                        stack(item), ANVIL, text("加热后持锤敲击，按累计再锻次数消耗器物历练。")));
            }
            if (spec.craft().usesHandle() && !spec.craft().flyingSword()) {
                entries.add(new WorkstationJeiRecipe("handle/" + recipe.id(), text("更换柄材"), Map.of(item, 1),
                        stack(item), ASSEMBLY, "", List.of(text("选用一种不同的柄材。原工艺、强化与磨损比例保留，旧柄返还。")), handles));
            }
        }
        addSwords(entries);
        return List.copyOf(entries);
    }

    /** 每处每个大境界两条：前几层，和要不凡以上皮骨的最后一层。 */
    private static List<WorkstationJeiRecipe> baths() {
        var rules = TemperingRules.get();
        var entries = new ArrayList<WorkstationJeiRecipe>();
        for (var part : BodyTempering.Part.values()) {
            for (int realm = 0; realm < rules.realms().size(); realm++) {
                int last = (realm + 1) * rules.layersPerRealm(), first = last - rules.layersPerRealm() + 1;
                for (int layer : new int[] {first, last}) {
                    var costs = new LinkedHashMap<String, Integer>();
                    costs.put(TemperingRules.herb(part), rules.herbs());
                    costs.put(rules.carcass(part, layer), 1);
                    costs.put(TubMenu.STONES, rules.stones(layer));
                    var notes = new ArrayList<Component>();
                    notes.add(text("所需境界 ").append(realm(ResourceLocation.fromNamespaceAndPath("yuanxian", rules.realms().get(realm)))));
                    notes.add(text("浴桶添一桶水，坐 " + rules.seconds() + " 秒练成一层"));
                    if (rules.boss(part, layer) != null)
                        notes.add(stack(rules.boss(part, layer)).getHoverName().copy().append(" 1 份可代替药材和皮骨"));
                    entries.add(new WorkstationJeiRecipe(part.key() + "/" + layer, text("淬").append(TubMenu.name(part))
                            .append(layer == last ? "　第 " + last + " 层" : "　第 " + first + " 至 " + (last - 1) + " 层"),
                            costs, ItemStack.EMPTY, TUB, "", notes));
                }
            }
        }
        return List.copyOf(entries);
    }

    private static void addSwords(List<WorkstationJeiRecipe> entries) {
        for (var sword : SwordTier.values()) {
            String item = BuiltInRegistries.ITEM.getKey(sword.item()).toString();
            var next = sword.next();
            if (next != null) entries.add(entry("sword/" + path(item), "飞剑升档", withInput(item, SwordForge.upgradeCosts(next)),
                    new ItemStack(next.item()), furnace(SwordForge.station(next)),
                    text("所需境界 ").append(realm(next.realm())).append(" · ").append(tier(SwordForge.station(next))),
                    text("在「装备改造」里进行，品质、附魔和祭炼都保留。")));
            for (var line : SwordRefinement.Line.values()) {
                entries.add(entry("sword/" + path(item) + "/" + line.key(), "飞剑祭炼",
                        withInput(item, SwordRefinement.costs(sword, line)), new ItemStack(sword.item()), DING,
                        Component.translatable("screen.yuanxian.ingot_forge.sword." + line.key()).append(" +1 层"),
                        text("在「装备改造」里进行。练歪了去魔域的地火玄鼎洗掉。")));
            }
        }
    }

    private static void addUpgrade(List<WorkstationJeiRecipe> entries, String item, int action) {
        var offer = WeaponUpgrade.offer(stack(item), action);
        if (offer == null) return;
        boolean recast = action == WeaponUpgrade.RECAST;
        var metal = offer.metal();
        var costs = withInput(item, Map.of(metal.output().toString(), offer.count()));
        var detail = recast
                ? text("累计历练至少 " + WeaponUpgrade.requiredExperience() + "（已用于再锻的也算）。每件一次。")
                : text(offer.trait() + "  " + offer.before() + " → " + offer.after());
        var notes = new ArrayList<Component>();
        notes.add(text(recast ? "升至 " : "所需境界 ").append(realm(metal.realm().orElseThrow()))
                .append(" · ").append(tier(metal.minimumTier())));
        notes.add(detail);
        if (recast) notes.add(text("基础数值按 ").append(WeaponUpgrade.recastReference(stack(item)).getHoverName())
                .append("，保留原器物、本体特性和已完成的强化。"));
        entries.add(new WorkstationJeiRecipe((recast ? "recast/" : "refine/") + path(item), text(recast ? "补铸" : "精炼"),
                costs, stack(item), furnace(metal.minimumTier()), "", notes));
    }

    private static List<WorkstationJeiRecipe> alchemy() {
        return AlchemyRules.get().recipes().stream().map(recipe -> {
            var costs = new LinkedHashMap<String, Integer>();
            for (int i = 0; i < recipe.ingredients().size(); i++) costs.merge(recipe.ingredients().get(i), recipe.count(i), Integer::sum);
            costs.put(AlchemyRules.FUEL, recipe.fuelCount());
            String station = recipe.allowsSingle() ? "yuanxian:alchemy_furnace" : "yuanxian:alchemy_array_controller";
            var notes = new ArrayList<Component>();
            notes.add(text("最低炉体：" + recipe.furnaceName() + " · 每炉 " + recipe.durationTicks() / 20.0 + " 秒"));
            notes.add(text("炼丹资质 ≥ " + recipe.requiredAptitude() + "，每炉尝试 " + recipe.outputCount() + " 颗。"));
            if (recipe.qualityCap() < 4) notes.add(text("品质上限：").append(PillQuality.name(recipe.qualityCap())));
            return new WorkstationJeiRecipe(recipe.id(), text("炼制丹药"), costs,
                    stack(recipe.output()).copyWithCount(recipe.outputCount()), station, recipe.formula(), notes);
        }).toList();
    }

    private static List<WorkstationJeiRecipe> talismans() {
        var rules = TalismanRules.get();
        var costs = Map.of("yuanxian:talisman_paper", rules.draw("paper_count"),
                "yuanxian:spiritual_ink", rules.draw("ink_count"));
        var results = new ArrayList<WorkstationJeiRecipe>();
        for (var variant : TalismanContent.VARIANTS) {
            var result = stack("yuanxian:" + variant.itemId());
            var level = variant.realm() == 0 ? text("通用符式") : text("所需境界 " + rules.realms().get(variant.realm() - 1).label());
            int energy = rules.draw("pulses") * rules.draw("power_per_pulse");
            results.add(entry("draw/" + variant.itemId(), "制符案手绘", costs, result, DESK,
                    level, text("每张消耗 " + energy + " 点自身灵力。品质取制符资质。")));
            results.add(entry("press/" + variant.itemId(), "拓符阵印制", costs, result, PRESS,
                    level, text("每枚下品灵石提供 " + TalismanArrayLayout.settings().stoneYield() + " 点阵内灵力。印制每张耗 1 点。")));
        }
        return List.copyOf(results);
    }

    private static List<WorkstationJeiRecipe> kitchen() {
        var rules = KitchenRules.get();
        var entries = new ArrayList<WorkstationJeiRecipe>();
        for (var recipe : rules.preparations) {
            if (recipe.station() == KitchenRules.Station.MILL)
                entries.add(entry(recipe.id(), "石磨研磨", ingredients(recipe), recipe.result(), "yuanxian:kitchen_mill"));
            if (recipe.station() == KitchenRules.Station.BOARD)
                entries.add(entry(recipe.id(), "砧板切配", ingredients(recipe), recipe.result(), "yuanxian:kitchen_board", text("切配需使用厨刀。")));
        }
        for (var recipe : rules.stove) {
            entries.add(entry(recipe.id(), "砖灶烹饪", ingredients(recipe), recipe.result(), "yuanxian:kitchen_stove",
                    text("每块木炭供 " + rules.charcoalBatches + " 炉。")));
            if (!recipe.tiered()) continue;
            for (int tier = 2; tier <= FoodTier.MAX; tier++) {
                var heat = rules.heat(tier);
                var costs = ingredients(recipe);
                costs.put(heat.catalyst().item().toString(), 1);
                entries.add(entry(recipe.id() + "/" + tier, "砖灶烹饪 · " + FoodTier.label(tier).getString(), costs,
                        recipe.result(tier), "yuanxian:kitchen_stove",
                        text("每份用 " + heat.fireCost() + " 点灵火，最低用").append(stack(heat.minimumStone().item().toString()).getHoverName()),
                        text("一份灵料引可做 " + rules.catalystBatches + " 道同阶灵膳。")));
            }
        }
        return List.copyOf(entries);
    }

    private static LinkedHashMap<String, Integer> ingredients(KitchenRules.Recipe recipe) {
        var costs = new LinkedHashMap<String, Integer>();
        for (var ingredient : recipe.ingredients()) costs.put(ingredient.item().toString(), ingredient.count());
        return costs;
    }

    private static List<WorkstationJeiRecipe> bags() {
        var entries = new ArrayList<WorkstationJeiRecipe>();
        var tiers = StorageBagRules.tiers();
        for (var kind : StorageBagRules.Kind.values()) {
            for (int index = 0; index < tiers.size(); index++) {
                var target = tiers.get(index);
                String id = target.itemId(kind);
                var costs = index == 0 ? target.costs()
                        : withInput("yuanxian:" + tiers.get(index - 1).itemId(kind), target.costs());
                entries.add(entry(id, index == 0 ? "炼制储物袋" : "储物袋扩容",
                        costs, stack("yuanxian:" + id), target.station() == StorageBagRules.Station.DING ? DING : ARRAY,
                        text("所需境界 ").append(realm(target.realm())).append(" · " + target.capacity() + " 格"),
                        index == 0 ? text("从炼器鼎打开「储物袋」。") : text("原存货、名称和拾取设置随扩容保留。")));
            }
        }
        return List.copyOf(entries);
    }

    private static List<WorkstationJeiRecipe> stones() {
        return EnchantingRules.RULES.stones().stream().map(stone ->
                entry(stone.id(), "炼制阵石", Map.of(stone.ingredient(), stone.count()),
                        stack("yuanxian:" + stone.id()), DING,
                        text("阵力 " + stone.strength() + "，消耗 " + stone.progress() + " 点修为。"),
                        text("所需小境界 ").append(Component.translatable("cultivation.stage.yuanxian." + stone.stage()))))
                .toList();
    }
}
