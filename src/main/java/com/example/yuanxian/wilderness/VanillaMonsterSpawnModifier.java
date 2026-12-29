package com.example.yuanxian.wilderness;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.entity.undead.UndeadRules;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Changes the biome lottery once; individual spawn attempts and mob caps stay vanilla.
 * {@code undeadVariantShare} 是行尸在僵尸类、骸弓在骷髅类里占的数量比例。
 */
public record VanillaMonsterSpawnModifier(double multiplier, double undeadVariantShare) implements BiomeModifier {
    public static final MapCodec<VanillaMonsterSpawnModifier> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.doubleRange(0, 1).fieldOf("multiplier").forGetter(VanillaMonsterSpawnModifier::multiplier),
            Codec.doubleRange(0, 1).optionalFieldOf("undead_variant_share", 0.0).forGetter(VanillaMonsterSpawnModifier::undeadVariantShare)
    ).apply(instance, VanillaMonsterSpawnModifier::new));
    private static final Set<EntityType<?>> ZOMBIES = Set.of(EntityType.ZOMBIE, EntityType.ZOMBIE_VILLAGER, EntityType.HUSK);
    private static final Set<EntityType<?>> SKELETONS = Set.of(EntityType.SKELETON, EntityType.STRAY, EntityType.BOGGED);
    private static final DeferredRegister<MapCodec<? extends BiomeModifier>> SERIALIZERS = DeferredRegister.create(
            NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, YuanxianMod.MOD_ID);
    static { SERIALIZERS.register("scale_vanilla_monsters", () -> CODEC); }

    public VanillaMonsterSpawnModifier {
        if (!Double.isFinite(multiplier) || multiplier <= 0 || multiplier > 1)
            throw new IllegalArgumentException("Monster spawn multiplier must be finite and in (0, 1]");
        if (!(undeadVariantShare >= 0 && undeadVariantShare < 1))
            throw new IllegalArgumentException("Undead variant share must be in [0, 1)");
    }

    public static void register(IEventBus bus) { SERIALIZERS.register(bus); }

    @Override public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.MODIFY) return;
        var spawns = builder.getMobSpawnSettings().getSpawner(MobCategory.MONSTER);
        spawns.replaceAll(spawn -> {
            if (spawn.type.getCategory() != MobCategory.MONSTER
                    || !BuiltInRegistries.ENTITY_TYPE.getKey(spawn.type).getNamespace().equals("minecraft")) return spawn;
            return scaled(spawn, multiplier);
        });
        if (undeadVariantShare > 0) {
            share(spawns, ZOMBIES::contains, "corpse");
            share(spawns, SKELETONS::contains, "archer");
        }
    }

    /** 变体从同类原版怪物手里分走名额，两者合计的出现数量不变。没有登记变体的群系保持原样。 */
    private void share(List<SpawnerData> spawns, Predicate<EntityType<?>> vanilla, String family) {
        Predicate<EntityType<?>> variant = type -> variant(type, family);
        double before = amount(spawns, vanilla), own = amount(spawns, variant);
        if (before == 0 || own == 0) return;
        double raise = before * undeadVariantShare / own;
        spawns.replaceAll(spawn -> vanilla.test(spawn.type) ? scaled(spawn, 1 - undeadVariantShare)
                : variant.test(spawn.type) ? scaled(spawn, raise) : spawn);
    }

    private static boolean variant(EntityType<?> type, String family) {
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        return id.getNamespace().equals(YuanxianMod.MOD_ID) && UndeadRules.get().variants().stream()
                .anyMatch(v -> v.id().equals(id.getPath()) && v.family().equals(family));
    }

    /** 原版每次抽中一条就放出一组，出现数量按权重乘平均组数比较。 */
    private static double amount(List<SpawnerData> spawns, Predicate<EntityType<?>> chosen) {
        return spawns.stream().filter(spawn -> chosen.test(spawn.type))
                .mapToDouble(spawn -> spawn.getWeight().asInt() * (spawn.minCount + spawn.maxCount) / 2.0).sum();
    }

    /** Zero remains disabled. Positive entries retain at least one lottery ticket. */
    private static SpawnerData scaled(SpawnerData spawn, double factor) {
        int old = spawn.getWeight().asInt();
        int weight = old == 0 ? 0 : Math.max(1, (int) Math.round(old * factor));
        return weight == old ? spawn : new SpawnerData(spawn.type, weight, spawn.minCount, spawn.maxCount);
    }

    @Override public MapCodec<? extends BiomeModifier> codec() { return CODEC; }
}
