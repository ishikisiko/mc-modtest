package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.equipment.traits.InnateGearRules;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Natural root partition and normal block loot remain the owners of forestry work. */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class InnateTreeWork {
    private record Leaf(ServerPlayer player, BlockPos pos, long due, boolean protectedLeaf, Item seed, BlockPos root) { }
    private record Material(ItemStack type, List<ItemEntity> drops) { }
    private record MergeKey(ServerLevel level, BlockPos position) { }
    private static final Map<ServerLevel, List<Leaf>> LEAVES = new HashMap<>();
    private static final Map<MergeKey, List<ItemEntity>> MERGE = new HashMap<>();

    private InnateTreeWork() { }

    static List<BlockPos> chooseBranches(ServerPlayer player, ItemStack tool, BlockPos origin,
                                         WorkshopHarvestSearch.TreePlan tree) {
        if (!id(tool).equals("zhuji_baiqing_lingyun_axe") || !player.getOffhandItem().isEmpty()
                || tree.roots().isEmpty() || tree.roots().stream().anyMatch(r -> sameColumn(r, origin))
                || origin.getY() <= tree.roots().getFirst().getY()) return tree.logs();
        int limit = (int) rule(id(tool), 0).value();
        return tree.logs().stream().filter(p -> p.getY() >= origin.getY() && tree.roots().stream().noneMatch(r -> sameColumn(r, p)))
                .sorted(Comparator.<BlockPos>comparingDouble(origin::distSqr).thenComparingLong(BlockPos::asLong))
                .limit(limit).toList();
    }

    private static boolean sameColumn(BlockPos a, BlockPos b) { return a.getX() == b.getX() && a.getZ() == b.getZ(); }

    static void finish(ServerPlayer player, ItemStack tool, WorkshopHarvestSearch.TreePlan tree,
                       List<BlockPos> cut, int paid, boolean complete, List<ItemEntity> drops, BlockItem expectedSapling) {
        String kind = id(tool);
        if (tree == null || tree.roots().isEmpty() || !player.isAlive()) return;
        var root = tree.roots().getFirst();
        var level = player.serverLevel();
        int chopped = cut.size();
        if (kind.equals("jindan_jinwu_axe") || kind.equals("huashen_dari_axe")) {
            var budget = rule(kind, 1);
            int layers = Math.min(budget.layers(), chopped / (int) budget.value());
            int count = (int) rule(kind, 2).value() * layers;
            int radius = kind.equals("jindan_jinwu_axe") ? (int) rule(kind, 0).value() : 5;
            scheduleLeaves(player, root, radius, count, 2, false,
                    kind.equals("huashen_dari_axe") ? expectedSapling : null);
        }
        if (kind.equals("zhuji_baiqing_lingyun_axe") && hasSaplingNear(level, root)) {
            var rule = rule(kind, 1);
            scheduleLeaves(player, root, 2, (int) rule.value(), rule.duration(), true, null);
        }
        if (kind.equals("yuanying_qingdi_axe") && expectedSapling != null && level.getBlockState(root).isAir()) {
            drops.stream().filter(drop -> drop.isAlive() && drop.getItem().is(expectedSapling)).findFirst().ifPresent(drop -> {
                if (WorkshopToolWork.placeOne(player, root, drop.getItem())) {
                    WorkshopToolWork.consumeDrop(drop, 1);
                    BlockPos.betweenClosed(root.offset(-1,-1,-1),root.offset(1,1,1)).forEach(pos -> {
                        if (level.getBlockState(pos).getBlock() instanceof LeavesBlock leaf) level.scheduleTick(pos, leaf, 1);
                    });
                }
            });
        }
        if (kind.equals("huashen_taixu_axe")) {
            int groups = Math.min(rule(kind, 1).layers(), chopped / (int) rule(kind, 1).value());
            groups = Math.min(groups, (int) rule(kind, 2).value());
            stackAtRoots(player, root, drops, groups, 3);
            if (complete && tool == player.getMainHandItem()) refund(tool, Math.min(paid * 3 / 10, (int) rule(kind, 3).value()));
        } else if (kind.equals("jindan_zixiao_axe") && tree.roots().size() == 4) {
            var layers = cut.stream().collect(java.util.stream.Collectors.groupingBy(BlockPos::getY));
            if (layers.values().stream().anyMatch(positions -> positions.size() >= rule(kind, 1).value()) && paid * 3 / 10 >= 1)
                refund(tool, (int) rule(kind, 2).value());
            stackAtRoots(player, root, drops, 1, 2);
        } else if (kind.equals("huashen_dari_axe") || kind.equals("qi_moqing_axe") || kind.equals("zhuji_wuyao_yeque_axe")) {
            stackAtRoots(player, root, drops, 1, kind.equals("huashen_dari_axe") ? (int) rule(kind, 0).value() : 2);
        } else if (kind.equals("yuanying_xinghe_axe")) {
            int highCount = 0;
            for (var drop : drops) {
                if (!drop.isAlive() || drop.getY() - root.getY() <= rule(kind, 1).threshold()
                        || drop.getY() - root.getY() > rule(kind, 1).value()) continue;
                if (setAt(player, root, drop, 2)) highCount += drop.getItem().getCount();
            }
            if (complete && highCount >= rule(kind, 2).step() && paid * 3 / 10 >= 1)
                refund(tool, (int) rule(kind, 2).value());
        }
    }

    private static String id(ItemStack stack) { return InnateGearRules.id(stack).getPath(); }
    private static InnateGearRules.Trait rule(String item, int index) { return InnateGearRules.special(item, index); }

    private static boolean hasSaplingNear(ServerLevel level, BlockPos root) {
        for (var pos : BlockPos.betweenClosed(root.offset(-1,-1,-1), root.offset(1,1,1)))
            if (level.hasChunkAt(pos) && level.getBlockState(pos).is(BlockTags.SAPLINGS)) return true;
        return false;
    }

    private static void refund(ItemStack tool, int paid) {
        if (!tool.isEmpty() && paid > 0) tool.setDamageValue(Math.max(0, tool.getDamageValue() - paid));
    }

    private static void stackAtRoots(ServerPlayer player, BlockPos root, List<ItemEntity> drops, int slots, int radius) {
        if (slots < 1 || drops.isEmpty()) return;
        var layout = new ArrayList<BlockPos>();
        for (var pos : BlockPos.betweenClosed(root.offset(-radius, 0, -radius), root.offset(radius, 0, radius))) {
            if (pos.distSqr(root) <= radius*radius && WorkshopToolWork.accessible(player, pos)
                    && player.level().getBlockState(pos).isAir() && player.level().getBlockState(pos.below()).isFaceSturdy(player.level(),pos.below(),Direction.UP))
                layout.add(pos.immutable());
        }
        layout.sort(Comparator.<BlockPos>comparingDouble(root::distSqr).thenComparingLong(BlockPos::asLong));
        int usable = Math.min(slots, layout.size());
        if (usable == 0) return;
        int cursor = 0;
        for (var drop : drops) {
            if (!drop.isAlive() || drop.getItem().isEmpty()) continue;
            var to = layout.get(cursor++ % usable);
            if (!clear(player, drop.position(), to)) continue;
            var at = Vec3.atBottomCenterOf(to);
            drop.setPos(at.x, at.y+.1, at.z);
            drop.setDeltaMovement(Vec3.ZERO);
        }
    }

    private static boolean setAt(ServerPlayer player, BlockPos target, ItemEntity drop, int radius) {
        var to = InnateToolWork.ground(player, target, radius);
        if (to == null || !clear(player, drop.position(), to)) return false;
        var at = Vec3.atBottomCenterOf(to);
        drop.setPos(at.x, at.y+.1, at.z);
        drop.setDeltaMovement(Vec3.ZERO);
        return true;
    }

    private static boolean clear(ServerPlayer player, Vec3 from, BlockPos to) {
        return player.level().clip(new net.minecraft.world.level.ClipContext(from, Vec3.atBottomCenterOf(to).add(0,.15,0),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE,
                player)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    private static boolean withoutSupport(BlockState state) {
        return state.is(BlockTags.LEAVES) && state.hasProperty(LeavesBlock.DISTANCE) && state.getValue(LeavesBlock.DISTANCE) == 7
                && !state.getValue(LeavesBlock.PERSISTENT);
    }

    private static void scheduleLeaves(ServerPlayer player, BlockPos root, int radius, int max, int delay,
                                       boolean protect, BlockItem seed) {
        if (max == 0) return;
        var level = player.serverLevel();
        var pending = LEAVES.computeIfAbsent(level, ignored -> new ArrayList<>());
        for (var pos : BlockPos.betweenClosed(root.offset(-radius,-radius,-radius),root.offset(radius,radius,radius))) {
            if (max == 0 || pending.size() >= 256) break;
            if (!WorkshopToolWork.accessible(player, pos) || pos.distSqr(root) > radius*radius) continue;
            var state = level.getBlockState(pos);
            if (!state.is(BlockTags.LEAVES) || state.getValue(LeavesBlock.PERSISTENT)) continue;
            if (protect && !withoutSupport(state)) continue;
            pending.add(new Leaf(player, pos.immutable(), level.getGameTime()+delay, protect, seed, root));
            max--;
        }
    }

    public static boolean holdLeaf(ServerLevel level, BlockPos pos) {
        return LEAVES.getOrDefault(level, List.of()).stream().anyMatch(t -> t.protectedLeaf && t.pos.equals(pos)
                && t.due > level.getGameTime());
    }

    @SubscribeEvent
    public static void settleLeaves(ServerTickEvent.Post event) {
        for (var entry : LEAVES.entrySet()) {
            var level = entry.getKey();
            entry.getValue().removeIf(leaf -> {
                if (leaf.due > level.getGameTime()) return false;
                if (!leaf.player.isAlive() || leaf.player.level() != level || !WorkshopToolWork.accessible(leaf.player, leaf.pos)) return true;
                var state = level.getBlockState(leaf.pos);
                if (!withoutSupport(state)) return true;
                if (leaf.protectedLeaf) level.scheduleTick(leaf.pos, state.getBlock(), 1);
                else {
                    var drops = Block.getDrops(state, level, leaf.pos, null, leaf.player, ItemStack.EMPTY);
                    if (level.removeBlock(leaf.pos, false)) {
                        for (var drop : drops) {
                            if (leaf.seed != null && drop.is(leaf.seed) && WorkshopToolWork.placeOne(leaf.player, leaf.root, drop))
                                drop.shrink(1);
                            if (!drop.isEmpty()) SealToolDrops.popHarvest(leaf.player, leaf.player.getMainHandItem(), leaf.pos, drop);
                        }
                    }
                }
                return true;
            });
        }
        LEAVES.values().removeIf(List::isEmpty);
        MERGE.values().forEach(InnateTreeWork::merge);
        MERGE.clear();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void collect(BlockDropsEvent event) {
        if (event.isCanceled() || !(event.getBreaker() instanceof ServerPlayer player)
                || player.isCreative() || event.getDrops().isEmpty()) return;
        String id = id(event.getTool());
        if (!id.equals("forged_axe") && !id.equals("yuanying_jiuse_axe") && !id.equals("qi_chixia_axe")) return;
        if (id.equals("qi_chixia_axe") && event.getState().is(BlockTags.LOGS)) {
            int limit = (int) rule(id, 0).value();
            for (var drop : event.getDrops()) {
                if (limit == 0 || !drop.getItem().is(Items.DEAD_BUSH)) continue;
                int consumed = Math.min(limit, drop.getItem().getCount());
                drop.getItem().shrink(consumed);
                limit -= consumed;
                var output = new ItemEntity(event.getLevel(), drop.getX(),drop.getY(),drop.getZ(), new ItemStack(Items.STICK,consumed));
                output.setDefaultPickUpDelay();
                Block.popResource(event.getLevel(), event.getPos(), output.getItem());
            }
        } else {
            var pos = event.getPos();
            MERGE.computeIfAbsent(new MergeKey(event.getLevel(), pos.below().immutable()), ignored -> new ArrayList<>()).addAll(event.getDrops());
        }
    }

    private static void merge(List<ItemEntity> drops) {
        var kinds = new ArrayList<Material>();
        for (var entity : drops) {
            if (!entity.isAlive() || entity.getItem().isEmpty()) continue;
            var material = kinds.stream().filter(m -> ItemStack.isSameItemSameComponents(m.type, entity.getItem())).findFirst().orElse(null);
            if (material == null) kinds.add(new Material(entity.getItem().copyWithCount(1), new ArrayList<>(List.of(entity))));
            else material.drops.add(entity);
        }
        for (var material : kinds) {
            for (var receiver : material.drops) {
                if (!receiver.isAlive() || receiver.getItem().isEmpty()) continue;
                for (var donor : material.drops) {
                    if (receiver == donor || !donor.isAlive() || donor.getItem().isEmpty()) continue;
                    int increase = Math.min(receiver.getItem().getMaxStackSize() - receiver.getItem().getCount(), donor.getItem().getCount());
                    if (increase > 0) { receiver.getItem().grow(increase); WorkshopToolWork.consumeDrop(donor, increase); }
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void convert(UseItemOnBlockEvent event) {
        if (event.getUsePhase() != UseItemOnBlockEvent.UsePhase.ITEM_BEFORE_BLOCK
                || event.getHand() != InteractionHand.MAIN_HAND || !(event.getPlayer() instanceof ServerPlayer player)
                || !player.isShiftKeyDown() || player.isCreative() || !WorkshopToolWork.accessible(player,event.getPos())) return;
        var tool = player.getMainHandItem();
        if (!id(tool).equals("zhuji_yuheng_yizhuang_axe")) return;
        var level = player.serverLevel();
        var pos = event.getPos();
        var before = level.getBlockState(pos);
        if (!before.is(BlockTags.LOGS) || !before.hasProperty(BlockStateProperties.AXIS)) return;
        var name = BuiltInRegistries.BLOCK.getKey(before.getBlock());
        String key = name.getPath();
        if (!key.startsWith("stripped_") || !key.endsWith("_log")) return;
        String wood = key.substring("stripped_".length(), key.length()-"_log".length());
        var planks = ResourceLocation.fromNamespaceAndPath(name.getNamespace(), wood + "_planks");
        if (!BuiltInRegistries.ITEM.getKey(player.getOffhandItem().getItem()).equals(planks)) return;
        var next = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(name.getNamespace(),"stripped_"+wood+"_wood"));
        if (next == Blocks.AIR) return;
        var state = next.defaultBlockState().setValue(BlockStateProperties.AXIS,before.getValue(BlockStateProperties.AXIS));
        var snapshot = net.neoforged.neoforge.common.util.BlockSnapshot.create(level.dimension(),level,pos,3);
        if (!level.setBlock(pos,state,3)) return;
        if (net.neoforged.neoforge.event.EventHooks.onBlockPlace(player,snapshot,Direction.UP)) {
            level.setBlock(pos,before,3);
            return;
        }
        player.getOffhandItem().shrink(1);
        tool.hurtAndBreak(1,player,EquipmentSlot.MAINHAND);
        event.cancelWithResult(ItemInteractionResult.CONSUME);
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) { LEAVES.remove(event.getLevel()); }
}
