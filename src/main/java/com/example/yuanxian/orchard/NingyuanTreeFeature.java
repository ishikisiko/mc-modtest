package com.example.yuanxian.orchard;

import com.example.yuanxian.wilderness.WildernessRules;
import com.example.yuanxian.wilderness.runtime.WildernessRuntime;
import com.mojang.serialization.Codec;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/** Zero selects a regional wild tree. Each nursery has a separate fixed-tier feature. */
public final class NingyuanTreeFeature extends Feature<NingyuanTreeFeature.Config> {
    public record Config(int plantedTier) implements FeatureConfiguration {
        static final Codec<Config> CODEC = Codec.intRange(0, 3).fieldOf("planted_tier")
                .xmap(Config::new, Config::plantedTier).codec();
    }

    public NingyuanTreeFeature() { super(Config.CODEC); }

    @Override public boolean place(FeaturePlaceContext<Config> context) {
        var level = context.level();
        var origin = context.origin();
        var random = context.random();
        int tier = context.config().plantedTier();
        boolean wild = tier == 0;
        if (wild) {
            String ceiling = WildernessRuntime.regionAt(level.getLevel(), origin)
                    .flatMap(WildernessRules.bundled()::region)
                    .map(region -> region.beast().max().realmId()).orElse("");
            tier = OrchardRules.get().wildTier(ceiling, random.nextDouble());
        }
        int form = random.nextInt(NingyuanTreePlan.FORMS);
        var plan = NingyuanTreePlan.get(tier, form);
        return new OrchardPlacement(level, origin, plan).plant(wild, random);
    }
}
