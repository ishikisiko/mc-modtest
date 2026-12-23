package com.example.yuanxian.forging;

import com.example.yuanxian.item.CombatWeaponItem;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.block.Block;

/** An item keeps its original pattern and traits. Only the material can change. */
public final class MaterialGrades {
    public record Grade(String set, String part, int realm, int rank, float sword, float body,
                        float mine, int uses, int armorFactor, String pick) {
        public String metal() { return "yuanxian:" + set + "_ingot"; }
        public String component() { return "yuanxian:" + part; }
        public int watts() { return RULES.power().get(realm); }
        public Grade next() { return rank == 3 ? null : RULES.tiers().get(3 * realm + rank); }
        public String label() { return switch (rank) { case 1 -> "Ⅰ"; case 2 -> "Ⅱ"; default -> "Ⅲ"; }; }
        public int wear(String kind) {
            Integer factor = RULES.armorWear.get(kind);
            return factor == null ? uses : (factor * armorFactor * (9 + rank) + 9) / 10;
        }
        public float defense(String kind) {
            int value = Math.round(body * 100);
            if (!kind.equals("chestplate")) return share(value, kind) / 100f;
            return (value - share(value, "helmet") - share(value, "leggings") - share(value, "boots")) / 100f;
        }
        private int share(int value, String kind) { return value * RULES.armorShare.get(kind) / 100; }
        public TagKey<Block> incorrect() {
            return switch (pick) {
                case "iron" -> BlockTags.INCORRECT_FOR_IRON_TOOL;
                case "diamond" -> BlockTags.INCORRECT_FOR_DIAMOND_TOOL;
                case "netherite" -> BlockTags.INCORRECT_FOR_NETHERITE_TOOL;
                case "poyue" -> BlockTags.create(ResourceLocation.fromNamespaceAndPath("yuanxian", "incorrect_for_poyue_tool"));
                default -> throw new IllegalArgumentException("Unknown pick rank " + pick);
            };
        }
        public String pickName() {
            return switch (pick) {
                case "iron" -> "铁";
                case "diamond" -> "钻石";
                case "netherite" -> "下界合金";
                case "poyue" -> "破岳";
                default -> throw new IllegalArgumentException(pick);
            };
        }
    }

    private record Rules(Map<String,Integer> cost, Map<String,Float> attack, Map<String,Float> speed,
                         Map<String,Integer> armorWear, Map<String,Integer> armorShare,
                         Map<String,String> aliases, int seconds, List<Integer> power, List<Grade> tiers) {}
    public record Piece(Grade grade, String kind) {
        public int cost() { return RULES.cost.get(kind); }
        public boolean weapon() { return RULES.attack.containsKey(kind); }
        public boolean armor() { return RULES.armorWear.containsKey(kind); }
    }
    private static final Rules RULES = load();
    private static final Map<String,Piece> PIECES = new HashMap<>();
    private static final Map<String,Grade> METALS = new HashMap<>();
    static {
        int index = 0;
        for (var grade : RULES.tiers) {
            if (grade.rank != index % 3 + 1 || grade.realm != index / 3 || grade.uses < 1
                    || grade.mine <= 1 || grade.body <= 0 || grade.sword <= 1 || METALS.put(grade.metal(), grade) != null)
                throw new IllegalArgumentException("Bad material grade: " + grade);
            for (String kind : RULES.cost.keySet())
                PIECES.put(grade.set + "_" + kind, new Piece(grade, kind));
            index++;
        }
        RULES.aliases.forEach((key, value) -> PIECES.put(key, Objects.requireNonNull(PIECES.get(value))));
    }
    private MaterialGrades() {}

    private static Rules load() {
        try (var stream = BuiltinResources.open("data/yuanxian/forging/material_grades.json");
             var reader = new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8)) {
            var rules = new Gson().fromJson(reader, Rules.class);
            if (rules.tiers.size() != 15 || rules.power.size() != 5 || rules.seconds <= 0)
                throw new IllegalArgumentException("Invalid grade table");
            return rules;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read forge grades", e);
        }
    }

    public static List<Grade> all() { return RULES.tiers; }
    public static int seconds() { return RULES.seconds; }
    public static Grade forIngot(String ingot) { return METALS.get(ingot); }
    public static Piece piece(String path) { return PIECES.get(path); }
    public static Piece piece(ItemStack stack) {
        if (stack.isEmpty()) return null;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals("yuanxian") ? piece(id.getPath()) : null;
    }

    public static Grade current(ItemStack stack) {
        var part = piece(stack);
        if (part == null) return null;
        Grade start = part.grade;
        var recast = WeaponUpgrade.recastMetal(stack);
        if (recast != null) start = Objects.requireNonNull(forIngot(recast.output().toString()));
        int rank = stack.getOrDefault(ModDataComponents.MATERIAL_GRADE.get(), start.rank);
        return rank > start.rank && rank <= 3 ? RULES.tiers.get(start.realm * 3 + rank - 1) : start;
    }

    public static CombatWeaponItem weapon(String path, Tier tier, Item.Properties properties) {
        var spec = Objects.requireNonNull(piece(path), path);
        var grade = spec.grade;
        var metal = new ForgedMaterialTier(tier instanceof ForgedMaterialTier forged ? forged.vanilla() : (Tiers) tier,
                tier.getSpeed(), grade.uses, ResourceLocation.parse(grade.metal()));
        float damage = grade.sword + RULES.attack.get(spec.kind) - 1 - metal.getAttackDamageBonus();
        float rate = RULES.speed.get(spec.kind) - 4;
        return new CombatWeaponItem(metal, properties.attributes(SwordItem.createAttributes(metal, damage, rate)));
    }

    static ItemStack reference(Grade grade, String kind) {
        var key = ResourceLocation.fromNamespaceAndPath("yuanxian", grade.set + "_" + kind);
        return BuiltInRegistries.ITEM.getOptional(key).orElseThrow().getDefaultInstance();
    }

    public static ItemStack advance(ItemStack input) {
        var grade = Objects.requireNonNull(current(input)).next();
        if (grade == null) throw new IllegalArgumentException("Already at final grade");
        var result = input.copy();
        result.set(ModDataComponents.MATERIAL_GRADE.get(), grade.rank);
        if (WorkshopEquipment.craft(result).isPresent() && result.has(ModDataComponents.TEMPER.get())) {
            WorkshopEquipment.refresh(result);
        } else {
            // Bench-crafted gauntlets and untempered loot have no forge treatment.
            var piece = piece(input);
            var base = reference(grade, piece.kind);
            result.set(DataComponents.MAX_DAMAGE, grade.wear(piece.kind));
            if (piece.weapon()) copyAttributes(result, base, false);
            else if (piece.armor()) copyAttributes(result, base, true);
            else result.set(DataComponents.TOOL, base.get(DataComponents.TOOL));
        }
        preserveWear(input, result);
        return result;
    }

    static void preserveWear(ItemStack input, ItemStack result) {
        long wear = (long) input.getDamageValue() * result.getMaxDamage();
        int oldMax = input.getMaxDamage();
        result.setDamageValue((int) Math.min(result.getMaxDamage() - 1, (wear + oldMax - 1) / oldMax));
    }

    static void copyAttributes(ItemStack result, ItemStack reference, boolean armor) {
        var modifiers = result.getAttributeModifiers();
        for (var entry : reference.getAttributeModifiers().modifiers()) {
            if (!armor || entry.attribute().equals(com.example.yuanxian.stats.runtime.ModStatsAttributes.BODY_DEFENSE))
                modifiers = modifiers.withModifierAdded(entry.attribute(), entry.modifier(), entry.slot());
        }
        result.set(DataComponents.ATTRIBUTE_MODIFIERS, modifiers);
    }

    public static void tooltip(ItemStack stack, List<Component> lines) {
        var grade = current(stack);
        if (grade == null) return;
        var label = Component.literal("材阶 " + grade.label());
        if (piece(stack).kind.equals("pickaxe")) label.append("　采掘：" + grade.pickName() + "级");
        lines.add(label.withStyle(net.minecraft.ChatFormatting.DARK_AQUA));
    }
}
