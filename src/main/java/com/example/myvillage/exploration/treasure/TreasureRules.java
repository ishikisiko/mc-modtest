package com.example.myvillage.exploration.treasure;

import com.example.myvillage.block.TreasureChestBlock.Tier;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

public record TreasureRules(int fragments, int pityChests, int focusPercent, Map<String, Reward> tiers,
                            Map<String, Province> provinces) {
    public record Reward(int fragmentPercent, int heavenPercent, int minStones, int maxStones,
                         int supplyRolls, int premiumRolls) {
        static final Codec<Reward> CODEC = RecordCodecBuilder.create(b -> b.group(
                Codec.intRange(0,100).fieldOf("fragment_percent").forGetter(Reward::fragmentPercent),
                Codec.intRange(0,100).fieldOf("heaven_percent").forGetter(Reward::heavenPercent),
                Codec.intRange(1,64).fieldOf("stones_min").forGetter(Reward::minStones),
                Codec.intRange(1,64).fieldOf("stones_max").forGetter(Reward::maxStones),
                Codec.intRange(0,2).fieldOf("supply_rolls").forGetter(Reward::supplyRolls),
                Codec.intRange(0,1).fieldOf("premium_rolls").forGetter(Reward::premiumRolls)
        ).apply(b, Reward::new));
        public Reward { if (maxStones < minStones) throw new IllegalArgumentException("宝箱灵石数量范围无效"); }
    }

    public record Province(int stonePercent, List<ResourceLocation> supplies, List<ResourceLocation> premium) {
        static final Codec<Province> CODEC = RecordCodecBuilder.create(b -> b.group(
                Codec.intRange(100,10000).fieldOf("stone_percent").forGetter(Province::stonePercent),
                ResourceLocation.CODEC.listOf().fieldOf("supplies").forGetter(Province::supplies),
                ResourceLocation.CODEC.listOf().fieldOf("premium").forGetter(Province::premium)
        ).apply(b, Province::new));

        public Province {
            supplies = List.copyOf(supplies);
            premium = List.copyOf(premium);
            var items = new HashSet<>(supplies);
            items.addAll(premium);
            if (items.size() != supplies.size() + premium.size())
                throw new IllegalArgumentException("州别宝箱物资重复");
        }

        int stoneUnits(int base) {
            return (base * stonePercent + 50) / 100;
        }
    }

    private static final Province OUTSIDE = new Province(100, List.of(), List.of());
    private static final Codec<TreasureRules> CODEC = RecordCodecBuilder.create(b -> b.group(
            Codec.intRange(2,64).fieldOf("fragments_per_manual").forGetter(TreasureRules::fragments),
            Codec.intRange(1,100).fieldOf("pity_chests").forGetter(TreasureRules::pityChests),
            Codec.intRange(0,100).fieldOf("focus_percent").forGetter(TreasureRules::focusPercent),
            Codec.unboundedMap(Codec.STRING, Reward.CODEC).fieldOf("tiers").forGetter(TreasureRules::tiers),
            Codec.unboundedMap(Codec.STRING, Province.CODEC).fieldOf("provinces").forGetter(TreasureRules::provinces)
    ).apply(b,TreasureRules::new));

    public TreasureRules {
        tiers = Map.copyOf(tiers);
        provinces = Map.copyOf(provinces);
        for (Tier tier : Tier.values()) {
            Reward reward = Objects.requireNonNull(tiers.get(tier.getSerializedName()), "缺少宝箱档次 " + tier);
            provinces.forEach((id, province) -> {
                if (province.supplies().size() < reward.supplyRolls() || province.premium().size() < reward.premiumRolls())
                    throw new IllegalArgumentException("州别宝箱物资不足 " + id + " " + tier);
            });
        }
    }

    Province province(String id) { return provinces.getOrDefault(id, OUTSIDE); }

    public static final TreasureRules INSTANCE = load();
    private static TreasureRules load() {
        try (var reader = new InputStreamReader(Objects.requireNonNull(TreasureRules.class.getResourceAsStream(
                "/data/yuanxian/exploration/personal_treasure.json")), StandardCharsets.UTF_8)) {
            return CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
        } catch (IOException e) { throw new IllegalStateException("无法读取个人宝箱奖励", e); }
    }
}
