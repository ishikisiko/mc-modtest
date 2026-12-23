package com.example.yuanxian.drops;

import java.util.Optional;
import java.util.Random;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** A beast is born with one core. Its rarity is rolled once, saved with the beast and read again at death. */
public final class BeastCoreRuntime {
    private static final String RARITY="yuanxian:core_rarity",RESERVED="yuanxian:core_reserved";
    private BeastCoreRuntime(){}

    public static void register(){NeoForge.EVENT_BUS.addListener(BeastCoreRuntime::joined);}

    // Beasts saved before this rule have no rarity yet and receive one when their chunk loads.
    private static void joined(EntityJoinLevelEvent event) {
        if(!event.getLevel().isClientSide()&&event.getEntity() instanceof LivingEntity living)rarity(living);
    }
    public static Optional<String> element(Entity entity){return BeastCoreRules.bundled().element(id(entity));}

    /** Rarity index, or empty when this creature carries no beast core. */
    public static Optional<Integer> rarity(LivingEntity entity) {
        if(element(entity).isEmpty())return Optional.empty();
        var data=entity.getPersistentData();
        if(!data.contains(RARITY,Tag.TAG_ANY_NUMERIC))
            data.putInt(RARITY,BeastCoreRules.bundled().birthRarity(id(entity),new Random(entity.getRandom().nextLong())));
        return Optional.of(Mth.clamp(data.getInt(RARITY),0,BeastMaterialRules.bundled().rarities().size()-1));
    }
    /** Gives a tide leader its legendary core. The tide hands that core over, so the drop table must skip it. */
    public static void reserveLegendary(LivingEntity entity) {
        entity.getPersistentData().putInt(RARITY,BeastMaterialRules.bundled().rarities().size()-1);
        entity.getPersistentData().putBoolean(RESERVED,true);
    }
    static boolean reserved(LivingEntity entity){return entity.getPersistentData().getBoolean(RESERVED);}
    private static String id(Entity entity){return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();}
}
