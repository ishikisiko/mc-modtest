package com.example.myvillage.exploration.treasure;

import com.example.myvillage.block.TreasureChestBlock.Tier;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;

public record TreasureRules(int fragments, int pityChests, int focusPercent, Map<String, Reward> tiers) {
    public record Reward(int fragmentPercent, int heavenPercent, int minStones, int maxStones) {
        static final Codec<Reward> CODEC = RecordCodecBuilder.create(b -> b.group(
                Codec.intRange(0,100).fieldOf("fragment_percent").forGetter(Reward::fragmentPercent),
                Codec.intRange(0,100).fieldOf("heaven_percent").forGetter(Reward::heavenPercent),
                Codec.intRange(1,64).fieldOf("stones_min").forGetter(Reward::minStones),
                Codec.intRange(1,64).fieldOf("stones_max").forGetter(Reward::maxStones)
        ).apply(b, Reward::new));
        public Reward { if (maxStones < minStones) throw new IllegalArgumentException("宝箱灵石数量范围无效"); }
    }
    private static final Codec<TreasureRules> CODEC = RecordCodecBuilder.create(b -> b.group(
            Codec.intRange(2,64).fieldOf("fragments_per_manual").forGetter(TreasureRules::fragments),
            Codec.intRange(1,100).fieldOf("pity_chests").forGetter(TreasureRules::pityChests),
            Codec.intRange(0,100).fieldOf("focus_percent").forGetter(TreasureRules::focusPercent),
            Codec.unboundedMap(Codec.STRING, Reward.CODEC).fieldOf("tiers").forGetter(TreasureRules::tiers)
    ).apply(b,TreasureRules::new));

    public TreasureRules {
        tiers = Map.copyOf(tiers);
        for (Tier tier : Tier.values()) Objects.requireNonNull(tiers.get(tier.getSerializedName()));
    }

    public static final TreasureRules INSTANCE = load();
    private static TreasureRules load() {
        try (var reader = new InputStreamReader(Objects.requireNonNull(TreasureRules.class.getResourceAsStream(
                "/data/yuanxian/exploration/personal_treasure.json")), StandardCharsets.UTF_8)) {
            return CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
        } catch (IOException e) { throw new IllegalStateException("无法读取个人宝箱奖励", e); }
    }
}
