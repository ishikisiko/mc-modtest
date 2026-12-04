package com.example.yuanxian.cultivation.qi;

import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.fate.FateState;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import com.example.yuanxian.enchanting.SealRune;
import com.example.yuanxian.equipment.immortal.ArmorSetEquipment;
import com.example.yuanxian.sim.cultivation.SpiritualPowerMath;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

import java.util.OptionalLong;

/** Shared cap lookup and pure bounded arithmetic; it never mutates a player attachment. */
public final class SpiritualPower {
    private SpiritualPower() { }

    /** Baseline stage capacity for callers without an owning fate attachment. */
    public static long cap(RegistryAccess registries, CultivationProfile profile) {
        return SpiritualPowerMath.capacity(stageCapacity(registries, profile),
                0, HeartTechniques.spiritCapacity(registries, profile));
    }

    private static long stageCapacity(RegistryAccess registries, CultivationProfile profile) {
        return registries.registry(ModCultivationRegistries.REALMS)
                .flatMap(registry -> registry.getOptional(profile.realmId()))
                .flatMap(realm -> realm.stages().stream()
                        .filter(stage -> stage.id().equals(profile.stageId())).findFirst())
                .map(stage -> com.example.yuanxian.cultivation.CultivationStats.find(profile).map(com.example.yuanxian.stats.CultivationStatsRules.Body::power).orElse(0L)).orElse(0L);
    }

    /** Same definition lookup on both sides; eligibility uses the prospective profile on commit. */
    public static long cap(RegistryAccess registries, CultivationProfile profile, FateState fates) {
        double bonus = fates.confirmed() ? registries.registry(ModCultivationRegistries.INNATE_FATES)
                .map(registry -> fates.selected().stream()
                        .map(net.minecraft.resources.ResourceLocation::parse)
                        .map(registry::get)
                        .filter(java.util.Objects::nonNull)
                        .filter(definition -> definition.active(profile.spiritualRoot()))
                        .mapToDouble(definition -> definition.effect("power_cap_bonus")).sum()).orElse(0.0) : 0;
        return SpiritualPowerMath.capacity(stageCapacity(registries, profile),
                bonus, HeartTechniques.spiritCapacity(registries, profile));
    }

    public static long equippedCap(RegistryAccess registries, CultivationProfile profile, FateState fates, LivingEntity wearer) {
        long base = cap(registries, profile, fates);
        if (wearer == null) return base;
        long setBonus = ArmorSetEquipment.spiritBonus(wearer, profile);
        long equipped = base + Math.min(setBonus, Long.MAX_VALUE - base);
        return SpiritualPowerMath.capacity(equipped, SealRune.JULING.worn(wearer, EquipmentSlot.HEAD)
                + com.example.yuanxian.equipment.traits.InnateGearCombat.capacityBonus(wearer));
    }

    public static long clamp(long current, long cap) {
        return SpiritualPowerMath.clamp(current, cap);
    }

    /** Refusal has no replacement value, so the caller cannot accidentally commit a partial cost. */
    public static OptionalLong spend(long current, long cap, long cost) {
        return SpiritualPowerMath.spend(current, cap, cost);
    }

    public static long recover(long current, long cap, long amount) {
        return SpiritualPowerMath.recover(current, cap, amount);
    }
}
