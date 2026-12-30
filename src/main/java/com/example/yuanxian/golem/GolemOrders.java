package com.example.yuanxian.golem;

import com.example.yuanxian.alchemy.*;
import com.example.yuanxian.alchemy.array.AlchemyArrayBlockEntity;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.crafting.CraftingQualityRules;
import com.example.yuanxian.cultivation.crafting.CraftingTalents;
import com.example.yuanxian.forging.*;
import com.example.yuanxian.forging.array.ForgingArrayBlockEntity;
import com.example.yuanxian.forging.array.ForgingArrayRules;
import com.example.yuanxian.item.ModDataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

public final class GolemOrders {
    public enum Mode {
        ALCHEMY("炼丹"), EQUIPMENT("成器"), INGOT("炼锭"), REFIT("工具换柄"), REFINE("装备炼灵");
        public final String label;
        Mode(String label) { this.label = label; }
    }

    public record Recipe(Mode mode, String id, ItemStack icon) {}
    record Plan(List<ItemStack> remaining, List<ItemStack> paid, List<ItemStack> output, int minimumTier, int ticks) {}

    record Order(Recipe recipe, int amount, boolean stock, String handle, int score,
                 CraftingQualityRules.Modifier modifier, String prerequisite, int trait) {
        Order remaining() { return new Order(recipe, amount - 1, stock, handle, score, modifier, prerequisite, trait); }

        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putInt("Mode", recipe.mode.ordinal());
            tag.putString("Id", recipe.id);
            tag.putInt("Amount", amount);
            tag.putBoolean("Stock", stock);
            tag.putString("Handle", handle);
            tag.putInt("Score", score);
            tag.putDouble("Mean", modifier.meanShift());
            tag.putDouble("Variance", modifier.varianceMultiplier());
            tag.putString("Prerequisite", prerequisite);
            tag.putInt("Trait", trait);
            return tag;
        }

        static Order load(CompoundTag tag) {
            var mode = Mode.values()[Math.clamp(tag.getInt("Mode"), 0, Mode.values().length - 1)];
            var recipe = recipes(mode).stream().filter(r -> r.id.equals(tag.getString("Id"))).findFirst().orElse(null);
            var handle = GolemRules.handle(tag.getString("Handle"));
            if (recipe == null || handle == null || tag.getInt("Amount") < 1) return null;
            double mean = tag.getDouble("Mean"), variance = tag.getDouble("Variance");
            if (!Double.isFinite(mean) || !Double.isFinite(variance) || variance <= 0) return null;
            return new Order(recipe, Math.clamp(tag.getInt("Amount"), 1, 999), tag.getBoolean("Stock"), handle.id(),
                    Math.max(0, tag.getInt("Score")), new CraftingQualityRules.Modifier(mean, variance),
                    tag.getString("Prerequisite"), Math.clamp(tag.getInt("Trait"), 0, ForgeMark.TRAITS.size() - 1));
        }
    }

    private static final class Catalogue {
        static final List<Recipe> ALCHEMY = AlchemyRules.get().recipes().stream()
                .map(r -> new Recipe(Mode.ALCHEMY, r.id(), item(r.output()))).toList();
        static final List<Recipe> EQUIPMENT = equipment(Mode.EQUIPMENT);
        static final List<Recipe> REFIT = equipment(Mode.REFIT);
        static final List<Recipe> REFINE = equipment(Mode.REFINE);
        static final List<Recipe> INGOT = IngotRecipes.all().stream().filter(r -> r.operation() == IngotRecipes.Operation.MELT && r.variant().isEmpty())
                .map(r -> new Recipe(Mode.INGOT, r.output().toString(), r.result())).toList();

        private static List<Recipe> equipment(Mode mode) {
            return WorkshopRules.get().crafts().stream()
                    .filter(c -> mode != Mode.REFIT || c.tool())
                    .filter(c -> mode != Mode.REFINE || !c.flyingSword())
                    .map(c -> new Recipe(mode, c.recipe(), item(ForgingRules.get().recipe(c.recipe()).orElseThrow().output())))
                    .toList();
        }
    }

    private GolemOrders() {}

    public static List<Recipe> recipes(Mode mode) {
        return switch (mode) {
            case ALCHEMY -> Catalogue.ALCHEMY;
            case EQUIPMENT -> Catalogue.EQUIPMENT;
            case INGOT -> Catalogue.INGOT;
            case REFIT -> Catalogue.REFIT;
            case REFINE -> Catalogue.REFINE;
        };
    }

    private static ItemStack item(String id) { return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id))); }
    static List<Recipe> armorSet(Recipe recipe) {
        if (recipe.mode() != Mode.EQUIPMENT) return List.of();
        var craft = WorkshopRules.get().craft(recipe.id());
        if (!craft.armor()) return List.of();
        var group = recipe.id().substring(0, recipe.id().length() - craft.kind().length());
        var ids = List.of(group + "helmet", group + "chestplate", group + "leggings", group + "boots");
        return recipes(Mode.EQUIPMENT).stream().filter(r -> ids.contains(r.id())).toList();
    }

    private static IngotRecipes.Recipe ingot(String id) {
        return IngotRecipes.all().stream().filter(r -> r.operation() == IngotRecipes.Operation.MELT && r.output().toString().equals(id))
                .findFirst().orElse(null);
    }

    static Order authorize(ServerPlayer player, BlockEntity station, Recipe recipe, GolemRules.Handle handle,
                           int grade, int amount, boolean stock, Recipe precursor, int trait) {
        if (handle.grade() > grade || stock && (grade < 2 || recipe.mode == Mode.REFIT || recipe.mode == Mode.REFINE)) return null;
        var modifier = CraftingQualityRules.Modifier.NORMAL;
        int score = 0;
        String prerequisite = "";
        if (recipe.mode == Mode.ALCHEMY) {
            if (!(station instanceof AlchemyArrayBlockEntity alchemy)
                    || (!CultivationService.craftingAptitudes(player).initialized() || CultivationService.getProfile(player).spiritualRoot().isEmpty())) return null;
            var rule = AlchemyRules.get().recipe(recipe.id).orElseThrow();
            score = CultivationService.craftingAptitudes(player).alchemy();
            if (!alchemy.tier().supports(rule.minimumArray())) {
                player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "此方需要" + rule.minimumArray().label() + "。"), true);
                return null;
            }
            if (!AlchemyKnowledge.knows(player, recipe.id) || !rule.eligible(score)) return null;
            modifier = CraftingTalents.modifier(player);
        } else {
            if (!(station instanceof ForgingArrayBlockEntity forge)) return null;
            if (recipe.mode == Mode.INGOT) {
                var rule = ingot(recipe.id);
                if (rule == null || !forge.tier().atLeast(rule.minimumTier()) || !IngotForgeMenu.reachedRealm(player, rule)) return null;
            } else {
                var craft = WorkshopRules.get().craft(recipe.id);
                if (!forge.tier().atLeast(IngotRecipes.refiningTier(recipe.icon))
                        || craft.requires_pattern() && !ForgingKnowledge.knows(player, craft.recipe())
                        || handle.grade() > 1 && !craft.tool()) return null;
                if (recipe.mode == Mode.REFINE) {
                    score = EquipmentInfusion.qualityCap(player);
                    if (score <= 0) return null;
                }
                if (precursor != null) {
                    var input = ingot(precursor.id);
                    var costs = blankCosts(recipe.id);
                    if (grade != 4 || recipe.mode != Mode.EQUIPMENT || input == null
                            || !forge.tier().atLeast(input.minimumTier()) || !IngotForgeMenu.reachedRealm(player, input)
                            || costs.keySet().stream().noneMatch(key -> ForgingIngredients.matches(key, input.result()))) return null;
                    prerequisite = precursor.id;
                }
            }
        }
        return new Order(recipe, amount, stock, handle.id(), score, modifier, prerequisite, trait);
    }

    static GolemFurnace furnace(BlockEntity station) {
        if (station instanceof AlchemyArrayBlockEntity array) return array.golemFurnace();
        if (station instanceof ForgingArrayBlockEntity array) return array.golemFurnace();
        throw new IllegalArgumentException("Unexpected workshop structure");
    }

    static int stock(Order order, List<ItemStack> items) {
        return items.stream().filter(s -> s.is(order.recipe.icon.getItem()))
                .filter(s -> order.recipe.mode != Mode.EQUIPMENT || !WorkshopRules.get().craft(order.recipe.id).tool()
                        || FoundryEquipment.record(s).handle().equals(order.handle))
                .mapToInt(ItemStack::getCount).sum();
    }

    static boolean available(BlockEntity station) {
        return station instanceof AlchemyArrayBlockEntity a ? !a.active() && !a.enabled() && !a.golemFurnace().busy()
                : station instanceof ForgingArrayBlockEntity f && !f.locked();
    }

    static Plan prepare(BlockEntity station, Order order, List<ItemStack> items, UUID owner, RandomSource random) {
        if ((order.recipe.mode == Mode.ALCHEMY) != (station instanceof AlchemyArrayBlockEntity)) return null;
        return switch (order.recipe.mode) {
            case ALCHEMY -> alchemy((AlchemyArrayBlockEntity) station, order, items, owner, random);
            case EQUIPMENT -> equipment((ForgingArrayBlockEntity) station, order, items);
            case INGOT -> melt((ForgingArrayBlockEntity) station, order.recipe.id, items);
            case REFIT, REFINE -> alter((ForgingArrayBlockEntity) station, order, items);
        };
    }

    static Plan precursor(ForgingArrayBlockEntity station, Order order, List<ItemStack> items) {
        if (order.recipe.mode != Mode.EQUIPMENT || order.prerequisite.isEmpty()) return null;
        var rule = ingot(order.prerequisite);
        if (rule == null) return null;
        boolean missing = blankCosts(order.recipe.id).entrySet().stream()
                .anyMatch(e -> ForgingIngredients.matches(e.getKey(), rule.result())
                        && items.stream().filter(s -> ForgingIngredients.matches(e.getKey(), s))
                        .mapToInt(ItemStack::getCount).sum() < e.getValue());
        return missing ? melt(station, order.prerequisite, items) : null;
    }

    private static Plan alchemy(AlchemyArrayBlockEntity station, Order order, List<ItemStack> items, UUID owner, RandomSource random) {
        var rule = AlchemyRules.get().recipe(order.recipe.id).orElseThrow();
        var tier = rule.minimumArray();
        if (!station.tier().supports(tier) || !rule.eligible(order.score)) return null;
        var costs = new TreeMap<String, Integer>();
        for (int i = 0; i < rule.ingredients().size(); i++) costs.put(rule.ingredients().get(i), rule.count(i));
        costs.put(AlchemyRules.FUEL, rule.fuelCount());
        var paid = ForgingCosts.reserve(items, costs).orElse(null);
        if (paid == null) return null;
        var output = AlchemyOutputs.of(rule, AlchemyBatch.create(owner, rule, order.score, order.modifier, station.tier(), random::nextGaussian));
        return new Plan(paid.remaining(), paid.consumed(), output, tier.ordinal(), rule.durationTicks());
    }

    private static Map<String, Integer> blankCosts(String id) {
        return WorkshopRules.get().blankCosts(ForgingRules.get().recipe(id).orElseThrow());
    }

    private static Plan equipment(ForgingArrayBlockEntity station, Order order, List<ItemStack> items) {
        var tier = IngotRecipes.refiningTier(order.recipe.icon);
        if (!station.tier().atLeast(tier)) return null;
        var craft = WorkshopRules.get().craft(order.recipe.id);
        var paid = ForgingCosts.reserve(items, blankCosts(craft.recipe())).orElse(null);
        if (paid == null) return null;
        var output = com.example.yuanxian.forging.array.DingCrafting.requiresDing(craft.recipe())
                ? com.example.yuanxian.forging.array.DingCrafting.complete(craft, 1)
                : PreparationBlockEntity.standard(WorkshopItems.blank(
                        new Workpiece(craft.recipe(), 0, 0, craft.armor() ? 2 : 0)), 1);
        if (craft.usesHandle() && !craft.flyingSword()) {
            String handle = craft.tool() ? order.handle : "golem_wood";
            output.set(ModDataComponents.FORGE_CRAFT.get(), FoundryEquipment.record(output).withHandle(handle));
            WorkshopEquipment.refresh(output);
        }
        return new Plan(paid.remaining(), paid.consumed(), List.of(output), tier.ordinal(), ForgingArrayRules.get().duration());
    }

    private static Plan melt(ForgingArrayBlockEntity station, String id, List<ItemStack> items) {
        var rule = ingot(id);
        if (rule == null || !station.tier().atLeast(rule.minimumTier())) return null;
        var paid = ForgingCosts.reserve(items, rule.costs()).orElse(null);
        return paid == null ? null : new Plan(paid.remaining(), paid.consumed(), List.of(rule.result()),
                Math.max(1, rule.minimumTier().ordinal()), ForgingArrayRules.get().duration());
    }

    private static Plan alter(ForgingArrayBlockEntity station, Order order, List<ItemStack> items) {
        var tier = IngotRecipes.refiningTier(order.recipe.icon);
        if (!station.tier().atLeast(tier)) return null;
        for (int slot = 0; slot < items.size(); slot++) {
            var input = items.get(slot);
            if (!input.is(order.recipe.icon.getItem()) || !input.has(ModDataComponents.FORGE_MARK.get()) || !FoundryEquipment.valid(input)) continue;
            var rest = new ArrayList<>(items);
            rest.set(slot, ItemStack.EMPTY);
            if (order.recipe.mode == Mode.REFINE) {
                var refine = AuxiliaryRefining.prepare(input, ItemStack.EMPTY, ForgeMark.TRAITS.get(order.trait), order.score);
                if (!refine.valid()) continue;
                var paid = ForgingCosts.reserve(rest, refine.costs()).orElse(null);
                if (paid == null) continue;
                var escrow = new ArrayList<>(paid.consumed());
                escrow.add(input.copy());
                return new Plan(paid.remaining(), escrow, List.of(refine.result()), tier.ordinal(), ForgingArrayRules.get().duration());
            }
            var before = FoundryEquipment.record(input);
            if (before.handle().equals(order.handle)) continue;
            var result = input.copy();
            double wear = input.getDamageValue() / (double) Math.max(1, input.getMaxDamage());
            result.set(ModDataComponents.FORGE_CRAFT.get(), before.withHandle(order.handle));
            WorkshopEquipment.refresh(result);
            result.setDamageValue(Math.min(result.getMaxDamage() - 1, (int) Math.ceil(wear * result.getMaxDamage())));
            var output = new ArrayList<ItemStack>();
            output.add(result);
            var old = com.example.yuanxian.item.ModItems.FOUNDRY_ITEMS.get(before.handle() + "_handle");
            if (old != null) output.add(new ItemStack(old.get()));
            return new Plan(rest, List.of(input.copy()), output, tier.ordinal(), ForgingArrayRules.get().duration());
        }
        return null;
    }
}
