package com.example.yuanxian.cultivation.growth;

import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules.Effect;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules.Technique;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class TechniqueTrainingData {
    public record Price(int ticks, int stones) { }
    private record Tier(ResourceLocation id, List<Integer> batches, List<Integer> practice,
                        int refineTicks, List<Integer> refine) { }

    private final List<Tier> tiers;
    private final List<Integer> stagePercent;
    private final int practiceGain;
    private final int sameLineage;
    private final int crossLineage;
    private final Map<String, List<Integer>> stages;
    private final Map<String, Integer> refinement;
    private final Map<TechniqueCategory, List<List<Technique>>> defaults;

    private TechniqueTrainingData(JsonObject root) {
        practiceGain = root.get("practice_gain").getAsInt();
        sameLineage = root.get("same_lineage_study_bp").getAsInt();
        crossLineage = root.get("cross_lineage_bp").getAsInt();
        stagePercent = integers(root.getAsJsonArray("stage_percent"), 5);
        var rows = new ArrayList<Tier>();
        for (var value : root.getAsJsonArray("realms")) {
            var row = value.getAsJsonObject();
            rows.add(new Tier(ResourceLocation.fromNamespaceAndPath("yuanxian", row.get("realm").getAsString()),
                    integers(row.getAsJsonArray("batches"), 4), integers(row.getAsJsonArray("practice"), 4),
                    row.has("refine_ticks") ? row.get("refine_ticks").getAsInt() : 0,
                    row.has("refine") ? integers(row.getAsJsonArray("refine"), 4) : List.of()));
        }
        tiers = List.copyOf(rows);
        if (tiers.size() != 5 || tiers.stream().map(Tier::id).distinct().count() != 5
                || practiceGain <= 0 || !stagePercent.equals(stagePercent.stream().distinct().sorted().toList())
                || stagePercent.getFirst() != 0 || stagePercent.getLast() != 100
                || tiers.stream().anyMatch(t -> t.batches().stream().anyMatch(i -> i < 10)
                    || t.practice().stream().anyMatch(i -> i <= 0)
                    || t.refineTicks() % 10 != 0 || t.refine().stream().anyMatch(i -> i <= 0))
                || tiers.stream().skip(1).anyMatch(t -> t.refineTicks() <= 0 || t.refine().size() != 4)
                || sameLineage < 0 || sameLineage > TechniqueGrowthRules.UNIT
                || crossLineage < 0 || crossLineage > TechniqueGrowthRules.UNIT)
            throw new IllegalArgumentException("Invalid technique training tiers");
        stages = root.getAsJsonObject("stage").entrySet().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                Map.Entry::getKey, e -> integers(e.getValue().getAsJsonArray(), 5)));
        refinement = root.getAsJsonObject("refinement").entrySet().stream().collect(
                java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> e.getValue().getAsInt()));
        var byCategory = new EnumMap<TechniqueCategory, List<List<Technique>>>(TechniqueCategory.class);
        for (var category : List.of(TechniqueCategory.CORE, TechniqueCategory.ACTIVE, TechniqueCategory.MOVEMENT)) {
            byCategory.put(category, tiers.stream().map(tier -> java.util.stream.IntStream.range(0, 4)
                    .mapToObj(grade -> create(category, tier, grade)).toList()).toList());
        }
        defaults = Map.copyOf(byCategory);
    }

    private static List<Integer> integers(JsonArray values, int length) {
        var result = new ArrayList<Integer>();
        for (var value : values) result.add(value.getAsBigDecimal().intValueExact());
        if (result.size() != length) throw new IllegalArgumentException("Invalid training row");
        return List.copyOf(result);
    }

    private Technique create(TechniqueCategory category, Tier tier, int grade) {
        int batches = tier.batches().get(grade);
        var thresholds = stagePercent.stream().map(p -> practiceGain * ((batches * p + 99) / 100)).toList();
        var bonuses = category == TechniqueCategory.ACTIVE
                ? Map.of(Effect.DAMAGE, stages.get("damage"), Effect.QI_COST, stages.get("qi_cost"))
                : Map.<Effect, List<Integer>>of();
        return new Technique(category, thresholds, practiceGain, tier.practice().get(grade),
                category == TechniqueCategory.CORE ? 0 : 1, "", Optional.empty(), false, false,
                bonuses, List.of(), List.of());
    }

    public static TechniqueTrainingData get() { return Holder.DATA; }
    private static class Holder {
        private static final TechniqueTrainingData DATA = load();
    }
    private static TechniqueTrainingData load() {
        try (var stream = TechniqueTrainingData.class.getResourceAsStream("/data/yuanxian/cultivation/technique_training.json")) {
            if (stream == null) throw new IllegalStateException("Missing technique training rules");
            return new TechniqueTrainingData(JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (Exception failure) {
            throw new IllegalStateException("Invalid technique training rules", failure);
        }
    }

    public Optional<Technique> defaults(TechniqueDefinition technique) {
        var list = defaults.get(technique.category());
        int realm = originalRealm(technique);
        return list == null || realm < 0 ? Optional.empty() : Optional.of(list.get(realm).get(grade(technique)));
    }

    private static int grade(TechniqueDefinition technique) { return Math.max(0, technique.grade() - 1); }
    public int realmIndex(ResourceLocation id) {
        for (int i = 0; i < tiers.size(); i++) if (tiers.get(i).id().equals(id)) return i;
        return -1;
    }
    public int originalRealm(TechniqueDefinition technique) {
        return technique.requirements().minimumRealm().map(this::realmIndex).orElse(0);
    }
    public ResourceLocation realm(int index) { return tiers.get(index).id(); }
    public int realms() { return tiers.size(); }
    public Price refine(int next, TechniqueDefinition technique) {
        var tier = tiers.get(next);
        return new Price(tier.refineTicks(), tier.refine().get(grade(technique)));
    }
    public int stage(String effect, int stage) { return stages.get(effect).get(stage); }
    public int refinement(String effect) { return refinement.get(effect); }
    public int sameLineage() { return sameLineage; }
    public int crossLineage() { return crossLineage; }
}
