package com.example.yuanxian.combat.elemental;

import com.example.yuanxian.combat.SkillBindings;
import com.example.yuanxian.combat.definition.BasicCombat;
import com.example.yuanxian.combat.definition.BasicCombat.Tier;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.stats.DamageType;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** The five basic books unlock a separate left-click chain. Only the server advances it. */
public final class ElementalCombos {
    private static final int STEPS_PER_TIER = 5;
    public static final int MAX_PHASE = STEPS_PER_TIER * Tier.values().length;

    public record Step(int number, ElementalSpell spell, int rays, double width, Tier tier, int poiseStep) {
        public int phase() { return tier.ordinal() * STEPS_PER_TIER + number; }
    }
    private record Focus(double damage, double reach, double width) {}
    private record Chain(ResourceLocation affinity, Map<ResourceLocation, Map<Tier, List<Step>>> variants) {}

    private static final ResourceLocation BARE = ResourceLocation.parse("minecraft:air");
    private static final Map<ResourceLocation, Focus> FOCUSES = focuses();
    private static final Map<ResourceLocation, Chain> CHAINS = load();

    private ElementalCombos() {}

    private static Map<ResourceLocation, Focus> focuses() {
        var focuses = new LinkedHashMap<ResourceLocation, Focus>();
        focuses.put(BARE, new Focus(1, 1, 1));
        ElementalRules.document().getAsJsonObject("focus_items").entrySet().forEach(entry -> {
            var spec = entry.getValue().getAsJsonObject();
            focuses.put(ResourceLocation.parse(entry.getKey()), new Focus(
                    ElementalRules.number(spec, "damage", 1, 2), ElementalRules.number(spec, "reach", 1, 2),
                    ElementalRules.number(spec, "width", 1, 2)));
        });
        return Map.copyOf(focuses);
    }

    private static Map<ResourceLocation, Chain> load() {
        var doc = ElementalRules.document();
        var chains = new LinkedHashMap<ResourceLocation, Chain>();
        var seen = EnumSet.noneOf(DamageType.class);
        for (var row : doc.getAsJsonArray("arts")) {
            var art = row.getAsJsonObject();
            var baseline = art.getAsJsonObject("elemental");
            if (!baseline.get("role").getAsString().equals("basic")) continue;
            var id = ResourceLocation.parse(art.get("id").getAsString());
            var element = DamageType.fromId(baseline.get("element").getAsString());
            if (!seen.add(element)) throw new IllegalArgumentException("重复的掐诀流派：" + id);
            var combo = doc.getAsJsonObject("combos").getAsJsonObject(id.toString());
            var variants = new LinkedHashMap<ResourceLocation, Map<Tier, List<Step>>>();
            FOCUSES.forEach((item, focus) -> {
                var tiers = new java.util.EnumMap<Tier, List<Step>>(Tier.class);
                for (Tier tier : Tier.values()) tiers.put(tier, steps(baseline, combo, focus, element, tier));
                variants.put(item, Map.copyOf(tiers));
            });
            chains.put(id, new Chain(ResourceLocation.fromNamespaceAndPath("yuanxian", element.id()), Map.copyOf(variants)));
        }
        if (seen.size() != DamageType.values().length - 1) throw new IllegalArgumentException("缺少掐诀流派");
        return Collections.unmodifiableMap(chains);
    }

    private static List<Step> steps(JsonObject baseline, JsonObject combo, Focus focus, DamageType element, Tier tier) {
        var result = new ArrayList<Step>();
        var rows = combo.getAsJsonArray("steps");
        if (rows.size() < 2 || rows.size() > STEPS_PER_TIER) throw new IllegalArgumentException("掐诀段数无效");
        int count = tier == Tier.BASIC ? rows.size() : 3;
        for (int i = 0; i < count; i++) {
            boolean finisher = i == count - 1;
            int source = finisher ? rows.size() - 1 : Math.min(i, rows.size() - 2);
            var row = rows.get(source).getAsJsonObject();
            var spell = baseline.deepCopy();
            for (var field : row.entrySet()) spell.add(field.getKey(), field.getValue());
            if (tier != Tier.BASIC) {
                for (var field : BasicCombat.handPattern(tier, element.id(), i).entrySet())
                    spell.add(field.getKey(), field.getValue());
                double multiplier = BasicCombat.hand(tier == Tier.GOLDEN
                        ? "golden_damage_multiplier" : "immortal_damage_multiplier", 1, 1.5);
                spell.addProperty("damage_multiplier", spell.get("damage_multiplier").getAsDouble() * multiplier);
                if (!finisher) {
                    int recovery = spell.get("recovery_ticks").getAsInt() - 1;
                    spell.addProperty("recovery_ticks", Math.max(recovery, (int) BasicCombat.hand("minimum_recovery_ticks", 3, 6)));
                }
                if (finisher && tier == Tier.TRANSFORMATION) {
                    double radius = spell.get("radius").getAsDouble();
                    spell.addProperty("radius", radius * BasicCombat.hand("transformation_radius_multiplier", 1, 1.25)
                            + BasicCombat.hand("transformation_radius_bonus", 0, 1));
                    spell.addProperty("maximum_targets", Math.min(12, spell.get("maximum_targets").getAsInt() + 1));
                }
            }
            spell.addProperty("role", finisher ? "finisher" : "chain");
            spell.addProperty("range", Math.min(64, ElementalRules.number(combo, "range", 1, 48) * focus.reach()));
            spell.addProperty("radius", spell.get("radius").getAsDouble() * focus.width());
            spell.addProperty("damage_multiplier", spell.get("damage_multiplier").getAsDouble() * focus.damage());
            var parsed = ElementalSpell.parse(spell);
            int rays = spell.has("rays") ? ElementalRules.integer(spell, "rays", 1, 3) : 1;
            if (!parsed.handAttack() || parsed.consumes() || parsed.dot() && parsed.harvest()
                    || rays > 1 && !parsed.shape().equals("ray")) throw new IllegalArgumentException("非法掐诀段：" + element + " " + tier);
            result.add(new Step(i + 1, parsed, rays, focus.width(), tier, source + 1));
        }
        return List.copyOf(result);
    }

    public static Set<ResourceLocation> books() { return CHAINS.keySet(); }

    public static List<ResourceLocation> learned(CultivationProfile profile) {
        return books().stream().filter(profile.learnedTechniques()::containsKey).toList();
    }

    public static Optional<ResourceLocation> selected(CultivationProfile profile, ResourceLocation preference) {
        return selected(profile.learnedTechniques().keySet(),
                profile.spiritualRoot().map(root -> root.points()).orElse(Map.of()), preference);
    }

    static Optional<ResourceLocation> selected(Set<ResourceLocation> learned, Map<ResourceLocation, Integer> roots,
                                                ResourceLocation preference) {
        if (!preference.equals(SkillBindings.AUTO)) {
            return books().contains(preference) && learned.contains(preference) ? Optional.of(preference) : Optional.empty();
        }
        ResourceLocation choice = null;
        int best = -1;
        for (var entry : CHAINS.entrySet()) {
            if (!learned.contains(entry.getKey())) continue;
            int points = roots.getOrDefault(entry.getValue().affinity(), 0);
            if (points > best) {
                best = points;
                choice = entry.getKey();
            }
        }
        return Optional.ofNullable(choice);
    }

    private static ResourceLocation item(ItemStack held) {
        return held.isEmpty() ? BARE : BuiltInRegistries.ITEM.getKey(held.getItem());
    }

    public static boolean canHold(ItemStack held) {
        return FOCUSES.containsKey(item(held));
    }

    public static Optional<Step> step(ResourceLocation book, ItemStack held, int phase) {
        if (phase < 1 || phase > MAX_PHASE) return Optional.empty();
        return step(book, held, (phase - 1) % STEPS_PER_TIER + 1, Tier.values()[(phase - 1) / STEPS_PER_TIER]);
    }

    public static Optional<Step> step(ResourceLocation book, ItemStack held, int number, Tier tier) {
        return step(book, item(held), number, tier);
    }

    static Optional<Step> step(ResourceLocation book, ResourceLocation item, int number) {
        return step(book, item, number, Tier.BASIC);
    }

    static Optional<Step> step(ResourceLocation book, ResourceLocation item, int number, Tier tier) {
        var chain = CHAINS.get(book);
        if (chain == null) return Optional.empty();
        var variants = chain.variants().get(item);
        if (variants == null) return Optional.empty();
        var sequence = variants.get(tier);
        if (number < 1 || number > sequence.size()) return Optional.empty();
        return Optional.of(sequence.get(number - 1));
    }

    public static int bufferTicks() { return ElementalRules.integer("combo_buffer_ticks", 1, 10); }
    public static int timeoutTicks() { return ElementalRules.integer("combo_timeout_ticks", 1, 100); }
}
