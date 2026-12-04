package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.block.SpiritCropBlock;
import com.example.yuanxian.equipment.traits.InnateGearRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Farming work uses the real crop block, drops, inventory and existing permission checks. */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class InnateCropWork {
    private record Progress(ItemStack tool, long until, int count, int paid, int saved) { }
    private static final Map<UUID, Progress> CULTIVATED = new HashMap<>();
    private record Plant(BlockPos pos, BlockState state, net.minecraft.server.level.ServerLevel level) { }
    private static final class Terraces {
        final List<Plant> crops = new ArrayList<>();
        long quiet;
        int works;
    }
    private static final Map<UUID, Terraces> TERRACES = new HashMap<>();
    private static final Map<UUID, List<ItemEntity>> CROP_DROPS = new HashMap<>();
    private static final Map<UUID, Progress> HARVESTED = new HashMap<>();

    private InnateCropWork() { }
    private static String kind(ItemStack tool) { return InnateGearRules.id(tool).getPath(); }
    private static InnateGearRules.Trait rule(String id, int index) { return InnateGearRules.special(id, index); }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void use(UseItemOnBlockEvent event) {
        if (event.getUsePhase() != UseItemOnBlockEvent.UsePhase.ITEM_BEFORE_BLOCK
                || event.getHand() != InteractionHand.MAIN_HAND || event.getFace() == null
                || !(event.getPlayer() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()
                || !player.getAbilities().mayBuild || event.getItemStack() != player.getMainHandItem()
                || !WorkshopToolWork.accessible(player, event.getPos())) return;
        var tool = event.getItemStack();
        var id = kind(tool);
        var pos = event.getPos();
        var state = player.level().getBlockState(pos);
        boolean handled = switch (id) {
            case "zhuji_baiqing_lingyun_hoe" -> player.isShiftKeyDown() && relocate(player, pos, state, event.getFace());
            case "jindan_jinwu_hoe" -> event.getFace() == Direction.UP && plantRow(player, tool, pos, id, (int) rule(id, 1).value());
            case "yuanying_xinghe_hoe" -> event.getFace() == Direction.UP && plantTerrace(player, tool, pos, id);
            case "huashen_dari_hoe" -> mature(state) && reapDari(player, tool, pos, state);
            case "yuanying_qingdi_hoe" -> mature(state) && reapQingdi(player, tool, pos, state);
            default -> false;
        };
        if (handled) event.cancelWithResult(ItemInteractionResult.CONSUME);
    }

    private static boolean relocate(ServerPlayer player, BlockPos origin, BlockState crop, Direction face) {
        if (!(crop.getBlock() instanceof SpiritCropBlock plant) || plant.isMaxAge(crop)) return false;
        var level = player.serverLevel();
        var target = origin.relative(face.getAxis().isHorizontal() ? face : player.getDirection());
        if (!WorkshopToolWork.accessible(player, target) || !level.getBlockState(target).isAir() || !crop.canSurvive(level, target)) return false;
        var snapshot = net.neoforged.neoforge.common.util.BlockSnapshot.create(level.dimension(), level, target, 3);
        if (level.getBlockState(origin) != crop || !level.getBlockState(target).isAir() || !level.setBlock(target, crop, 3)) return false;
        if (net.neoforged.neoforge.event.EventHooks.onBlockPlace(player, snapshot, Direction.UP) || !level.removeBlock(origin, false)) {
            level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
            return false;
        }
        return true;
    }

    private static boolean plantRow(ServerPlayer player, ItemStack tool, BlockPos soil, String id, int limit) {
        if (!(player.getOffhandItem().getItem() instanceof net.minecraft.world.item.BlockItem block)
                || !(block.getBlock() instanceof SpiritCropBlock crop)) return false;
        if (id.equals("jindan_jinwu_hoe") && !net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(player.getOffhandItem().getItem()).getPath().equals("red_furnace_vine")) return false;
        int planted = 0;
        for (int i = 0; i < limit; i++) {
            var at = soil.relative(player.getDirection(), i).above();
            var seed = player.getOffhandItem();
            if (tool.isEmpty() || seed.isEmpty() || !crop.defaultBlockState().canSurvive(player.level(), at)
                    || !WorkshopToolWork.placeOne(player, at, seed)) break;
            seed.shrink(1);
            tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            planted++;
        }
        return planted > 0;
    }

    private static boolean plantTerrace(ServerPlayer player, ItemStack tool, BlockPos soil, String id) {
        int step = (int) rule(id, 1).step();
        var mark = CULTIVATED.get(player.getUUID());
        int count = mark == null || mark.tool != tool || mark.until <= player.level().getGameTime() ? 0 : mark.count;
        int coverage = Math.min(rule(id, 1).layers(), count / Math.max(step, 1));
        if (coverage <= 0) return false;
        var seed = player.getOffhandItem();
        if (!(seed.getItem() instanceof net.minecraft.world.item.BlockItem block)
                || !(block.getBlock() instanceof SpiritCropBlock crop)) return false;
        int planted = 0;
        for (int i = 0; i <= coverage; i++) {
            var at = soil.relative(player.getDirection(), i).above();
            if (tool.isEmpty() || seed.isEmpty()) break;
            BlockPos selected = null;
            for (var position : List.of(at, at.above(), at.below())) {
                if (WorkshopToolWork.accessible(player, position) && player.level().getBlockState(position).isAir()
                        && crop.defaultBlockState().canSurvive(player.level(), position)) { selected = position; break; }
            }
            if (selected == null || !WorkshopToolWork.placeOne(player, selected, seed)) break;
            seed.shrink(1);
            tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            planted++;
        }
        if (planted >= 2) CULTIVATED.put(player.getUUID(), new Progress(tool, mark.until, mark.count - (planted - 1)*step, mark.paid, mark.saved));
        return planted > 0;
    }

    private static boolean reapDari(ServerPlayer player, ItemStack tool, BlockPos pos, BlockState state) {
        var kind = kind(tool);
        var drops = new ArrayList<ItemEntity>();
        var replant = new ArrayList<BlockPos>();
        var original = tool.copy();
        int limit = (int) rule(kind, 0).value();
        for (int at = 0; at < limit && !tool.isEmpty(); at++) {
            var candidate = pos.relative(player.getDirection(), at);
            var block = player.level().getBlockState(candidate);
            if (!block.is(state.getBlock()) || !mature(block)) break;
            var result = WorkshopToolWork.breakWithDrops(player, candidate, block);
            if (!result.broken()) break;
            if (block.getDestroySpeed(player.level(), candidate) == 0 && !tool.isEmpty())
                tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            drops.addAll(result.drops());
            replant.add(candidate);
        }
        if (replant.isEmpty()) return false;
        int seedCount = Math.min(rule(kind, 2).layers(), replant.size() / (int) rule(kind, 2).value());
        plantFromDrops(player, state, drops, replant, seedCount);
        SealToolDrops.routeHarvest(player, original, pos, drops);
        return true;
    }

    private static boolean reapQingdi(ServerPlayer player, ItemStack tool, BlockPos pos, BlockState state) {
        var original = tool.copy();
        var result = WorkshopToolWork.breakWithDrops(player, pos, state);
        if (!result.broken()) return false;
        if (state.getDestroySpeed(player.level(), pos) == 0 && !tool.isEmpty())
            tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        var sites = Direction.Plane.HORIZONTAL.stream().map(pos::relative).toList();
        plantFromDrops(player, state, result.drops(), sites, (int) rule(kind(original), 1).value());
        SealToolDrops.routeHarvest(player, original, pos, result.drops());
        return true;
    }

    private static void plantFromDrops(ServerPlayer player, BlockState state, List<ItemEntity> drops, List<BlockPos> sites, int quota) {
        for (var site : sites) {
            if (quota == 0) return;
            var seed = drops.stream().filter(e -> !e.isRemoved() && e.getItem().is(state.getBlock().asItem())).findFirst().orElse(null);
            if (seed != null && WorkshopToolWork.placeOne(player, site, seed.getItem())) {
                WorkshopToolWork.consumeDrop(seed, 1);
                quota--;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void trampling(BlockEvent.FarmlandTrampleEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !kind(player.getMainHandItem()).equals("huashen_xuanji_hoe")
                || !WorkshopToolWork.accessible(player, event.getPos()) || !(event.getLevel().getBlockState(event.getPos().above()).getBlock() instanceof CropBlock crop)) return;
        var state = event.getLevel().getBlockState(event.getPos().above());
        if (!crop.isMaxAge(state) && event.getFallDistance() < rule("huashen_xuanji_hoe", 0).value()) event.setCanceled(true);
    }

    static void tilled(ServerPlayer player, ItemStack tool, int previousDamage) {
        String id = kind(tool);
        if (!id.equals("zhuji_yuheng_yizhuang_hoe") && !id.equals("jindan_zixiao_hoe") && !id.equals("yuanying_xinghe_hoe")) return;
        var rule = rule(id, 1);
        long now = player.level().getGameTime();
        int duration = rule.ticks(100);
        int step = id.equals("jindan_zixiao_hoe") ? (int) rule.value() : (int) rule.step();
        if (step == 0) return;
        var state = CULTIVATED.get(player.getUUID());
        int paid = Math.max(0, tool.getDamageValue() - previousDamage);
        if (state == null || state.tool != tool || state.until <= now) state = new Progress(tool, now + duration, 0, 0, 0);
        int used = state.saved;
        int count = state.count;
        if (!id.equals("yuanying_xinghe_hoe") && count >= step && paid > 0 && (state.paid + paid)*3/10 > used) {
            tool.setDamageValue(tool.getDamageValue() - 1);
            used++;
            count -= step;
            count--; // This slot spends the previous batch of tilled ground.
        }
        CULTIVATED.put(player.getUUID(), new Progress(tool, now + duration, count + 1, state.paid + paid, used));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void harvested(BlockDropsEvent event) {
        if (event.isCanceled() || !(event.getBreaker() instanceof ServerPlayer player) || player.isCreative()
                || !mature(event.getState()) || event.getDrops().isEmpty()) return;
        var id = kind(event.getTool());
        if (id.equals("qi_moqing_hoe")) {
            var end = event.getPos().relative(player.getDirection());
            var reserve = player.getOffhandItem();
            if (mature(player.level().getBlockState(end)) || reserve.isEmpty() || reserve.getCount() >= reserve.getMaxStackSize()) return;
            for (var drop : event.getDrops()) {
                if (!drop.getItem().is(event.getState().getBlock().asItem()) || !ItemStack.isSameItemSameComponents(reserve, drop.getItem())) continue;
                reserve.grow((int) rule(id, 0).value());
                WorkshopToolWork.consumeDrop(drop, 1);
                break;
            }
            event.getDrops().removeIf(e -> e.getItem().isEmpty());
        } else if (id.equals("yuanying_jiuse_hoe")) {
            var work = player.getMainHandItem();
            var old = HARVESTED.get(player.getUUID());
            long now = player.level().getGameTime();
            if (old == null || old.tool != work || old.until <= now) {
                old = new Progress(work, now + 100, 0, 0, 0);
                CROP_DROPS.remove(player.getUUID());
            }
            var list = CROP_DROPS.computeIfAbsent(player.getUUID(), unused -> new ArrayList<>());
            list.removeIf(e -> e.isRemoved() || e.getItem().isEmpty());
            list.addAll(event.getDrops().stream().limit(Math.max(0,64-list.size())).toList());
            int count = old.count + 1;
            int used = old.saved;
            var scope = rule(id,1);
            if (count % (int) scope.value() == 0 && used < scope.layers()) {
                var dest = com.example.yuanxian.enchanting.SealTreasury.destination(player, event.getPos(), work);
                var crop = event.getState().getBlock().asItem();
                for (var drop : list) {
                    if (!drop.getItem().is(crop)) continue;
                    var remainder = com.example.yuanxian.enchanting.SealTreasury.insert(dest, drop.getItem().copy());
                    if (!remainder.isEmpty()) player.getInventory().add(remainder);
                    if (remainder.isEmpty()) drop.discard();
                    else drop.setItem(remainder);
                }
                event.getDrops().removeIf(e -> e.isRemoved() || e.getItem().isEmpty());
                used++;
            }
            HARVESTED.put(player.getUUID(), new Progress(work, now+100, count, 0, used));
        } else if (id.equals("zhuji_wuyao_yeque_hoe")) {
            var seed = event.getDrops().stream().filter(d -> d.getItem().is(event.getState().getBlock().asItem())).findFirst().orElse(null);
            if (seed != null && WorkshopToolWork.accessible(player, event.getPos().relative(player.getDirection().getOpposite()))) {
                Vec3 at = Vec3.atBottomCenterOf(event.getPos().relative(player.getDirection().getOpposite()));
                if (player.level().getBlockState(BlockPos.containing(at)).isAir()) seed.setPos(at.x, at.y+.1, at.z);
            }
        } else if (id.equals("huashen_xuanji_hoe")) {
            var current = player.getMainHandItem();
            var rule = rule(id, 1);
            var old = HARVESTED.get(player.getUUID());
            int count = old == null || old.tool != current || old.until <= player.level().getGameTime() ? 1 : old.count + 1;
            if (count <= rule.value() * rule.layers() && count % (int) rule.value() == 0) {
                for (var item : event.getDrops()) {
                    if (!item.getItem().is(event.getState().getBlock().asItem())) continue;
                    var piece = item.getItem().copyWithCount(1);
                    if (player.getInventory().add(piece) && piece.isEmpty()) WorkshopToolWork.consumeDrop(item, 1);
                    break;
                }
            }
            HARVESTED.put(player.getUUID(), new Progress(current, player.level().getGameTime()+rule.duration(), count, 0, 0));
        }
    }

    private static boolean mature(BlockState state) {
        return state.getBlock() instanceof SpiritCropBlock crop && crop.isMaxAge(state);
    }

    @SubscribeEvent
    public static void inspect(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isShiftKeyDown() || player.tickCount % 10 != 0) return;
        var kind = kind(player.getMainHandItem());
        var hit = player.pick(4, 0, false);
        if (!(hit instanceof net.minecraft.world.phys.BlockHitResult block) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return;
        var pos = block.getBlockPos();
        if (!WorkshopToolWork.accessible(player, pos)) return;
        var current = player.level().getBlockState(pos);
        if (kind.equals("zhuji_baiqing_lingyun_hoe") && current.getBlock() instanceof SpiritCropBlock crop && !crop.isMaxAge(current)) {
            player.displayClientMessage(Component.literal("生长阶段 " + (crop.getAge(current) + 1) + " / " + (crop.getMaxAge() + 1)), true);
        } else if (kind.equals("zhuji_yuheng_yizhuang_hoe") || kind.equals("huashen_dari_hoe")) {
            int limit = kind.equals("huashen_dari_hoe") ? 5 : 3;
            long plants = java.util.stream.IntStream.range(0, limit).mapToObj(i -> pos.relative(player.getDirection(), i))
                    .filter(p -> WorkshopToolWork.accessible(player, p)).map(player.level()::getBlockState).filter(InnateCropWork::mature).count();
            if (plants > 0) player.displayClientMessage(Component.literal("已成熟 " + plants + " 株"), true);
        } else if (kind.equals("zhuji_wuyao_yeque_hoe") && current.getBlock() instanceof SpiritCropBlock crop
                && !crop.isMaxAge(current) && player.level().getRawBrightness(pos, 0) < 12 && current.canSurvive(player.level(), pos)) {
            player.displayClientMessage(Component.literal("此处灵植满足生长条件"), true);
        } else if (kind.equals("jindan_zixiao_hoe") && current.is(Blocks.FARMLAND) && current.getValue(FarmBlock.MOISTURE) > 0) {
            var forward = pos.relative(player.getDirection());
            int free = 0;
            for (int i = 0; i < 4; i++) {
                var soil = forward.relative(player.getDirection(), i);
                if (!WorkshopToolWork.accessible(player, soil) || !player.level().getBlockState(soil.above()).isAir()) break;
                if (player.level().getBlockState(soil).is(Blocks.DIRT) || player.level().getBlockState(soil).is(Blocks.GRASS_BLOCK)) free++;
            }
            if (free > 0) player.displayClientMessage(Component.literal("前方可耕 " + free + " 格"), true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void newCrop(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)
                || !kind(player.getMainHandItem()).equals("huashen_taixu_hoe")
                || !(event.getPlacedBlock().getBlock() instanceof SpiritCropBlock)) return;
        var work = TERRACES.computeIfAbsent(player.getUUID(), ignored -> new Terraces());
        var pos = event.getPos().immutable();
        if (!work.crops.isEmpty() && (work.crops.getFirst().level != player.level()
                || work.crops.getFirst().pos.distSqr(pos) > 64)) {
            work.crops.clear();
            work.works = 0;
        }
        work.quiet = player.level().getGameTime();
        if (work.crops.size() < 12 && work.crops.stream().noneMatch(crop -> crop.pos.equals(pos)))
            work.crops.add(new Plant(pos, event.getPlacedBlock(), player.serverLevel()));
    }

    @SubscribeEvent
    public static void repairTerrace(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 5 != 0) return;
        var id = player.getUUID();
        var work = TERRACES.get(id);
        if (work == null) return;
        if (!kind(player.getMainHandItem()).equals("huashen_taixu_hoe") || !player.isAlive()) { TERRACES.remove(id); return; }
        var rule = rule("huashen_taixu_hoe",1);
        int cap = Math.min(rule.layers(), work.crops.size() / (int) rule.value());
        boolean terrace = work.crops.stream().mapToInt(k -> k.pos.getY()).distinct().count() > 1;
        boolean pending = false;
        if (terrace && work.works < cap) {
            for (var crop : work.crops) {
                if (work.works >= cap || crop.level != player.level() || !WorkshopToolWork.accessible(player, crop.pos)) continue;
                if (!crop.level.getBlockState(crop.pos).isAir() || !crop.state.canSurvive(crop.level,crop.pos)) continue;
                pending = true;
                for (var material : player.getInventory().items) {
                    if (!material.is(crop.state.getBlock().asItem()) || !WorkshopToolWork.placeOne(player,crop.pos,material)) continue;
                    material.shrink(1);
                    work.works++;
                    break;
                }
            }
        }
        if (pending) work.quiet = player.level().getGameTime();
        if (player.level().getGameTime() - work.quiet >= rule("huashen_taixu_hoe",3).value()) TERRACES.remove(id);
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        var id = event.getEntity().getUUID();
        CULTIVATED.remove(id);
        HARVESTED.remove(id);
        TERRACES.remove(id);
        CROP_DROPS.remove(id);
    }
}
