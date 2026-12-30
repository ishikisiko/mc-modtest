package com.example.yuanxian.exploration.treasure;

import com.example.yuanxian.alchemy.AlchemyKnowledge;
import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.aptitude.AptitudeContent;
import com.example.yuanxian.aptitude.AptitudeRules;
import com.example.yuanxian.block.TreasureChestBlock.Tier;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.spiritstone.SpiritStoneDenominations;
import com.example.yuanxian.storagebag.StorageBagItem;
import com.example.yuanxian.wilderness.dungeon.DungeonChest;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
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
    record Training(String kind, String aptitude, int tier, int count) {}

    private TreasureRewards() {}

    static boolean fill(SimpleContainer inventory, ServerPlayer player, Tier tier, String provinceId,
                        DungeonChest ticket, String progressionKey) {
        var rules = TreasureRules.INSTANCE;
        var reward = rules.tiers().get(tier.getSerializedName());
        var province = rules.province(provinceId);
        var search = FragmentSearch.of(player);
        var random = player.getRandom();
        boolean ordinary = ticket == null || ticket.study();
        boolean rollsFragment = ordinary || (ticket != null && ticket.setPiece());
        Roll result = rollsFragment ? fragment(player,ticket,search,reward,rules,random)
                : new Roll(null,search.misses());
        if (ticket != null && ticket.setPiece() && result.fragment() == null) {
            player.displayClientMessage(Component.literal("本州没有符合条件的残卷，这只赤匣仍可稍后领取。"),true);
            return false;
        }
        if (result.fragment() != null) inventory.setItem(1, TechniqueFragmentItem.of(result.fragment().id()));
        int stones = random.nextIntBetweenInclusive(province.stoneUnits(reward.minStones()),
                province.stoneUnits(reward.maxStones()));
        var denominations = SpiritStoneDenominations.get();
        denominations.decompose(BigInteger.valueOf(stones)).forEach((id, quantity) ->
                add(inventory, denominations.tier(id).item(), quantity.intValueExact()));
        var supply = ticket == null ? null : ticket.supply();
        for (var item : supplies(province,reward,random,supply)) add(inventory,item,1);
        if (progressionKey != null && province.aptitudeTier() > 0) {
            var pool = rules.progression().get(progressionKey);
            var training = training(province, pool, random);
            if (training != null) {
                var stack = AptitudeContent.create(training.kind(), training.aptitude(), training.tier());
                stack.setCount(training.count());
                if (!inventory.addItem(stack).isEmpty()) throw new IllegalStateException("探索箱资质奖励超过容量");
            }
            if (pool.formulaPercent() > 0 && random.nextInt(100) < pool.formulaPercent()) {
                String recipe = formula(province, progressionKey.equals("tomb/alchemy"),
                        id -> AlchemyKnowledge.knows(player, id), random);
                var definition = AlchemyRules.get().recipe(recipe).orElseThrow();
                add(inventory, ResourceLocation.parse(definition.formula()), 1);
            }
        }
        if (ordinary) new FragmentSearch(search.focus(), result.misses()).save(player);
        if (ticket != null) ticket.opened(player,result.fragment() == null ? null : result.fragment().id());
        return true;
    }

    static Training training(TreasureRules.Province province, TreasureRules.Progression pool, RandomSource random) {
        if (random.nextInt(100) >= pool.trainingPercent()) return null;
        var rules = AptitudeRules.get();
        int tier = Math.min(pool.maxTier(), province.aptitudeTier());
        return switch (choose(pool.training(), random)) {
            case "alchemy" -> new Training("book", "alchemy", tier, pool.bookCount());
            case "craft" -> new Training("book", choose(rules.crafts(), random), tier, pool.bookCount());
            case "weapon" -> new Training("book", choose(rules.weapons(), random), tier, pool.bookCount());
            case "research" -> new Training("research", choose(rules.crafts(), random), tier, 1);
            case "fruit" -> new Training("fruit", choose(rules.elements(), random), tier, 1);
            default -> throw new IllegalStateException("未知个人宝箱资质奖励");
        };
    }

    // 丹室按州别丹方顺序补缺，其他箱子在未知丹方中随机抽取。
    static String formula(TreasureRules.Province province, boolean alchemyRoom, Predicate<String> known,
                          RandomSource random) {
        var unknown = province.formulas().stream().filter(known.negate()).toList();
        if (unknown.isEmpty()) return choose(province.formulas(), random);
        return alchemyRoom ? unknown.getFirst() : choose(unknown, random);
    }

    private static Roll fragment(ServerPlayer player, DungeonChest ticket, FragmentSearch search,
                                 TreasureRules.Reward reward, TreasureRules rules, RandomSource random) {
        boolean set = ticket != null && ticket.setPiece();
        var pinned = set ? ticket.technique() : null;
        var realm = set ? ticket.realm() : null;
        Map<ResourceLocation, Integer> held = set ? Map.of() : heldFragments(player);
        var registry = player.registryAccess().registryOrThrow(ModCultivationRegistries.TECHNIQUES);
        var known = CultivationService.getProfile(player).learnedTechniques().keySet();
        List<Candidate> pool = new ArrayList<>();
        for (var entry : registry.entrySet()) {
            var id = entry.getKey().location();
            TechniqueDefinition definition = entry.getValue();
            if (!TechniqueFragmentItem.eligible(id, definition)) continue;
            if (set && definition.requirements().minimumRealm().filter(realm::equals).isEmpty()) continue;
            int count = held.getOrDefault(id, 0);
            pool.add(new Candidate(id, definition.grade(), search.focus().matches(definition),
                    known.contains(id) || count >= rules.fragments() ? 0 : count));
        }
        pool.sort(Comparator.comparing(Candidate::id));
        if (!set) return roll(pool,search,reward,rules,random);
        return new Roll(setFragment(pool,known,pinned,reward,rules,random),search.misses());
    }

    static Candidate setFragment(List<Candidate> pool, Set<ResourceLocation> known, ResourceLocation pinned,
                                 TreasureRules.Reward reward, TreasureRules rules, RandomSource random) {
        if (pool.isEmpty()) return null;
        if (pinned != null) return pool.stream().filter(c -> pinned.equals(c.id())).findFirst().orElse(null);
        var unlearned = pool.stream().filter(c -> !known.contains(c.id())).toList();
        var eligible = unlearned.isEmpty() ? pool : unlearned;
        var focus = eligible.stream().filter(Candidate::focused).toList();
        var candidates = !focus.isEmpty() && random.nextInt(100) < rules.focusPercent() ? focus : eligible;
        return chooseGrade(candidates,reward,random);
    }

    private static Candidate chooseGrade(List<Candidate> candidates,TreasureRules.Reward reward,RandomSource random) {
        int grade = random.nextInt(100) < reward.heavenPercent() ? 4 : 3;
        var graded = candidates.stream().filter(c -> c.grade() == grade).toList();
        return choose(graded.isEmpty() ? candidates : graded,random);
    }

    static List<ResourceLocation> supplies(TreasureRules.Province province, TreasureRules.Reward reward,
                                           RandomSource random) {
        return supplies(province,reward,random,null);
    }

    static List<ResourceLocation> supplies(TreasureRules.Province province, TreasureRules.Reward reward,
                                           RandomSource random, ResourceLocation fixed) {
        List<ResourceLocation> chosen = new ArrayList<>();
        var regular = new ArrayList<>(province.supplies());
        if (fixed != null) {
            chosen.add(fixed);
            regular.remove(fixed);
        }
        for (int i = chosen.size(); i < reward.supplyRolls() && !regular.isEmpty(); i++)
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
            result = chooseGrade(candidates,reward,random);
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
