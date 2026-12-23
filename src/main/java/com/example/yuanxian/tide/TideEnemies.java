package com.example.yuanxian.tide;

import com.example.yuanxian.drops.BeastCoreRuntime;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.beast.ProvincialHostiles;
import com.example.yuanxian.wilderness.BeastBirth;
import com.example.yuanxian.wilderness.WildernessRules;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

final class TideEnemies {
    static final String EVENT = "yuanxian_beast_tide";
    static final ResourceLocation HEALTH = ResourceLocation.parse("yuanxian:beast_tide_leader_health");
    private TideEnemies() {}

    private static List<String> local(String region) {
        List<String> result = new ArrayList<>();
        for (var rule : ProvincialHostiles.rules()) {
            if (rule.region().equals(region) && rule.behavior() != ProvincialHostiles.Behavior.SWIM) result.add(rule.id());
        }
        result.addAll(TideRules.get().local().getOrDefault(region, List.of()));
        return result;
    }

    static void prepare(TideSavedData.Battle battle, String region) {
        TideRules rules = TideRules.get();
        var local = local(region);
        if (local.isEmpty()) throw new IllegalArgumentException("此州没有可用的陆战妖兽");
        var normal = new ArrayList<>(local);
        normal.addAll(rules.common());
        normal.addAll(local); // keep the battle's regional species recognisable
        var foreign = ProvincialHostiles.rules().stream()
                .filter(rule -> !rule.region().equals(region) && rule.behavior() != ProvincialHostiles.Behavior.SWIM)
                .map(ProvincialHostiles.Rule::id).sorted().toList();
        var choices = new ArrayList<>(foreign);
        var random = new Random(battle.id.getMostSignificantBits());
        Collections.shuffle(choices, random);
        var visitors = choices.subList(0, Math.min(2, choices.size()));
        int total = rules.waves().stream().mapToInt(Integer::intValue).sum();
        int wanted = visitors.isEmpty() ? 0 : (total * rules.foreignPercent() + 50) / 100;
        List<Integer> slots = new ArrayList<>();
        int leaderSlot = rules.waves().subList(0, rules.leaderWave() - 1).stream().mapToInt(Integer::intValue).sum();
        for (int i = 0; i < total; i++) if (i != leaderSlot) slots.add(i);
        Collections.shuffle(slots, random);
        var visitingSlots = new java.util.HashSet<>(slots.subList(0, Math.min(wanted, slots.size())));
        int count = 0;
        for (int wave = 1; wave <= rules.waves().size(); wave++) {
            for (int i = 0; i < rules.waves().get(wave - 1); i++, count++) {
                boolean leader = count == leaderSlot, visitor = visitingSlots.contains(count);
                var pool = leader ? local : visitor ? visitors : normal;
                String species = pool.get(random.nextInt(pool.size()));
                battle.enemies.add(new TideSavedData.Enemy(UUID.randomUUID(), species, wave, leader, visitor));
            }
        }
    }

    static Component name(String species) { return Component.translatable("entity.yuanxian." + species); }

    static BeastEntity create(ServerLevel level, TideSavedData.Battle battle, TideSavedData.Enemy slot, String region) {
        var entityType = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("yuanxian:" + slot.species()));
        if (!(entityType.create(level) instanceof BeastEntity beast)) return null;
        var direction = TideFront.outward(battle);
        if (slot.leader()) {
            beast.getAttribute(Attributes.SCALE).setBaseValue(TideRules.get().leaderScale());
            beast.refreshDimensions();
            beast.setCustomName(name(slot.species()).copy().append("首领"));
            beast.setCustomNameVisible(true);
            // 首领必得一颗传说妖丹，由兽潮发放；演练不发，也不占用。
            if (!battle.trial) BeastCoreRuntime.reserveLegendary(beast);
        }
        var random = new Random(slot.id().getLeastSignificantBits() ^ level.getGameTime() / 10);
        beast.setYRot(direction.getOpposite().toYRot());
        BlockPos point = battle.assault != null ? battle.assault.place(level, beast, slot, random)
                : placeAtOpenEntrance(level, battle, beast, random);
        if (point == null) return null;
        beast.setUUID(slot.id());
        beast.getPersistentData().putUUID(EVENT, battle.id);
        beast.setPersistenceRequired();
        var wild = WildernessRules.bundled().region(region).orElseThrow();
        var realm = slot.leader() && battle.year >= TideRules.get().earlyYears()
                ? wild.encounterMax() : wild.beast().sample(level.getSeed(), battle.city, slot.id().getLeastSignificantBits());
        if (slot.leader() && battle.year < TideRules.get().earlyYears()) realm = wild.beast().max();
        beast.assignWildernessBirth(new BeastBirth(realm, region, point.getX(), point.getY(), point.getZ(), false));
        if (slot.leader()) {
            var health = beast.getAttribute(Attributes.MAX_HEALTH);
            health.addPermanentModifier(new AttributeModifier(HEALTH,
                    beast.getMaxHealth() * (TideRules.get().leaderHealth() - 1), AttributeModifier.Operation.ADD_VALUE));
        }
        beast.setHealth(beast.getMaxHealth());
        return beast;
    }

    // Zhongzhou has a public entrance but no moving gate or authored assault area.
    private static BlockPos placeAtOpenEntrance(ServerLevel level, TideSavedData.Battle battle,
                                                 BeastEntity beast, Random random) {
        var direction = TideFront.outward(battle);
        for (int i = 0; i < 16; i++) {
            BlockPos beside = BlockPos.of(battle.gate).relative(direction, TideRules.get().spawnDistance() - random.nextInt(13))
                    .relative(direction.getClockWise(), random.nextInt(19) - 9);
            var at = TideFront.ground(level, beside, 10);
            if (at == null) continue;
            beast.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, beast.getYRot(), 0);
            if (level.noCollision(beast) && level.getEntities(beast, beast.getBoundingBox().inflate(.25)).isEmpty()) return at;
        }
        return null;
    }
}
