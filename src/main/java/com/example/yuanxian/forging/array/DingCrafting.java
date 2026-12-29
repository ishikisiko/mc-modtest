package com.example.yuanxian.forging.array;

import com.example.yuanxian.story.craft.FirstCraft;
import com.example.yuanxian.tuning.GameplayTuning;
import com.example.yuanxian.story.craft.FirstCraftOutput;
import com.example.yuanxian.cultivation.crafting.CraftingQualityRules;
import com.example.yuanxian.cultivation.crafting.CraftingTalents;
import com.example.yuanxian.forging.*;
import com.example.yuanxian.machine.ChamberEntity;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Direct equipment crafting. The paid inputs and the sampled result are kept in the ding until resolution. */
public final class DingCrafting {
    public static final int RECIPE_BUTTON = 1000, PROCESS_BUTTON = 1200, START_BUTTON = 1203, CANCEL_BUTTON = 1204;
    public record Recipe(ForgingRules.Recipe definition, WorkshopRules.Craft craft, Map<String, Integer> ingredients,
                         ForgingArrayRules.Tier tier, int realm) {
        public ItemStack icon() { return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(definition.output()))); }
        public boolean supportsInfusion() { return realm >= 0; }
        public boolean known(ServerPlayer player) { return !craft.requires_pattern() || ForgingKnowledge.knows(player, craft.recipe()); }
    }
    public record Process(String label, double shift, int[] stones) {}
    public record Catalogue(List<Recipe> recipes, Set<String> ingredients, List<Process> processes) {}

    private static final class Definitions {
        static final Catalogue VALUE = catalogue(ForgingRules.bundled(), WorkshopRules.bundled());
    }

    private static final List<String> REALMS =
            List.of("yuanxian:golden_core", "yuanxian:nascent_soul", "yuanxian:spirit_transformation");

    public static boolean requiresDing(String id) {
        return ForgingRules.bundled().recipe(id).map(recipe -> REALMS.contains(recipe.qualityTier())).orElse(false);
    }

    public static Catalogue catalogue(ForgingRules forging, WorkshopRules workshop) {
        var recipes = new ArrayList<Recipe>();
        var ingredients = new HashSet<String>();
        for (var craft : workshop.crafts()) {
            var definition = forging.recipe(craft.recipe()).orElseThrow();
            int realm = REALMS.indexOf(definition.qualityTier());
            var costs = workshop.blankCosts(definition);
            if (costs.isEmpty()) throw new IllegalStateException("锻造器谱缺少材料 " + craft.recipe());
            ingredients.addAll(costs.keySet());
            var tier = IngotRecipes.refiningTier(definition);
            recipes.add(new Recipe(definition, craft, costs, tier, realm));
        }
        if (recipes.isEmpty() || recipes.size() >= PROCESS_BUTTON - RECIPE_BUTTON)
            throw new IllegalStateException("无效的鼎内器谱数量");
        var input = java.util.Objects.requireNonNull(DingCrafting.class.getResourceAsStream(
                "/data/yuanxian/forging/ding_processes.json"));
        try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            var root = JsonParser.parseReader(reader).getAsJsonObject();
            var processes = new ArrayList<Process>();
            for (var element : root.getAsJsonArray("processes")) {
                var process = element.getAsJsonObject();
                int[] costs = new int[3];
                var source = process.getAsJsonArray("medium_stones");
                if (source.size() != costs.length) throw new IllegalStateException("无效的锻造耗石表");
                for (int i = 0; i < costs.length; i++) {
                    costs[i] = source.get(i).getAsInt();
                    if (costs[i] < 0 || costs[i] > 64) throw new IllegalStateException("无效的锻造耗石数量");
                }
                processes.add(new Process(process.get("name").getAsString(), process.get("mean_shift").getAsDouble(), costs));
            }
            if (processes.size() != 3) throw new IllegalStateException("无效的锻造工艺数量");
            return new Catalogue(List.copyOf(recipes), Set.copyOf(ingredients), List.copyOf(processes));
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("无法读取锻造工艺", exception);
        }
    }

    private static Catalogue catalogue() {
        var active = GameplayTuning.current();
        return active == null ? Definitions.VALUE : active.ding();
    }

    public static List<Recipe> recipes() { return catalogue().recipes(); }
    public static Process process(int index) { return catalogue().processes().get(index); }
    public static int cost(int recipe, int process) {
        var spec = recipes().get(recipe);
        return spec.supportsInfusion() ? process(process).stones()[spec.realm()] : 0;
    }
    public static boolean ingredient(ItemStack stack) {
        return catalogue().ingredients().stream().anyMatch(key -> ForgingIngredients.matches(key, stack));
    }

    final ItemStackHandler ingots = new ItemStackHandler(9) {
        @Override public boolean isItemValid(int slot, ItemStack stack) { return ingredient(stack); }
        @Override protected void onContentsChanged(int slot) { root.setChanged(); }
    };
    private final ForgingArrayBlockEntity root;
    private int recipe, process, progress, duration, quality;
    private UUID authorizer;
    private ItemStack finished = ItemStack.EMPTY;
    private List<ItemStack> paid = List.of();

    DingCrafting(ForgingArrayBlockEntity root) { this.root = root; }

    int recipe() { return recipe; }
    int process() { return process; }
    int progress() { return progress; }
    int duration() { return duration; }
    int quality() { return quality; }
    boolean busy() { return authorizer != null; }

    boolean chooseRecipe(int index) {
        if (index < 0 || index >= recipes().size()) return false;
        recipe = index;
        if (!recipes().get(index).supportsInfusion()) process = 0;
        root.setChanged();
        return true;
    }

    boolean chooseProcess(int index) {
        if (index < 0 || index >= catalogue().processes().size()) return false;
        if (index != 0 && !recipes().get(recipe).supportsInfusion()) return false;
        process = index;
        root.setChanged();
        return true;
    }

    int start(ServerPlayer player, ForgingArrayRules.Tier tier) {
        var spec = recipes().get(recipe);
        if (!tier.atLeast(spec.tier())) return 17;
        if (!spec.known(player)) return 18;
        if (spec.supportsInfusion() && EquipmentInfusion.qualityCap(player) < 1) return 6;
        if (!root.hasChamber(ChamberEntity.Mode.INPUT) || !root.hasChamber(ChamberEntity.Mode.OUTPUT)) return 19;
        var supply = new ArrayList<ItemStack>(ingots.getSlots());
        for (int i = 0; i < ingots.getSlots(); i++) supply.add(ingots.getStackInSlot(i).copy());
        var payment = ForgingCosts.reserve(supply, spec.ingredients()).orElse(null);
        if (payment == null) return 7;
        int stoneCost = cost(recipe, process);
        if (stoneCost > 0 && root.spiritChambers().stream()
                .mapToInt(chamber -> chamber.takeStone(1, stoneCost, true).getCount()).sum() < stoneCost) return 20;

        var talent = CraftingTalents.modifier(player);
        var modifier = new CraftingQualityRules.Modifier(talent.meanShift() + process(process).shift(),
                talent.varianceMultiplier());
        int outcome = CraftingQualityRules.get().roll(ForgingCompletion.aptitude(player), spec.definition().qualityTier(),
                0, modifier, player.getRandom()::nextGaussian).quality();
        var craft = spec.craft();
        var result = complete(craft, outcome);
        var stones = stoneCost == 0 ? List.<ItemStack>of() : root.payChambers(1, stoneCost);
        if (stoneCost > 0 && stones.isEmpty()) return 20;
        for (int i = 0; i < ingots.getSlots(); i++) ingots.setStackInSlot(i, payment.remaining().get(i));
        var exact = new ArrayList<>(payment.consumed());
        exact.addAll(stones);
        paid = List.copyOf(exact);
        finished = result;
        authorizer = player.getUUID();
        progress = 0;
        duration = ForgingArrayRules.get().duration();
        quality = outcome;
        return 1;
    }

    public static ItemStack complete(WorkshopRules.Craft craft, int quality) {
        return quality == 0 ? ItemStack.EMPTY : WorkshopEquipment.complete(
                new Workpiece(craft.recipe(), WorkshopItems.lastStage(craft.recipe()), craft.forming_points(), craft.armor() ? 2 : 0), quality);
    }

    int tick(ForgingArrayRules.Tier tier) {
        if (!tier.atLeast(recipes().get(recipe).tier())) return 17;
        if (!root.getItem(1).isEmpty() || !root.hasChamber(ChamberEntity.Mode.OUTPUT)) return 3;
        if (++progress < duration) return 1;
        root.setItem(1, finished);
        FirstCraftOutput.replace(root, FirstCraft.PICKAXE, authorizer, finished);
        var player = root.getLevel().getServer().getPlayerList().getPlayer(authorizer);
        if (player != null) {
            if (finished.isEmpty()) ForgingCompletion.failed(player);
            else com.example.yuanxian.aptitude.AptitudeRuntime.equipmentCompleted(player, finished, false);
        }
        authorizer = null;
        paid = List.of();
        finished = ItemStack.EMPTY;
        return quality == 0 ? 21 : 4;
    }

    boolean cancel(ServerPlayer player) {
        if (!busy() || !player.getUUID().equals(authorizer) && !player.hasPermissions(2)) return false;
        var refund = paid;
        clear();
        refund.forEach(stack -> player.getInventory().placeItemBackInInventory(stack.copy()));
        return true;
    }

    void clear() {
        authorizer = null;
        paid = List.of();
        finished = ItemStack.EMPTY;
        progress = duration = quality = 0;
    }

    List<ItemStack> drops() {
        var result = new ArrayList<>(paid);
        for (int i = 0; i < ingots.getSlots(); i++) result.add(ingots.getStackInSlot(i));
        return result;
    }

    void save(CompoundTag target, HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.put("Ingots", ingots.serializeNBT(registries));
        tag.putString("Recipe", recipes().get(recipe).craft().recipe());
        tag.putInt("Process", process);
        if (busy()) {
            tag.putUUID("Authorizer", authorizer);
            tag.putInt("Progress", progress);
            tag.putInt("Duration", duration);
            tag.putInt("Quality", quality);
            if (!finished.isEmpty()) tag.put("Result", finished.save(registries));
            var input = new ListTag();
            for (var stack : paid) input.add(stack.save(registries));
            tag.put("Paid", input);
        }
        target.put("DirectCraft", tag);
    }

    void load(CompoundTag target, HolderLookup.Provider registries) {
        clear();
        var tag = target.getCompound("DirectCraft");
        if (tag.contains("Ingots")) ingots.deserializeNBT(registries, tag.getCompound("Ingots"));
        int selected = -1;
        for (int i = 0; i < recipes().size(); i++)
            if (recipes().get(i).craft().recipe().equals(tag.getString("Recipe"))) { selected = i; break; }
        recipe = Math.max(0, selected);
        process = recipes().get(recipe).supportsInfusion() ? Math.clamp(tag.getInt("Process"), 0, 2) : 0;
        var input = new ArrayList<ItemStack>();
        for (var entry : tag.getList("Paid", Tag.TAG_COMPOUND)) {
            var stack = ItemStack.parseOptional(registries, (CompoundTag) entry);
            if (!stack.isEmpty()) input.add(stack);
        }
        finished = ItemStack.parseOptional(registries, tag.getCompound("Result"));
        duration = tag.getInt("Duration");
        progress = tag.getInt("Progress");
        quality = tag.getInt("Quality");
        if (selected >= 0 && tag.hasUUID("Authorizer") && duration > 0 && duration <= 30000
                && progress >= 0 && progress < duration && quality >= 0 && quality <= 4
                && (quality == 0 ? finished.isEmpty() : finished.is(recipes().get(recipe).icon().getItem()))) {
            authorizer = tag.getUUID("Authorizer");
            paid = List.copyOf(input);
        } else {
            clear();
            for (var stack : input) {
                var remaining = stack;
                for (int i = 0; i < ingots.getSlots() && !remaining.isEmpty(); i++)
                    remaining = ingots.insertItem(i, remaining, false);
                if (!remaining.isEmpty()) paid = java.util.stream.Stream.concat(paid.stream(), java.util.stream.Stream.of(remaining)).toList();
            }
        }
    }
}
