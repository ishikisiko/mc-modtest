package com.example.yuanxian.entity.npc;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.aptitude.AptitudeContent;
import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.drops.DropRules;
import com.example.yuanxian.drops.DropRuntime;
import com.example.yuanxian.drops.SpiritStoneAmounts;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.journey.JourneyTriggers;
import com.example.yuanxian.journey.MilestoneTrigger;
import com.example.yuanxian.stats.RealmKey;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import com.example.yuanxian.wilderness.WildernessRosterRuntime;
import com.example.yuanxian.wilderness.WildernessRules;
import com.example.yuanxian.wilderness.runtime.WildernessRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class EvilCultivatorEntity extends NpcEntity implements Enemy {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "evil_cultivator");
    private static final String BIRTH = "yuanxian:evil_cultivator_birth";

    public EvilCultivatorEntity(EntityType<? extends EvilCultivatorEntity> type, Level level) {
        super(type, level);
        xpReward = EvilCultivatorRules.get().attributes().experience();
    }

    public static AttributeSupplier.Builder createAttributes() {
        var stats = EvilCultivatorRules.get().attributes();
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, stats.health())
                .add(Attributes.ATTACK_DAMAGE, stats.attack()).add(Attributes.ATTACK_KNOCKBACK, 0)
                .add(Attributes.ARMOR, stats.armor()).add(Attributes.MOVEMENT_SPEED, stats.speed())
                .add(Attributes.FOLLOW_RANGE, stats.followRange());
    }

    @Override protected double strollSpeedModifier() { return EvilCultivatorRules.get().attributes().strollSpeed(); }

    @Override protected void registerGoals() {
        super.registerGoals();
        enableWildCombat(WildFaction.EVIL);
    }

    @Override protected boolean shouldDespawnInPeaceful() { return true; }
    @Override public boolean removeWhenFarAway(double distance) {
        return getPersistentData().getCompound(BIRTH).getBoolean("natural");
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.PLAYER_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.PLAYER_DEATH; }

    private static boolean natural(MobSpawnType reason) {
        return reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION;
    }

    public static boolean checkSpawn(EntityType<EvilCultivatorEntity> type, ServerLevelAccessor world,
            MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (!natural(reason)) return Mob.checkMobSpawnRules(type, world, reason, pos, random);
        return WildernessRosterRuntime.checkSpawn(type, world, reason, pos, random) && WildernessRuntime.wildSurface(world, pos);
    }

    @SubscribeEvent
    public static void finalizeNaturalBirth(FinalizeSpawnEvent event) {
        if (!(event.getEntity() instanceof EvilCultivatorEntity npc) || !natural(event.getSpawnType())
                || npc.getPersistentData().contains(BIRTH)) return;
        var world = event.getLevel();
        var level = world.getLevel();
        var pos = npc.blockPosition();
        var region = WildernessRuntime.regionAt(level, pos);
        if (region.isEmpty() || !WildernessRuntime.wildSurface(world, pos)) {
            event.setSpawnCancelled(true);
            return;
        }
        npc.rememberBirth(level, region.get(), true);
    }

    private void rememberBirth(ServerLevel level, String region, boolean naturallySpawned) {
        RealmKey realm = WildernessRules.bundled().region(region)
                .map(r -> r.rogue().sample(level.getSeed(), region, getRandom().nextLong()))
                .orElseGet(() -> EvilCultivatorRules.get().fallback());
        var data = new CompoundTag();
        data.putString("region", region);
        data.putString("realm", realm.realmId());
        data.putInt("stage", realm.stage());
        data.putLong("pos", blockPosition().asLong());
        data.putBoolean("natural", naturallySpawned);
        getPersistentData().put(BIRTH, data);
    }

    /** Called by the shared join lifecycle after equipment exists, before generic cultivation preparation. */
    void initializeEncounter() {
        if (!(level() instanceof ServerLevel server) || isLedgerAvatar()) return;
        if (!getPersistentData().contains(BIRTH)) {
            rememberBirth(server, WildernessRuntime.regionAt(server, blockPosition()).orElse(""), false);
        }
        if (StatsRuntime.assignedRealm(this).isEmpty()) {
            var birth = getPersistentData().getCompound(BIRTH);
            StatsRuntime.applyRealm(this, birth.getString("realm"), birth.getInt("stage"));
        }
        NpcSkillRuntime.initializeWild(this);
    }

    @Override protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentPlayerHit) {
        super.dropCustomDeathLoot(level, source, recentPlayerHit);
        var rules = EvilCultivatorRules.get();
        var stones = rules.tier(prodigy()).spiritStones();
        Integer realmRank = StatsRuntime.assignedRealm(this).map(DropRuntime::realmRank).orElse(null);
        int realmLevel = DropRules.realmLevel(realmRank);
        var bounds = SpiritStoneAmounts.forRealm(stones.getFirst(), stones.getLast(), realmLevel);
        int count = getRandom().nextIntBetweenInclusive(bounds.min(), bounds.max());
        DropRuntime.splitStacks(new ItemStack(ModItems.LOW_GRADE_SPIRIT_STONE.get()), count, this::spawnAtLocation);
        var manual = EvilCultivatorTechniques.manual(this, source);
        if (!manual.isEmpty()) {
            spawnAtLocation(manual);
            if (getKillCredit() instanceof ServerPlayer killer)
                JourneyTriggers.milestone(killer, MilestoneTrigger.Event.MANUAL_LOOTED);
        }
        rules.studyLoot().roll(realmLevel, getRandom().nextDouble(), id -> AptitudeRuntime.score(this, id))
                .ifPresent(drop -> spawnAtLocation(AptitudeContent.create(drop.kind(), drop.craft(), drop.tier())));
    }
}
