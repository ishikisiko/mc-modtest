package com.example.yuanxian.wilderness.habitat;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.command.ModCommands;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import com.example.yuanxian.wilderness.BeastBirth;
import com.example.yuanxian.wilderness.WildernessRules;
import com.example.yuanxian.worldplan.runtime.WorldPlanRuntime;
import com.google.gson.Gson;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import java.util.*;

/** Site-specific additions to the normal mob spawner; no census or replacement wave. */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class HabitatRuntime {
    private static final String TAG = "yuanxian_habitat";
    private static final String ALARM = "yuanxian_habitat_alarm";
    // NaturalSpawner checks membership in the same SpawnerData list again at the final candidate position.
    private static final Map<HabitatRules.Kind, List<SpawnerData>> SPAWNS = new HashMap<>();
    private static final Set<Mob> INSTALLED = Collections.newSetFromMap(new WeakHashMap<>());
    public record Context(HabitatRules rules, HabitatLayout.Site site, HabitatRules.Kind kind, boolean leader, boolean guard) {}

    private HabitatRuntime() {}

    public static HabitatLayout layout(ServerLevel level) {
        return level.getServer().getWorldData().worldGenOptions().generateStructures()
                ? WorldPlanRuntime.generator(level).map(g -> g.habitats()).orElse(null) : null;
    }

    public static boolean tagged(LivingEntity entity) { return entity.getPersistentData().contains(TAG); }

    public static boolean tacticalPoint(Mob mob, BlockPos feet) {
        if (!tagged(mob)) return true;
        var c = member(mob);
        return c != null && c.site().contains(feet.getX(), feet.getZ(), c.rules().integer("pursuit_radius"));
    }

    static Context member(Mob mob) {
        if (!(mob.level() instanceof ServerLevel level) || !tagged(mob)) return null;
        var layout = layout(level);
        if (layout == null) return null;
        var tag = mob.getPersistentData().getCompound(TAG);
        for (var site : layout.sites()) if (site.id().equals(tag.getString("site")))
            return new Context(layout.rules(), site, layout.rules().kind(site.kind()),
                    tag.getBoolean("leader"), tag.getBoolean("guard"));
        return null;
    }

    @SubscribeEvent public static void potentialSpawns(LevelEvent.PotentialSpawns event) {
        if (event.getMobCategory() != MobCategory.MONSTER || !(event.getLevel() instanceof ServerLevel level)) return;
        var layout = layout(level);
        if (layout == null) return;
        var pos = event.getPos();
        var site = layout.spawningAt(pos.getX(), pos.getY(), pos.getZ());
        if (site == null || !habitatFloor(level, pos, layout.rules())) return;
        var entries = SPAWNS.computeIfAbsent(layout.rules().kind(site.kind()), HabitatRuntime::entries);
        for (var entry : entries) event.addSpawnerData(entry);
    }

    private static List<SpawnerData> entries(HabitatRules.Kind kind) {
        return kind.spawns().entrySet().stream().map(e -> {
            var key = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, e.getKey());
            var type = BuiltInRegistries.ENTITY_TYPE.get(key);
            if (type.getCategory() != MobCategory.MONSTER) throw new IllegalStateException("群落生成需要敌对生物：" + key);
            return new SpawnerData(type, e.getValue(), 1, 1);
        }).toList();
    }

    /** Daylight does not suppress surface fauna at its habitat. Artificial light and changed ground still matter. */
    public static boolean allowsHabitatSpawn(EntityType<?> type, ServerLevelAccessor level, BlockPos pos) {
        var layout = layout(level.getLevel());
        if (layout == null) return false;
        var site = layout.spawningAt(pos.getX(), pos.getY(), pos.getZ());
        if (site == null || !layout.rules().kind(site.kind()).spawns().containsKey(BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath()))
            return false;
        return habitatFloor(level, pos, layout.rules());
    }

    private static boolean habitatFloor(ServerLevelAccessor level, BlockPos pos, HabitatRules rules) {
        var floor = level.getBlockState(pos.below());
        return (floor.is(Blocks.MOSS_BLOCK) || floor.is(Blocks.COARSE_DIRT) || floor.is(Blocks.GRAVEL))
                && level.getBrightness(LightLayer.BLOCK, pos) <= rules.integer("max_block_light");
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void birth(FinalizeSpawnEvent event) {
        if (event.getSpawnType() != MobSpawnType.NATURAL) return;
        var mob = event.getEntity();
        if (!allowsHabitatSpawn(mob.getType(), event.getLevel(), mob.blockPosition())) return;
        var level = event.getLevel().getLevel();
        var pos = mob.blockPosition();
        var layout = layout(level);
        var site = layout.spawningAt(pos.getX(), pos.getY(), pos.getZ());
        var kind = layout.rules().kind(site.kind());
        var random = mob.getRandom();
        boolean leader = random.nextDouble() < layout.rules().number("leader_chance");
        var region = WildernessRules.bundled().region(layout.rules().region).orElseThrow();
        var range = kind.faction().equals("bandit") ? region.rogue() : region.beast();
        var realm = leader ? region.encounterMax() : range.sample(level.getSeed(), site.id(), random.nextLong());
        if (mob instanceof BeastEntity beast) {
            beast.assignWildernessBirth(new BeastBirth(realm, layout.rules().region, pos.getX(), pos.getY(), pos.getZ(), true));
        } else {
            StatsRuntime.applyRealm(mob, realm.realmId(), realm.stage());
            mob.getPersistentData().putBoolean("yuanxian_roster_natural", true);
        }
        mob.setHealth(mob.getMaxHealth());
        var tag = new CompoundTag();
        tag.putString("site", site.id());
        tag.putBoolean("leader", leader);
        tag.putBoolean("guard", leader || random.nextDouble() < kind.guardChance());
        mob.getPersistentData().put(TAG, tag);
        // A custom name would prevent ordinary distance despawn. The leader's realm still applies.
    }

    @SubscribeEvent public static void joined(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Mob mob)) return;
        var context = member(mob);
        if (context == null) return;
        var scoreboard = level.getScoreboard();
        String team = "yxhab_" + Integer.toHexString(context.site().id().hashCode());
        var group = scoreboard.getPlayerTeam(team);
        if (group == null) group = scoreboard.addPlayerTeam(team);
        scoreboard.addPlayerToTeam(mob.getScoreboardName(), group);
        if (!INSTALLED.add(mob)) return;
        mob.goalSelector.addGoal(0, new HabitatGoal(mob));
        mob.targetSelector.addGoal(0, new NearestAttackableTargetGoal<>(mob, Mob.class,
                context.rules().integer("conflict_scan_ticks"), true, false, candidate -> {
            if (!(candidate instanceof Mob other)) return false;
            var rival = member(other);
            int radius = context.rules().integer("conflict_radius");
            return rival != null && !context.kind().faction().equals(rival.kind().faction())
                    && mob.distanceToSqr(other) <= radius * radius;
        }));
    }

    @SubscribeEvent public static void left(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Mob mob) || !tagged(mob)) return;
        var team = level.getScoreboard().getPlayersTeam(mob.getScoreboardName());
        if (team != null && team.getName().startsWith("yxhab_")) level.getScoreboard().removePlayerFromTeam(mob.getScoreboardName(), team);
    }

    @SubscribeEvent public static void hurt(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !(event.getSource().getEntity() instanceof LivingEntity target)) return;
        var c = member(mob);
        if (c == null || mob == target || mob.isAlliedTo(target)) return;
        long now = mob.level().getGameTime();
        var tag = mob.getPersistentData();
        if (tag.contains(ALARM) && now - tag.getLong(ALARM) < c.rules().integer("alarm_interval_ticks")) return;
        tag.putLong(ALARM, now);
        int radius = c.rules().integer("alarm_radius");
        for (Mob ally : mob.level().getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(radius),
                other -> other != mob && mob.isAlliedTo(other) && other.distanceToSqr(mob) <= radius * radius)) {
            if (ally.getHealth() >= ally.getMaxHealth() * c.rules().number("retreat_health_fraction")) ally.setTarget(target);
        }
        if (c.kind().id().equals("wolf_den")) mob.level().playSound(null, mob.blockPosition(), SoundEvents.WOLF_HOWL,
                SoundSource.HOSTILE, (float)c.rules().number("howl_volume"), (float)c.rules().number("howl_pitch"));
    }

    static BlockPos ground(ServerLevel level, int x, int z, Mob mob) {
        if (level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null || !level.areEntitiesLoaded(ChunkPos.asLong(x >> 4, z >> 4))) return null;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        var pos = new BlockPos(x, y, z);
        if (!level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                || !level.getFluidState(pos).isEmpty() || !level.getFluidState(pos.below()).isEmpty()) return null;
        var box = mob.getBoundingBox().move(x + .5 - mob.getX(), y - mob.getY(), z + .5 - mob.getZ());
        for (int cx = ((int)Math.floor(box.minX) - 1) >> 4; cx <= ((int)Math.floor(box.maxX) + 1) >> 4; cx++)
            for (int cz = ((int)Math.floor(box.minZ) - 1) >> 4; cz <= ((int)Math.floor(box.maxZ) + 1) >> 4; cz++)
                if (level.getChunkSource().getChunkNow(cx, cz) == null) return null;
        return level.getWorldBorder().isWithinBounds(box) && level.noCollision(mob, box) ? pos : null;
    }

    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { INSTALLED.clear(); SPAWNS.clear(); }

    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(ModCommands.adminRoot().then(Commands.literal("habitat").executes(c -> {
            var layout = layout(c.getSource().getServer().overworld());
            if (layout == null) { c.getSource().sendFailure(Component.literal("当前世界没有东荒生态规划。")); return 0; }
            var data = Map.of("region", layout.rules().region, "sites", layout.sites(),
                    "radius", layout.rules().integer("site_radius"), "shortfalls", layout.shortfalls());
            c.getSource().sendSuccess(() -> Component.literal("HABITAT " + new Gson().toJson(data)), false);
            return 1;
        })));
    }
}
