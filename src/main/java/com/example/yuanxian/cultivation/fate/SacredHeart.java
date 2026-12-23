package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.HeartMethod;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.Optional;

public final class SacredHeart {
    public static final String FATE = "yuanxian:sacred_earth_embryo";

    private SacredHeart() { }

    /** 天命直接传授心法，普通秘籍的灵根门槛不适用。炼气境界在装备时检查。 */
    public static CultivationProfile inherit(RegistryAccess registries, CultivationProfile profile, FateState fates) {
        var id = FateReworkRules.HEART_ID;
        if (!fates.confirmed() || !fates.selected().contains(FATE) || profile.learnedTechniques().containsKey(id))
            return profile;
        var fate = registries.registry(ModCultivationRegistries.INNATE_FATES)
                .flatMap(registry -> registry.getOptional(ResourceLocation.parse(FATE)));
        if (fate.isEmpty() || !fate.get().active(profile.spiritualRoot())) return profile;

        var heart = ModCultivationRegistries.technique(registries, id)
                .filter(definition -> HeartTechniques.slot(definition) == HeartMethod.Slot.DEFENSE)
                .orElseThrow(() -> new IllegalArgumentException("缺少《厚土镇岳经》的防守心法定义"));
        return profile.learnTechnique(id, heart);
    }

    public static FateReworkRules.Stage stage(CultivationProfile profile) {
        return stage(profile.realmId());
    }

    private static FateReworkRules.Stage stage(ResourceLocation realm) {
        int index = FateReworkRules.get().stage(realm);
        return index < 0 ? null : FateReworkRules.get().stages().get(index);
    }

    public static HeartMethod.Defense defense(CultivationProfile profile) {
        return defenseAt(profile.realmId());
    }

    public static HeartMethod.Defense defenseAt(ResourceLocation realm) {
        var stage = stage(realm);
        return new HeartMethod.Defense(HeartMethod.Direction.GENERAL, stage == null ? 0 : stage.defense(),
                stage == null ? 0 : stage.health(), Optional.empty(), HeartMethod.DefenseAttributes.NONE, Optional.empty());
    }

    public static double earthResistance(LivingEntity target) {
        var stage = stage(target);
        return stage == null ? 0 : stage.earthResistance();
    }

    public static double earthDamage(LivingEntity target) {
        var stage = stage(target);
        return stage == null ? 0 : stage.earthBonus();
    }

    private static FateReworkRules.Stage stage(LivingEntity target) {
        return target instanceof ServerPlayer player && FateService.has(player, FATE)
                ? stage(CultivationService.getProfile(player)) : null;
    }
}
