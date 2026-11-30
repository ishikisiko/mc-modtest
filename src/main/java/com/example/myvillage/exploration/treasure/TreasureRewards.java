package com.example.myvillage.exploration.treasure;

import com.example.myvillage.block.TreasureChestBlock.Tier;
import com.example.myvillage.cultivation.CultivationService;
import com.example.myvillage.cultivation.data.ModCultivationRegistries;
import com.example.myvillage.cultivation.data.TechniqueDefinition;
import com.example.myvillage.item.ModDataComponents;
import com.example.myvillage.spiritstone.SpiritStoneDenominations;
import com.example.myvillage.storagebag.StorageBagItem;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;

public final class TreasureRewards {
    record Candidate(ResourceLocation id, int grade, boolean focused, int held) {}
    record Roll(Candidate fragment, int misses) {}

    private TreasureRewards() {}

    static void fill(SimpleContainer inventory, ServerPlayer player, Tier tier, String provinceId) {
        var rules = TreasureRules.INSTANCE;
        var reward = rules.tiers().get(tier.getSerializedName());
        var province = rules.province(provinceId);
        var search = FragmentSearch.of(player);
        Map<ResourceLocation, Integer> held = heldFragments(player);
        var registry = player.registryAccess().registryOrThrow(ModCultivationRegistries.TECHNIQUES);
        var known = CultivationService.getProfile(player).learnedTechniques().keySet();
        List<Candidate> pool = new ArrayList<>();
        for (var entry : registry.entrySet()) {
            var id = entry.getKey().location();
            TechniqueDefinition definition = entry.getValue();
            if (!TechniqueFragmentItem.eligible(id, definition)) continue;
            int count = held.getOrDefault(id, 0);
            pool.add(new Candidate(id, definition.grade(), search.focus().matches(definition),
                    known.contains(id) || count >= rules.fragments() ? 0 : count));
        }
        pool.sort(Comparator.comparing(Candidate::id));
        var random = player.getRandom();
        Roll result = roll(pool, search, reward, rules, random);
        if (result.fragment() != null) inventory.setItem(1, TechniqueFragmentItem.of(result.fragment().id()));
        int stones = random.nextIntBetweenInclusive(province.stoneUnits(reward.minStones()),
                province.stoneUnits(reward.maxStones()));
        var denominations = SpiritStoneDenominations.get();
        denominations.decompose(BigInteger.valueOf(stones)).forEach((id, quantity) ->
                add(inventory, denominations.tier(id).item(), quantity.intValueExact()));
        for (var item : supplies(province, reward, random)) add(inventory, item, 1);
        new FragmentSearch(search.focus(), result.misses()).save(player);
    }

    static List<ResourceLocation> supplies(TreasureRules.Province province, TreasureRules.Reward reward,
                                           RandomSource random) {
        List<ResourceLocation> chosen = new ArrayList<>();
        var regular = new ArrayList<>(province.supplies());
        for (int i = 0; i < reward.supplyRolls() && !regular.isEmpty(); i++)
            chosen.add(regular.remove(random.nextInt(regular.size())));
        if (reward.premiumRolls() > 0 && !province.premium().isEmpty())
            chosen.add(choose(province.premium(), random));
        return chosen;
    }

    private static void add(SimpleContainer inventory, ResourceLocation id, int count) {
        Item item = BuiltInRegistries.ITEM.get(id);
        if (item == Items.AIR) throw new IllegalStateException("未知探索箱奖励物品 " + id);
        int limit = new ItemStack(item).getMaxStackSize();
        for (int remaining = count; remaining > 0; remaining -= limit) {
            var leftover = inventory.addItem(new ItemStack(item, Math.min(remaining, limit)));
            if (!leftover.isEmpty()) throw new IllegalStateException("探索箱奖励超过容量 " + id);
        }
    }

    static Roll roll(List<Candidate> pool, FragmentSearch search, TreasureRules.Reward reward,
                     TreasureRules rules, RandomSource random) {
        if (pool.isEmpty()) return new Roll(null, search.misses());
        int next = search.misses() + 1;
        boolean due = next >= rules.pityChests();
        if (!due && random.nextInt(100) >= reward.fragmentPercent()) return new Roll(null, next);

        var preferred = pool.stream().filter(Candidate::focused).toList();
        if (preferred.isEmpty()) preferred = pool;
        int best = preferred.stream().mapToInt(Candidate::held).max().orElse(0);
        Candidate result;
        if (due && best > 0) {
            result = choose(preferred.stream().filter(c -> c.held() == best).toList(), random);
        } else {
            boolean direct = due || random.nextInt(100) < rules.focusPercent();
            var candidates = direct ? preferred : pool;
            int grade = random.nextInt(100) < reward.heavenPercent() ? 4 : 3;
            var graded = candidates.stream().filter(c -> c.grade() == grade).toList();
            result = choose(graded.isEmpty() ? candidates : graded, random);
        }
        boolean advanced = preferred.contains(result) && (best == 0 || result.held() == best);
        return new Roll(result, due || advanced ? 0 : next);
    }

    private static <T> T choose(List<T> entries, RandomSource random) {
        return entries.get(random.nextInt(entries.size()));
    }

    private static Map<ResourceLocation, Integer> heldFragments(ServerPlayer player) {
        Map<ResourceLocation, Integer> counts = new HashMap<>();
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            count(counts, stack);
            if (stack.getItem() instanceof StorageBagItem)
                stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems()
                        .forEach(item -> count(counts, item));
        }
        return counts;
    }

    private static void count(Map<ResourceLocation, Integer> counts, ItemStack stack) {
        if (stack.getItem() instanceof TechniqueFragmentItem) {
            var id = stack.get(ModDataComponents.TECHNIQUE.get());
            if (id != null) counts.merge(id, stack.getCount(), Integer::sum);
        }
    }
}
