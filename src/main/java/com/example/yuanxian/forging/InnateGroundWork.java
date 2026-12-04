package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.enchanting.SealTreasury;
import com.example.yuanxian.equipment.traits.InnateGearRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class InnateGroundWork {
    private static final int WORK_TICKS = 200;
    private static final Map<UUID, Work> WORK = new HashMap<>();
    private record ColdDrop(ItemEntity entity, long until) { }
    private static final List<ColdDrop> COLD = new ArrayList<>();
    private static final Map<UUID, List<BlockPos>> ROUTES = new HashMap<>();
    private static final class Work {
        final ItemStack tool;
        final ServerLevel level;
        final BlockPos origin;
        final List<ItemStack> held = new ArrayList<>();
        final List<ItemEntity> stacks = new ArrayList<>();
        final Map<BlockPos, Long> channel = new HashMap<>();
        final HashSet<BlockPos> counted = new HashSet<>();
        long until;
        int worked, originalWear, discountedWear, credits, filled;
        Work(ServerPlayer player, BlockPos pos) {
            tool = player.getMainHandItem();
            level = player.serverLevel();
            origin = pos.immutable();
        }
    }
    private InnateGroundWork() { }
    private static String path(ItemStack stack) { return InnateGearRules.id(stack).getPath(); }
    private static InnateGearRules.Trait rule(String name, int i) { return InnateGearRules.special(name, i); }
    private static boolean scope(String name) {
        return name.endsWith("_shovel") || name.equals("yuanying_jiuse_pickaxe")
                || name.equals("huashen_xuanji_pickaxe") || name.equals("huashen_xuanji_axe");
    }
    private static Work work(ServerPlayer player, BlockPos pos) {
        var key = player.getUUID();
        var existing = WORK.get(key);
        if (existing == null || existing.tool != player.getMainHandItem() || existing.level != player.serverLevel()
                || existing.until <= player.level().getGameTime() || existing.origin.distSqr(pos) > 256) {
            if (existing != null) finish(player, existing);
            existing = new Work(player, pos);
            WORK.put(key, existing);
        }
        existing.until = player.level().getGameTime() + WORK_TICKS;
        return existing;
    }
    static void cut(ServerPlayer player, ItemStack tool, BlockPos pos, BlockState state, int before) {
        String kind = path(tool);
        if (!scope(kind) || tool.isEmpty() || !WorkshopToolWork.accessible(player, pos) || player.level().getBlockState(pos) == state) return;
        var work = work(player, pos);
        int paid = Math.max(0, tool.getDamageValue() - before);
        work.originalWear += paid;
        if (!work.counted.add(pos.immutable())) return;
        if (kind.equals("jindan_jinwu_shovel") && state.is(BlockTags.SAND)) {
            var layer = rule(kind, 0);
            if (++work.worked >= layer.value() * layer.layers()) {
                work.worked = 0;
                work.credits++;
            } else if (work.credits > 0 && reduce(work, 1, paid) > 0) work.credits--;
        } else if (kind.equals("jindan_zixiao_shovel") && state.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
            if (work.credits > 0 && reduce(work, 1, paid) > 0) work.credits--;
            if (waterNeighbours(work.level,pos) == 2 && work.channel.size() < 16)
                work.channel.put(pos.immutable(), work.level.getGameTime() + 30);
        } else if (kind.equals("huashen_dari_shovel") && state.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
            var step = rule(kind, 0);
            if (++work.worked >= step.value() * step.layers()) { work.worked = 0; work.credits++; }
        } else if (kind.equals("huashen_xuanji_pickaxe") && state.is(BlockTags.MINEABLE_WITH_PICKAXE)
                && !state.hasBlockEntity() && !state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) {
            var r = rule(kind, 2);
            if (++work.worked % (int) r.value() == 0) work.credits = Math.min(r.layers(), work.credits + 1);
        }
    }

    static void shape(ServerPlayer player, BlockPos pos, BlockState before, BlockState after) {
        String kind = path(player.getMainHandItem());
        if (before == after || !after.is(Blocks.DIRT_PATH)) return;
        if (!kind.equals("yuanying_xinghe_shovel") && !kind.equals("zhuji_baiqing_lingyun_shovel")) return;
        var marks = ROUTES.computeIfAbsent(player.getUUID(), ignored -> new ArrayList<>());
        int limit = kind.equals("yuanying_xinghe_shovel") ? (int) rule(kind, 0).value() : 1;
        if (marks.size() == limit) marks.removeFirst();
        marks.add(pos.immutable());
        work(player, pos);
    }

    public static double routeSpeed(net.minecraft.world.entity.LivingEntity actor) {
        if (!(actor instanceof ServerPlayer player) || !path(player.getMainHandItem()).equals("zhuji_baiqing_lingyun_shovel")) return 0;
        var work = WORK.get(player.getUUID());
        return work != null && work.level == player.level() && work.until > player.level().getGameTime()
                && ROUTES.getOrDefault(player.getUUID(), List.of()).contains(player.blockPosition().below())
                && player.getBlockStateOn().is(Blocks.DIRT_PATH) ? rule("zhuji_baiqing_lingyun_shovel", 0).value() : 0;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var state = event.getPlacedBlock();
        if (state.is(BlockTags.MINEABLE_WITH_SHOVEL) || state.is(BlockTags.MINEABLE_WITH_AXE) || state.is(BlockTags.MINEABLE_WITH_PICKAXE))
            WorkshopHarvestLedger.get(player.serverLevel()).markPlacedWork(event.getPos(), player.getUUID());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void drops(BlockDropsEvent event) {
        if (event.isCanceled() || !(event.getBreaker() instanceof ServerPlayer player) || player.isCreative() || event.getDrops().isEmpty()) return;
        String kind = path(event.getTool());
        var origin = event.getPos();
        var state = event.getState();
        var ledger = WorkshopHarvestLedger.get(event.getLevel());
        boolean recovered = ledger.playerPlacedWork(origin, player.getUUID());
        ledger.forgetPlacedWork(origin);
        if (!scope(kind) || !ItemStack.isSameItem(event.getTool(), player.getMainHandItem())) return;
        var work = work(player, origin);
        switch (kind) {
            case "zhuji_baiqing_lingyun_shovel" -> {
                if (state.is(BlockTags.MINEABLE_WITH_SHOVEL) && ++work.worked > rule(kind, 1).value()) {
                    if (collect(player, origin, event.getDrops(), 3)) work.worked = 0;
                }
            }
            case "yuanying_xinghe_shovel" -> {
                if (!ROUTES.getOrDefault(player.getUUID(), List.of()).isEmpty()) reserve(work, event, 12);
            }
            case "huashen_taixu_shovel" -> reserve(work, event, (int) rule(kind, 0).value());
            case "huashen_dari_shovel" -> {
                recordStacks(work, event.getDrops());
                if (work.credits > 0) {
                    work.credits--;
                    var dest = SealTreasury.destination(player, origin, work.tool);
                    int accepted = 0;
                    for (var entity : work.stacks) {
                        if (!entity.isAlive() || entity.getItem().isEmpty()) continue;
                        var item = entity.getItem();
                        var left = SealTreasury.insert(dest, item.copy());
                        accepted += item.getCount() - left.getCount();
                        entity.setItem(left);
                    }
                    event.getDrops().removeIf(e -> e.getItem().isEmpty());
                    if (accepted > 0) reduce(work, (int) rule(kind, 2).value(), work.tool.getDamageValue());
                    work.stacks.clear();
                }
            }
            case "jindan_jinwu_shovel" -> {
                recordStacks(work, event.getDrops());
                if (work.credits > 0 && work.worked == 0) collect(player, origin, work.stacks, 2);
            }
            case "jindan_taiyin_shovel" -> {
                if (!state.is(BlockTags.SNOW) && !state.is(BlockTags.ICE)) break;
                for (var drop : event.getDrops()) if (COLD.size() < 512)
                    COLD.add(new ColdDrop(drop, work.level.getGameTime()+rule(kind, 1).duration()));
                recordStacks(work, event.getDrops());
                if (++work.worked >= rule(kind, 2).value() && collect(player, origin, work.stacks, 2)) {
                    work.worked = 0;
                    work.stacks.clear();
                }
            }
            case "yuanying_jiuse_shovel", "yuanying_jiuse_pickaxe", "huashen_xuanji_axe", "huashen_xuanji_pickaxe" -> {
                if (!recovered || state.hasBlockEntity()) break;
                int phase = kind.startsWith("huashen") ? 2 : 1;
                var bill = rule(kind, phase);
                if (++work.worked % (int) bill.value() == 0) work.credits = Math.min(bill.layers(), work.credits + 1);
                int radius = kind.equals("yuanying_jiuse_shovel") ? (int) rule(kind, 2).value() : 2;
                if (work.credits > 0 && collect(player, origin, event.getDrops(), radius)) {
                    work.credits--;
                    if (kind.startsWith("huashen")) reduce(work, 1, work.tool.getDamageValue());
                }
            }
            case "yuanying_qingdi_shovel" -> {
                if (!state.is(Blocks.ROOTED_DIRT)) break;
                var hanging = origin.below();
                if (WorkshopToolWork.accessible(player, hanging) && work.level.getBlockState(hanging).is(Blocks.HANGING_ROOTS))
                    player.gameMode.destroyBlock(hanging);
            }
            default -> { }
        }
    }

    private static int reduce(Work work, int wanted, int thisBill) {
        if (work.tool.isEmpty()) return 0;
        int actual = Math.min(Math.min(wanted, thisBill), Math.max(0, work.originalWear*3/10-work.discountedWear));
        if (actual > 0) {
            work.tool.setDamageValue(Math.max(0, work.tool.getDamageValue()-actual));
            work.discountedWear += actual;
        }
        return actual;
    }

    private static void recordStacks(Work work, List<ItemEntity> drops) {
        work.stacks.removeIf(e -> e.isRemoved() || e.getItem().isEmpty());
        int cap = 64 - work.stacks.size();
        if (cap > 0) work.stacks.addAll(drops.stream().limit(cap).toList());
    }

    private static boolean collect(ServerPlayer player, BlockPos pos, List<ItemEntity> drops, int radius) {
        var landing = InnateToolWork.ground(player, pos, radius);
        if (landing == null) return false;
        var at = Vec3.atBottomCenterOf(landing);
        for (var item : drops) if (!item.isRemoved() && !item.getItem().isEmpty()) {
            item.setPos(at.x,at.y+.1,at.z);
            item.setDeltaMovement(Vec3.ZERO);
        }
        return true;
    }

    private static void reserve(Work work, BlockDropsEvent event, int limit) {
        int occupied = work.held.stream().mapToInt(ItemStack::getCount).sum();
        var iterator = event.getDrops().iterator();
        while (iterator.hasNext() && occupied < limit) {
            var entity = iterator.next();
            var stack = entity.getItem();
            if (!(stack.getItem() instanceof BlockItem block) || !block.getBlock().defaultBlockState().is(BlockTags.MINEABLE_WITH_SHOVEL)) continue;
            int taken = Math.min(limit-occupied, stack.getCount());
            work.held.add(stack.copyWithCount(taken));
            occupied += taken;
            stack.shrink(taken);
            if (stack.isEmpty()) iterator.remove();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void fill(UseItemOnBlockEvent event) {
        if (event.getUsePhase() != UseItemOnBlockEvent.UsePhase.ITEM_BEFORE_BLOCK
                || event.getHand() != InteractionHand.MAIN_HAND || event.getFace() == null
                || !(event.getPlayer() instanceof ServerPlayer player) || player.isCreative() || !player.isShiftKeyDown()
                || !WorkshopToolWork.accessible(player, event.getPos())) return;
        var item = player.getMainHandItem();
        String kind = path(item);
        var location = event.getPos();
        var level = player.serverLevel();
        boolean changed = false;
        if (kind.equals("zhuji_yuheng_yizhuang_shovel") && level.getBlockState(location).is(Blocks.GRAVEL)
                && player.getOffhandItem().is(Items.COBBLESTONE) && roadNeighbor(level, location)
                && !level.getBlockState(location.above()).is(BlockTags.RAILS)) {
            var broken = WorkshopToolWork.breakWithDrops(player, location, level.getBlockState(location));
            if (broken.broken()) {
                changed = true;
                if (WorkshopToolWork.placeOne(player, location, player.getOffhandItem())) {
                    player.getOffhandItem().shrink(1);
                    item.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
                }
            }
        } else if (kind.equals("huashen_taixu_shovel") && event.getFace() == Direction.UP) {
            var work = WORK.get(player.getUUID());
            var hole = location.above();
            if (work != null && work.tool == item && work.level == level && hole.distSqr(work.origin) <= 16
                    && waterNeighbours(level,hole) == 0 && work.filled < rule(kind, 1).value()) {
                for (var material : work.held) {
                    if (material.isEmpty() || !WorkshopToolWork.placeOne(player, hole, material)) continue;
                    material.shrink(1);
                    work.filled++;
                    changed = true;
                    break;
                }
            }
        } else if (kind.equals("huashen_xuanji_shovel") && event.getFace() != Direction.UP) {
            var target = location.relative(event.getFace());
            var material = player.getOffhandItem();
            if (waterNeighbours(level,target) > 0 && material.is(Items.COBBLESTONE)
                    && WorkshopToolWork.placeOne(player,target,material)) {
                material.shrink(1);
                var work = work(player,target);
                var terms = rule(kind,2);
                if (++work.worked >= terms.value()*terms.layers()) { work.credits++; work.worked = 0; }
                int wear = 1;
                work.originalWear += wear;
                if (work.credits > 0 && work.originalWear * 3 / 10 > work.discountedWear) {
                    work.credits--; work.discountedWear++; wear--;
                }
                if (wear > 0) item.hurtAndBreak(wear,player,EquipmentSlot.MAINHAND);
                changed = true;
            }
        }
        if (changed) event.cancelWithResult(ItemInteractionResult.CONSUME);
    }

    private static boolean roadNeighbor(ServerLevel level, BlockPos pos) {
        return Direction.Plane.HORIZONTAL.stream().map(pos::relative).anyMatch(p -> level.hasChunkAt(p)
                && (level.getBlockState(p).is(Blocks.DIRT_PATH) || level.getBlockState(p.above()).is(BlockTags.RAILS)));
    }
    private static int waterNeighbours(ServerLevel level, BlockPos pos) {
        return (int) Direction.Plane.HORIZONTAL.stream().map(pos::relative).filter(p -> level.hasChunkAt(p)
                && level.getFluidState(p).is(FluidTags.WATER)).count();
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var id = player.getUUID();
        var held = player.getMainHandItem();
        var work = WORK.get(id);
        if (work != null && (work.tool != held || work.level != player.level() || work.until <= player.level().getGameTime())) {
            close(player);
            work = null;
        }
        if (work != null && !work.channel.isEmpty()) {
            var check = work.channel.entrySet().iterator();
            while (check.hasNext()) {
                var entry = check.next();
                if (work.level.getFluidState(entry.getKey()).is(FluidTags.WATER) && waterNeighbours(work.level,entry.getKey()) >= 2) {
                    work.credits = Math.min(2,work.credits+1);check.remove();
                } else if (entry.getValue() <= work.level.getGameTime()) check.remove();
            }
        }
        String kind = path(held);
        if (kind.equals("jindan_taiyin_shovel") && player.onGround() && player.getBlockStateOn().is(BlockTags.ICE)) {
            double factor = 1 - rule(kind,0).value();
            player.setDeltaMovement(player.getDeltaMovement().multiply(factor,1,factor));
        }
        if (!player.isShiftKeyDown() || player.tickCount%10 != 0) return;
        if (!kind.equals("zhuji_yuheng_yizhuang_shovel") && !kind.equals("yuanying_jiuse_shovel")
                && !kind.equals("yuanying_jiuse_pickaxe") && !kind.equals("huashen_xuanji_shovel")
                && !kind.equals("yuanying_xinghe_shovel")) return;
        var target = player.pick(4,0,false);
        if (!(target instanceof net.minecraft.world.phys.BlockHitResult hit)
                || target.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK || !WorkshopToolWork.accessible(player,hit.getBlockPos())) return;
        var state = player.level().getBlockState(hit.getBlockPos());
        if (kind.equals("yuanying_xinghe_shovel")) {
            int count = ROUTES.getOrDefault(id,List.of()).size();
            if (count > 0) player.displayClientMessage(Component.literal("本段已铺 " + count + " 格"),true);
        } else if (kind.startsWith("yuanying_jiuse")) {
            if (WorkshopHarvestLedger.get(player.serverLevel()).playerPlacedWork(hit.getBlockPos(),id) && !state.hasBlockEntity())
                player.displayClientMessage(Component.literal("可回收 ").append(state.getBlock().getName()),true);
        } else if (kind.equals("huashen_xuanji_shovel")) {
            if (waterNeighbours(player.serverLevel(),hit.getBlockPos()) > 0)
                player.displayClientMessage(Component.literal("护边材料 ").append(Items.COBBLESTONE.getDescription()),true);
        } else if (roadNeighbor(player.serverLevel(), hit.getBlockPos())) {
            player.displayClientMessage(Component.literal("垫层 ").append(state.getBlock().getName()),true);
        }
    }

    private static void finish(ServerPlayer player, Work work) {
        for (var stack : work.held) {
            if (stack.isEmpty()) continue;
            if (player.isAlive()) player.getInventory().add(stack);
            if (!stack.isEmpty()) Block.popResource(work.level,work.origin,stack);
        }
        work.held.clear();
    }

    private static void close(ServerPlayer player) {
        var mark = WORK.remove(player.getUUID());
        if (mark != null) finish(player,mark);
        ROUTES.remove(player.getUUID());
    }
    @SubscribeEvent public static void serverTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        COLD.removeIf(d -> {
            if (!d.entity.isAlive() || d.entity.level().getGameTime() >= d.until) return true;
            d.entity.setDeltaMovement(d.entity.getDeltaMovement().multiply(0,1,0));
            return false;
        });
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) close(player);
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event) {
        for (var player : event.getServer().getPlayerList().getPlayers()) close(player);
        WORK.clear();
        ROUTES.clear();
        COLD.clear();
    }
}
