package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.equipment.traits.InnateGearRules;
import com.example.yuanxian.equipment.traits.InnateGearRules.Check;
import com.example.yuanxian.equipment.traits.InnateGearRules.Effect;
import com.example.yuanxian.equipment.traits.InnateGearRules.Signal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Moves existing drop entities and accounts for wear only on accepted work. */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class InnateToolWork {
    private static final int CONTINUITY_TICKS = 100;
    private static final Map<UUID, Batch> BATCHES = new HashMap<>();
    private static final Map<UUID, Freeze> FREEZE = new HashMap<>();
    private record Freeze(ItemStack held, int ticks, double remainder) { }
    private static final class Batch {
        final ItemStack held;
        final Level level;
        final HashSet<BlockPos> positions = new HashSet<>();
        final Map<String, Integer> progress = new HashMap<>();
        final Map<String, Integer> uses = new HashMap<>();
        final Map<String, Long> readyAt = new HashMap<>();
        int paid;
        int saved;
        long last;
        BlockPos lastPosition;
        Batch(ServerPlayer player, ItemStack held, BlockPos pos) {
            this.held = held; level = player.level(); lastPosition = pos.immutable(); last = level.getGameTime();
        }
    }

    private InnateToolWork() { }

    @SubscribeEvent
    public static void speed(PlayerEvent.BreakSpeed event) {
        var player = event.getEntity();
        var tool = player.getMainHandItem();
        if (!tool.isCorrectToolForDrops(event.getState())) return;
        var pos = event.getPosition().orElse(player.blockPosition());
        double speed = event.getNewSpeed();
        for (var rule : InnateGearRules.traits(tool)) {
            if (rule.signal() != Signal.MINE || !matches(rule.check(), player.level(), pos, event.getState())) continue;
            if (rule.effect() == Effect.MINING) {
                if (rule.check() != Check.ORE || exposed(player.level(), pos))
                    speed *= 1 + rule.value();
            } else if (rule.effect() == Effect.WATER_MINING && player.isEyeInFluid(FluidTags.WATER)) {
                double factor = player.getAttributeValue(Attributes.SUBMERGED_MINING_SPEED);
                if (factor > 0 && factor < 1) speed += (speed / factor - speed) * rule.value();
            }
        }
        event.setNewSpeed((float) speed);
    }

    private static boolean exposed(Level level, BlockPos pos) {
        for (var direction : Direction.values())
            if (level.hasChunkAt(pos.relative(direction)) && !level.getBlockState(pos.relative(direction)).isSolidRender(level, pos.relative(direction)))
                return true;
        return false;
    }

    /** Called by the item's ordinary mining entry after vanilla has actually charged wear. */
    static void paid(ItemStack tool, Level level, BlockState old, BlockPos pos,
                     net.minecraft.world.entity.LivingEntity miner, int before) {
        if (!(miner instanceof ServerPlayer player) || tool.isEmpty() || tool != player.getMainHandItem()
                || player.isCreative() || player.isSpectator() || !tool.isCorrectToolForDrops(old)) return;
        var traits = InnateGearRules.traits(tool);
        if (traits.stream().noneMatch(r -> r.signal() == Signal.HARVEST && r.effect() == Effect.DURABILITY)) return;
        if (!WorkshopToolWork.accessible(player, pos) || level.getBlockState(pos) == old) return;
        Batch batch = BATCHES.get(player.getUUID());
        long now = level.getGameTime();
        if (batch == null || batch.held != tool || batch.level != level || now - batch.last > CONTINUITY_TICKS
                || batch.lastPosition.distSqr(pos) > 64 || batch.positions.size() >= 512) {
            batch = new Batch(player, tool, pos);
            BATCHES.put(player.getUUID(), batch);
        }
        int paid = Math.max(0, tool.getDamageValue() - before);
        batch.paid += paid;
        batch.last = now;
        batch.lastPosition = pos.immutable();
        boolean fresh = batch.positions.add(pos.immutable())
                && !WorkshopHarvestLedger.get(player.serverLevel()).playerPlacedLog(pos);
        for (var rule : traits) {
            if (rule.signal() != Signal.HARVEST || rule.effect() != Effect.DURABILITY) continue;
            int progress = batch.progress.getOrDefault(rule.name(), 0);
            int used = batch.uses.getOrDefault(rule.name(), 0);
            if (progress >= rule.step() && used < rule.layers() && now >= batch.readyAt.getOrDefault(rule.name(), 0L)
                    && eligibleWear(old, rule.check())) {
                int budget = batch.paid * 3 / 10 - batch.saved;
                int offset = Math.min(Math.min(paid, (int) rule.value()), Math.max(0, budget));
                if (offset > 0) {
                    tool.setDamageValue(tool.getDamageValue() - offset);
                    batch.saved += offset;
                    paid -= offset;
                    progress -= (int) rule.step();
                    batch.uses.put(rule.name(), used + 1);
                    batch.readyAt.put(rule.name(), now + rule.cooldown());
                }
            }
            if (fresh && matches(rule.check(), level, pos, old)
                    && !(rule.check() == Check.ROCK && old.is(Tags.Blocks.ORES))) progress++;
            batch.progress.put(rule.name(), progress);
        }
    }

    private static boolean eligibleWear(BlockState state, Check check) {
        return state.is(Tags.Blocks.ORES) && check == Check.ROCK || check != Check.ROCK;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void drops(BlockDropsEvent event) {
        if (event.isCanceled() || !(event.getBreaker() instanceof ServerPlayer player)
                || player.isCreative() || player.isSpectator() || event.getDrops().isEmpty()) return;
        var pos = event.getPos();
        var state = event.getState();
        if (InnateGearRules.id(event.getTool()).getPath().equals("huashen_dari_pickaxe")
                && state.is(Tags.Blocks.ORES) && nearLava(event.getLevel(), pos)) {
            var safe = ground(player, pos, 3);
            if (safe != null) move(event.getDrops(), Vec3.atBottomCenterOf(safe).add(0, .08, 0));
        }
        for (var rule : InnateGearRules.traits(event.getTool())) {
            if (rule.signal() != Signal.HARVEST || !matches(rule.check(), event.getLevel(), pos, state)) continue;
            if (rule.effect() == Effect.WATER_DROP) {
                BlockPos surface = waterSurface(event.getLevel(), pos, (int) rule.value());
                if (surface != null) move(event.getDrops(), Vec3.atBottomCenterOf(surface).add(0, .08, 0));
            } else if (rule.effect() == Effect.SAFE_DROP) {
                if (rule.check() == Check.GUARD && sturdy(event.getLevel(), pos.below())) continue;
                var next = ground(player, pos, rule.value());
                if (next != null) move(event.getDrops(), Vec3.atBottomCenterOf(next).add(0, .08, 0));
            }
        }
    }

    private static boolean nearLava(Level level, BlockPos pos) {
        if (level.getFluidState(pos).is(FluidTags.LAVA)) return true;
        for (var face : Direction.values()) {
            var adjacent = pos.relative(face);
            if (level.hasChunkAt(adjacent) && level.getFluidState(adjacent).is(FluidTags.LAVA)) return true;
        }
        return false;
    }

    private static void move(List<ItemEntity> drops, Vec3 pos) {
        for (var entity : drops) {
            entity.setPos(pos.x, pos.y, pos.z);
            entity.setDeltaMovement(Vec3.ZERO);
        }
    }

    private static BlockPos waterSurface(Level level, BlockPos pos, int reach) {
        if (!level.getFluidState(pos).is(FluidTags.WATER) && !level.getFluidState(pos.below()).is(FluidTags.WATER)) return null;
        for (int i = 0; i <= reach; i++) {
            var at = pos.above(i);
            if (!level.hasChunkAt(at) || !level.getBlockState(at).getCollisionShape(level, at).isEmpty()) return null;
            if (level.getFluidState(at).isEmpty()) return at;
            if (!level.getFluidState(at).is(FluidTags.WATER)) return null;
        }
        return null;
    }

    static BlockPos ground(ServerPlayer player, BlockPos pos, double reach) {
        var level = player.serverLevel();
        var positions = new ArrayList<BlockPos>();
        int bound = (int) Math.ceil(reach);
        BlockPos.betweenClosed(pos.offset(-bound, -bound, -bound), pos.offset(bound, bound, bound)).forEach(at -> {
            if (pos.distSqr(at) > reach * reach || !WorkshopToolWork.accessible(player, at)
                    || !level.getBlockState(at).getCollisionShape(level, at).isEmpty()
                    || !level.getFluidState(at).isEmpty() || !sturdy(level, at.below())) return;
            var ray = level.clip(new ClipContext(Vec3.atCenterOf(pos), Vec3.atBottomCenterOf(at).add(0, .18, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (ray.getType() == HitResult.Type.MISS) positions.add(at.immutable());
        });
        return positions.stream().min(Comparator.<BlockPos>comparingDouble(pos::distSqr)
                .thenComparingDouble(at -> player.distanceToSqr(Vec3.atCenterOf(at))).thenComparingLong(BlockPos::asLong)).orElse(null);
    }

    private static boolean sturdy(Level level, BlockPos pos) {
        return level.hasChunkAt(pos) && level.getBlockState(pos).isFaceSturdy(level, pos, Direction.UP)
                && level.getFluidState(pos).isEmpty();
    }

    private static boolean matches(Check check, Level level, BlockPos pos, BlockState old) {
        return switch (check) {
            case ANY, GUARD -> true;
            case ROCK -> old.is(BlockTags.MINEABLE_WITH_PICKAXE);
            case ORE -> old.is(Tags.Blocks.ORES);
            case WOOD -> old.is(BlockTags.LOGS);
            case WET -> level.isRainingAt(pos.above()) || level.getFluidState(pos).is(FluidTags.WATER)
                    || level.getFluidState(pos.below()).is(FluidTags.WATER);
            case SOIL -> old.is(BlockTags.MINEABLE_WITH_SHOVEL) && !old.hasBlockEntity();
            case TRAIL -> level.getBlockState(pos.below()).is(Blocks.DIRT_PATH)
                    || Direction.Plane.HORIZONTAL.stream()
                            .anyMatch(d -> level.getBlockState(pos.relative(d)).is(Blocks.DIRT_PATH));
            case SNOW -> old.is(BlockTags.SNOW) || old.is(BlockTags.ICE) || level.getBlockState(pos.below()).is(BlockTags.ICE);
            case FIRE_EDGE -> level.getFluidState(pos).is(FluidTags.LAVA) || level.getFluidState(pos.below()).is(FluidTags.LAVA);
            default -> false;
        };
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var held = player.getMainHandItem();
        var id = player.getUUID();
        var batch = BATCHES.get(id);
        if (batch != null && (batch.held != held || batch.level != player.level() || player.level().getGameTime() - batch.last > CONTINUITY_TICKS))
            BATCHES.remove(id);
        var traits = InnateGearRules.traits(held);
        double freezeRecovery = traits.stream().filter(t -> t.effect() == Effect.FREEZE
                && matches(t.check(), player.level(), player.blockPosition(), player.getBlockStateOn())).mapToDouble(InnateGearRules.Trait::value).sum();
        if (freezeRecovery <= 0) {
            FREEZE.remove(id);
            return;
        }
        int current = player.getTicksFrozen();
        var old = FREEZE.get(id);
        double reduction = old == null || old.held != held ? 0 : old.remainder + Math.max(0, current - old.ticks) * freezeRecovery;
        int recovered = Math.min(current, (int) reduction);
        if (recovered > 0) player.setTicksFrozen(current - recovered);
        FREEZE.put(id, new Freeze(held, current - recovered, reduction - recovered));
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        BATCHES.remove(event.getEntity().getUUID());
        FREEZE.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent public static void stopping(ServerStoppingEvent event) {
        BATCHES.clear();
        FREEZE.clear();
    }
}
