package com.example.yuanxian.forging;

import com.example.yuanxian.equipment.traits.InnateGearRules;
import com.example.yuanxian.equipment.traits.InnateGearRules.Trait;
import com.example.yuanxian.item.ModDataComponents;
import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Finished weapons retain their item identity. Only the forge's reference attributes move up a realm. */
public final class WeaponUpgrade {
    public static final int RECAST = 1;
    public static final int REFINE = 2;

    private static final String RESOURCE = "/data/yuanxian/forging/weapon_upgrades.json";

    private record Entry(String target, String ingot, String trait, Double value, Integer duration, Double step,
                         String before, String after) { }

    private record Rules(int required_experience, int recast_ingots, int refine_ingots,
                         Map<String, Entry> weapons) { }

    public record Offer(IngotRecipes.Recipe metal, int count, String trait, String before, String after) { }

    private WeaponUpgrade() { }

    private static final class Data {
        static final Rules RULES = load();
        static final Map<ResourceLocation, List<Trait>> REFINED = RULES.weapons.entrySet().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(entry -> id(entry.getKey()),
                        entry -> refineTraits(id(entry.getKey()), entry.getValue())));
    }

    private static Rules load() {
        try (var stream = Objects.requireNonNull(WeaponUpgrade.class.getResourceAsStream(RESOURCE), RESOURCE);
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var rules = new Gson().fromJson(reader, Rules.class);
            if (rules.required_experience <= 0 || rules.recast_ingots <= 0 || rules.refine_ingots <= 0
                    || rules.weapons.isEmpty()) throw new IllegalArgumentException("Invalid weapon upgrade costs");
            return rules;
        } catch (Exception failure) {
            throw new IllegalStateException("Cannot load " + RESOURCE, failure);
        }
    }

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("yuanxian", path); }

    private static Entry entry(ItemStack stack) {
        var item = InnateGearRules.id(stack);
        return item.getNamespace().equals("yuanxian") ? Data.RULES.weapons.get(item.getPath()) : null;
    }

    private static List<Trait> refineTraits(ResourceLocation item, Entry upgrade) {
        var traits = new ArrayList<>(InnateGearRules.traits(item));
        for (int i = 0; i < traits.size(); i++) {
            var base = traits.get(i);
            if (!base.name().equals(upgrade.trait)) continue;
            int changes = (upgrade.value == null ? 0 : 1) + (upgrade.duration == null ? 0 : 1)
                    + (upgrade.step == null ? 0 : 1);
            if (!base.text().contains(upgrade.before) || changes != 1
                    || upgrade.duration != null && upgrade.duration <= base.duration()
                    || upgrade.step != null && (upgrade.step <= 0 || upgrade.step >= base.step()))
                throw new IllegalArgumentException("Invalid refinement for " + item);
            traits.set(i, new Trait(base.name(), base.text().replace(upgrade.before, upgrade.after), base.signal(),
                    base.effect(), upgrade.value == null ? base.value() : upgrade.value, base.check(), base.element(),
                    base.threshold(), upgrade.duration == null ? base.duration() : upgrade.duration, base.cooldown(),
                    upgrade.step == null ? base.step() : upgrade.step, base.layers(), base.range(), base.secondary()));
            return List.copyOf(traits);
        }
        throw new IllegalArgumentException("No refinement trait for " + item);
    }

    public static void validate() {
        for (var id : Data.REFINED.keySet()) {
            var source = BuiltInRegistries.ITEM.get(id).getDefaultInstance();
            var entry = entry(source);
            var original = WorkshopEquipment.craft(source).filter(WorkshopRules.Craft::weapon).orElseThrow();
            var originalRecipe = ForgingRules.get().recipe(original.recipe()).orElseThrow();
            var originalMetal = offer(source, REFINE).metal();
            if (!originalMetal.realm().orElseThrow().toString().equals(originalRecipe.qualityTier()))
                throw new IllegalStateException("Invalid refinement metal for " + id);
            if (entry.target == null) continue;
            var target = BuiltInRegistries.ITEM.get(id(entry.target)).getDefaultInstance();
            var targetPiece = Objects.requireNonNull(MaterialGrades.piece(target));
            var targetMetal = offer(source, RECAST).metal();
            if (!targetPiece.kind().equals(MaterialGrades.piece(source).kind())
                    || !targetPiece.grade().metal().equals(entry.ingot)
                    || !IngotRecipes.nextRealm(originalMetal.realm().orElseThrow(), targetMetal.realm().orElseThrow()))
                throw new IllegalStateException("Invalid recast target for " + id);
        }
    }

    public static boolean supported(ItemStack stack) {
        return !stack.isEmpty() && stack.has(ModDataComponents.FORGE_MARK.get()) && entry(stack) != null;
    }

    public static boolean recast(ItemStack stack) {
        return (stack.getOrDefault(ModDataComponents.WEAPON_UPGRADES.get(), 0) & RECAST) != 0;
    }

    public static boolean refined(ItemStack stack) {
        return (stack.getOrDefault(ModDataComponents.WEAPON_UPGRADES.get(), 0) & REFINE) != 0;
    }

    public static List<Trait> traits(ItemStack stack, List<Trait> base) {
        return refined(stack) ? Data.REFINED.getOrDefault(InnateGearRules.id(stack), base) : base;
    }

    public static ItemStack base(ItemStack stack) {
        var grade = MaterialGrades.current(stack);
        if (grade != null && (recast(stack) || stack.has(ModDataComponents.MATERIAL_GRADE.get())))
            return MaterialGrades.reference(grade, MaterialGrades.piece(stack).kind());
        return stack.getItem().getDefaultInstance();
    }

    public static ItemStack recastReference(ItemStack stack) {
        var entry = entry(stack);
        return entry == null || entry.target == null ? stack.getItem().getDefaultInstance()
                : BuiltInRegistries.ITEM.get(id(entry.target)).getDefaultInstance();
    }

    public static Offer offer(ItemStack stack, int action) {
        var entry = entry(stack);
        if (entry == null) return null;
        if (action == RECAST) {
            if (entry.target == null || recast(stack)) return null;
            return new Offer(IngotRecipes.metal(entry.ingot), Data.RULES.recast_ingots, "", "", "");
        }
        if (refined(stack)) return null;
        var recipe = ForgingRules.get().forOutput(InnateGearRules.id(stack).toString()).orElseThrow();
        return new Offer(IngotRecipes.metal(recipe.infusionMaterial()), Data.RULES.refine_ingots,
                entry.trait, entry.before, entry.after);
    }

    static String recastIngot(ItemStack stack) {
        var entry = recast(stack) ? entry(stack) : null;
        return entry == null || entry.target == null ? null : entry.ingot;
    }

    public static IngotRecipes.Recipe recastMetal(ItemStack stack) {
        String ingot = recastIngot(stack);
        return ingot == null ? null : IngotRecipes.metal(ingot);
    }

    public static int requiredExperience() { return Data.RULES.required_experience; }

    public static int lifetimeExperience(ItemStack stack) {
        var record = WorkshopEquipment.record(stack);
        var rules = WorkshopRules.get();
        long earned = record.experience();
        for (int i = 0; i < record.strikes(); i++) earned += rules.experienceCost(i);
        return (int) Math.min(earned, Integer.MAX_VALUE);
    }

    static ItemStack apply(ItemStack input, int action) {
        var result = input.copy();
        int unlocked = result.getOrDefault(ModDataComponents.WEAPON_UPGRADES.get(), 0);
        result.set(ModDataComponents.WEAPON_UPGRADES.get(), unlocked | action);
        if (action == RECAST) {
            result.remove(ModDataComponents.MATERIAL_GRADE.get());
            WorkshopEquipment.refresh(result);
            MaterialGrades.preserveWear(input, result);
        }
        return result;
    }
}
