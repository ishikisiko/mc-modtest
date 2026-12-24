package com.example.yuanxian.journey;

import com.example.yuanxian.cultivation.CultivationMemory;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.CultivationRecovery;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.fate.FateService;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 进度条件 {@code yuanxian:cultivation}：境界、功法或天命改变时检查，登录时补查一次。
 * 所有条件可省略，写了几项就要同时满足几项。境界按到过的最高处算，死亡掉境不影响。
 */
public final class CultivationTrigger extends SimpleCriterionTrigger<CultivationTrigger.Instance> {
    @Override
    public Codec<Instance> codec() {
        return Instance.CODEC;
    }

    public void trigger(ServerPlayer player) {
        CultivationProfile profile = CultivationService.getProfile(player);
        trigger(player, instance -> instance.matches(player, profile));
    }

    /**
     * @param reached 至少到过的境界与小阶段
     * @param technique 已学会的指定功法
     * @param category 已学会该类别的任意一门功法
     * @param fatesConfirmed 天命是否已确认
     */
    public record Instance(Optional<ContextAwarePredicate> player, Optional<CultivationMemory.Stage> reached,
            Optional<ResourceLocation> technique, Optional<TechniqueCategory> category,
            Optional<Boolean> fatesConfirmed) implements SimpleCriterionTrigger.SimpleInstance {
        public static final Codec<Instance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Instance::player),
                CultivationMemory.Stage.CODEC.optionalFieldOf("reached").forGetter(Instance::reached),
                ResourceLocation.CODEC.optionalFieldOf("technique").forGetter(Instance::technique),
                TechniqueCategory.CODEC.optionalFieldOf("category").forGetter(Instance::category),
                Codec.BOOL.optionalFieldOf("fates_confirmed").forGetter(Instance::fatesConfirmed)
        ).apply(instance, Instance::new));

        boolean matches(ServerPlayer player, CultivationProfile profile) {
            if (reached.isPresent() && !CultivationRecovery.covers(player.registryAccess(), profile, reached.get())) {
                return false;
            }
            if (technique.isPresent() && !profile.learnedTechniques().containsKey(technique.get())) return false;
            if (category.isPresent() && !knows(player, profile, category.get())) return false;
            return fatesConfirmed.isEmpty() || fatesConfirmed.get() == FateService.state(player).confirmed();
        }

        private static boolean knows(ServerPlayer player, CultivationProfile profile, TechniqueCategory wanted) {
            return player.registryAccess().registry(ModCultivationRegistries.TECHNIQUES)
                    .filter(techniques -> profile.learnedTechniques().keySet().stream().map(techniques::get)
                            .anyMatch(technique -> technique != null && technique.category() == wanted))
                    .isPresent();
        }
    }
}
