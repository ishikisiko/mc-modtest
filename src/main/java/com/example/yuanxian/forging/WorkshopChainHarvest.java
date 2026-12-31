package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.block.SpiritSoilBlock;
import com.example.yuanxian.enchanting.SealRune;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.orchard.NingyuanRootBlock;
import com.example.yuanxian.orchard.NingyuanSaplingBlock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid=YuanxianMod.MOD_ID)
public final class WorkshopChainHarvest {
    private static final Map<UUID,ArrayDeque<Harvest>> ACTIVE = new HashMap<>();
    private static final Set<UUID> BREAKING = new HashSet<>();
    private static final Map<ServerLevel,Set<BlockPos>> CHECK_REMOVED_LOGS = new HashMap<>();
    // 枝梢和板根露出截面的位置用六面带皮的木块，仍属于同一棵树。去皮木料不在此列。
    private static final Map<Block, Block> BRANCH_LOGS = Map.of(
            Blocks.OAK_WOOD, Blocks.OAK_LOG, Blocks.DARK_OAK_WOOD, Blocks.DARK_OAK_LOG,
            Blocks.SPRUCE_WOOD, Blocks.SPRUCE_LOG, Blocks.BIRCH_WOOD, Blocks.BIRCH_LOG,
            Blocks.CHERRY_WOOD, Blocks.CHERRY_LOG, Blocks.MANGROVE_WOOD, Blocks.MANGROVE_LOG,
            Blocks.ACACIA_WOOD, Blocks.ACACIA_LOG, Blocks.JUNGLE_WOOD, Blocks.JUNGLE_LOG);

    private record Target(BlockPos pos,BlockState state) {}
    private record Replant(BlockItem sapling,List<BlockPos> roots) {}
    private static final class Harvest {
        final ServerLevel level;
        final ItemStack tool;
        final ItemStack axeAtStart;
        final BlockPos origin;
        final BlockState initial;
        final int rank;
        final TagKey<Block> ore;
        final int interval;
        ArrayDeque<Target> logs;
        Replant replant;
        WorkshopHarvestSearch.TreePlan innateTree;
        final List<net.minecraft.world.entity.item.ItemEntity> innateDrops = new ArrayList<>();
        final List<BlockPos> chopped = new ArrayList<>();
        final Set<BlockPos> manualCuts = new HashSet<>();
        int innateWear;
        boolean complete = true;
        long nextTick;

        Harvest(ServerLevel level,ItemStack tool,BlockPos origin,BlockState initial,int rank,
                TagKey<Block> ore){
            this.level=level;
            this.tool=tool;
            this.axeAtStart=ore==null ? tool.copy() : ItemStack.EMPTY;
            this.origin=origin.immutable();
            this.initial=initial;
            this.rank=rank;
            this.ore=ore;
            chopped.add(origin.immutable());
            interval=ore==null ? Math.max(1,(int)Math.round(WorkshopChainConfig.axeInterval(rank)
                    *(1-SealRune.KUAIFA.fraction(tool)))) : 0;
            nextTick=level.getGameTime()+interval;
        }
    }

    private WorkshopChainHarvest() {}

    static void start(ItemStack tool,Level level,BlockState state,BlockPos pos,LivingEntity miner){
        if (!(level instanceof ServerLevel server) || !(miner instanceof ServerPlayer player)
                || !canHarvest(player,server,tool) || BREAKING.contains(player.getUUID())
                || !tool.isCorrectToolForDrops(state)) return;
        int rank=rank(tool);
        if (rank<0) return;

        TagKey<Block> ore=null;
        if (tool.getItem() instanceof WorkshopTools.Pickaxe){
            ore=oreFamily(state);
            if (ore==null || (pickaxeLimits(rank, tool).count()==1
                    && !WorkshopToolSpecialties.has(tool,ForgeMark.SEEK_VEIN))) return;
        } else if (!wood(state) || WorkshopHarvestLedger.get(server).playerPlacedLog(pos)) return;
        var jobs=ACTIVE.computeIfAbsent(player.getUUID(),id -> new ArrayDeque<>());
        if (ore == null) for (var job : jobs) {
            if (!includes(job, tool, pos)) continue;
            if (!pos.equals(job.origin)) job.manualCuts.add(pos.immutable());
            return;
        }
        jobs.addLast(new Harvest(server,tool,pos,state,rank,ore));
    }

    private static int rank(ItemStack tool){
        return WorkshopEquipment.craft(tool).flatMap(craft -> ForgingRules.get().recipe(craft.recipe()))
                .map(recipe -> WorkshopChainConfig.rank(recipe.qualityTier())).orElse(-1);
    }

    private static WorkshopChainConfig.PickaxeLimits pickaxeLimits(int rank, ItemStack tool) {
        var base = WorkshopChainConfig.pickaxe(rank);
        return new WorkshopChainConfig.PickaxeLimits(base.radius(), Math.min(512, base.count() + SealRune.TUOMAI.integer(tool)));
    }

    private static boolean includes(Harvest job,ItemStack tool,BlockPos pos){
        return job.tool==tool && (job.origin.equals(pos) || job.logs!=null
                && job.logs.stream().anyMatch(target -> target.pos().equals(pos)));
    }

    static boolean fellAndReplant(ServerPlayer player,BlockPos pos,BlockState state){
        var level=player.serverLevel();
        var tool=player.getMainHandItem();
        int rank=rank(tool);
        if (rank<0 || !wood(state) || !canHarvest(player,level,tool)
                || WorkshopHarvestLedger.get(level).playerPlacedLog(pos)) return false;
        var jobs=ACTIVE.get(player.getUUID());
        if (jobs!=null && jobs.stream().anyMatch(job -> includes(job,tool,pos))) return false;

        var job=new Harvest(level,tool,pos,state,rank,null);
        var plan=tree(job);
        var sapling=sapling(job,plan);
        if (sapling != null && sapling.getBlock() instanceof NingyuanSaplingBlock
                && !player.getInventory().contains(new ItemStack(sapling))) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("补种需要背包里的")
                    .append(sapling.getDescription()).append("。"), true);
            return true;
        }
        if (sapling==null || !destroy(player,job,pos,state)) return false;
        job.replant=new Replant(sapling,plan.roots());
        job.innateTree=plan;
        job.logs=targets(level,plan);
        if (job.logs.isEmpty()) finishTree(player,job);
        else ACTIVE.computeIfAbsent(player.getUUID(),id -> new ArrayDeque<>()).addLast(job);
        return true;
    }

    /** 矿种取自方块自带的 c:ores/<矿种> 标签，新矿写好标签就能连锁。 */
    private static TagKey<Block> oreFamily(BlockState state){
        if (state.is(ForgingMinerals.GENGJIN_MOTHER.get())) return null;
        return state.getTags().filter(tag -> isOreFamily(tag.location()))
                .min(Comparator.comparing(TagKey::location)).orElse(null);
    }

    static boolean isOreFamily(ResourceLocation tag){
        return tag.getNamespace().equals("c") && tag.getPath().startsWith("ores/");
    }

    private static boolean wood(BlockState state){
        return state.is(BlockTags.LOGS);
    }

    private static boolean canHarvest(ServerPlayer player,ServerLevel level,ItemStack tool){
        return player.serverLevel()==level && player.isAlive() && !player.isCreative() && !player.isSpectator()
                && !tool.isEmpty() && player.getMainHandItem()==tool;
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event){
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        UUID id=player.getUUID();
        var jobs=ACTIVE.get(id);
        if (jobs==null) return;
        try {
            jobs.removeIf(job -> {
                if (prepare(player, job)) return false;
                if (player.level() == job.level) SealToolDrops.routeHarvest(player, job.tool, job.origin, job.innateDrops);
                return true;
            });
            while (!jobs.isEmpty()){
                Harvest job=jobs.getFirst();
                if (job.level.getGameTime()<job.nextTick) return;
                if (job.ore!=null){
                    if (WorkshopToolSpecialties.has(job.tool,ForgeMark.SEEK_VEIN))
                        job.tool.set(ModDataComponents.LAST_MINED_ORE_FAMILY.get(),job.ore.location());
                    WorkshopHarvestSearch.mine(job.origin,pickaxeLimits(job.rank, job.tool),pos -> {
                        if (!job.level.hasChunkAt(pos)) return false;
                        BlockState state=job.level.getBlockState(pos);
                        return !state.is(ForgingMinerals.GENGJIN_MOTHER.get())
                                && state.is(job.ore) && destroy(player,job,pos,state);
                    });
                    jobs.removeFirst();
                    continue;
                }
                if (!cutNextLog(player,job)){
                    jobs.removeFirst();
                    finishTree(player, job);
                    continue;
                }
                long nextTick=job.level.getGameTime()+job.interval;
                if (job.logs.isEmpty()) {
                    jobs.removeFirst();
                    finishTree(player, job);
                }
                if (!jobs.isEmpty()) jobs.getFirst().nextTick=Math.max(jobs.getFirst().nextTick,nextTick);
                return;
            }
        } finally {
            if (jobs.isEmpty()) ACTIVE.remove(id);
        }
    }

    private static boolean prepare(ServerPlayer player,Harvest job){
        if (!canHarvest(player,job.level,job.tool)) return false;
        if (job.logs!=null) return true;
        // The mining hook runs before removal. Begin only after the first block has actually changed.
        if (!job.level.hasChunkAt(job.origin) || job.level.getBlockState(job.origin)==job.initial) return false;
        if (job.ore!=null) return true;
        job.innateTree = tree(job);
        if (job.innateTree.roots().isEmpty()) return false;
        var branch = InnateTreeWork.chooseBranches(player, job.tool, job.origin, job.innateTree);
        job.logs=targets(job.level,new WorkshopHarvestSearch.TreePlan(job.innateTree.roots(), branch));
        if (job.logs.isEmpty()) job.nextTick = job.level.getGameTime();
        return true;
    }

    private static boolean cutNextLog(ServerPlayer player,Harvest job){
        var ledger=WorkshopHarvestLedger.get(job.level);
        while (!job.logs.isEmpty() && canHarvest(player,job.level,job.tool)){
            Target target=job.logs.removeFirst();
            if (job.manualCuts.contains(target.pos()) && job.level.hasChunkAt(target.pos())
                    && !wood(job.level.getBlockState(target.pos()))) {
                job.chopped.add(target.pos());
                continue;
            }
            if (!ledger.playerPlacedLog(target.pos()) && destroy(player,job,target.pos(),target.state())) return true;
            job.complete=false;
        }
        return false;
    }

    private static boolean destroy(ServerPlayer player,Harvest job,BlockPos pos,BlockState state){
        var level=job.level;
        if (!canHarvest(player,level,job.tool) || !WorkshopToolWork.accessible(player,pos)
                || level.getBlockState(pos)!=state || !job.tool.isCorrectToolForDrops(state)) return false;
        UUID id=player.getUUID();
        BREAKING.add(id);
        try {
            if (job.ore == null && !com.example.yuanxian.equipment.traits.InnateGearRules.traits(job.tool).isEmpty()) {
                int wear = job.tool.getDamageValue();
                var original=job.tool.copy();
                var result = WorkshopToolWork.breakWithDrops(player, pos, state);
                if (result.broken()) {
                    job.innateWear += Math.max(0, job.tool.getDamageValue()-wear);
                    if (!pos.equals(job.origin)) job.chopped.add(pos.immutable());
                    job.innateDrops.addAll(result.drops());
                    if (job.innateDrops.size() > 512) {
                        SealToolDrops.routeHarvest(player, original, pos, job.innateDrops);
                        job.innateDrops.clear();
                    }
                }
                return result.broken();
            }
            boolean broken = player.gameMode.destroyBlock(pos) && level.getBlockState(pos)!=state;
            if (broken && job.ore == null && !pos.equals(job.origin)) job.chopped.add(pos.immutable());
            return broken;
        } finally {
            BREAKING.remove(id);
        }
    }

    private static void finishTree(ServerPlayer player, Harvest job) {
        if (player.level() != job.level || !player.isAlive()) return;
        replant(player, job);
        if (!job.tool.isEmpty()) {
            InnateTreeWork.finish(player, job.tool, job.innateTree, job.chopped,
                    job.innateWear, job.complete, job.innateDrops);
        }
        if (job.complete && job.chopped.size() == job.innateTree.logs().size() + 1
                && !job.initial.is(Blocks.CRIMSON_STEM) && !job.initial.is(Blocks.WARPED_STEM)) {
            WorkshopLeafDecay.start(player, job.axeAtStart, job.chopped, job.innateTree.roots().getFirst(),
                    job.interval, job.innateDrops, sapling(job, job.innateTree));
        }
        SealToolDrops.routeHarvest(player, job.axeAtStart, job.origin, job.innateDrops);
    }

    static Block treeLog(BlockState state) {
        return BRANCH_LOGS.getOrDefault(state.getBlock(), state.getBlock());
    }

    private static WorkshopHarvestSearch.TreePlan tree(Harvest job){
        var level=job.level;
        var ledger=WorkshopHarvestLedger.get(level);
        BlockState trunk=job.initial;
        boolean orchard = NingyuanRootBlock.treeWood(trunk);
        Block log = treeLog(trunk);
        boolean mangrove=log == Blocks.MANGROVE_LOG;
        boolean fungus=trunk.is(Blocks.CRIMSON_STEM) || trunk.is(Blocks.WARPED_STEM);
        boolean thick=log == Blocks.DARK_OAK_LOG || log == Blocks.SPRUCE_LOG || log == Blocks.JUNGLE_LOG;
        var missingRoots = new HashSet<BlockPos>();
        var tree = WorkshopHarvestSearch.tree(job.origin,pos -> {
            if (!level.hasChunkAt(pos) || ledger.playerPlacedLog(pos)) return false;
            var state = level.getBlockState(pos);
            return orchard ? NingyuanRootBlock.treeWood(state) : treeLog(state) == log;
        },pos -> {
            var current = pos.equals(job.origin) ? trunk : level.getBlockState(pos);
            if (orchard) return current.getBlock() instanceof NingyuanRootBlock;
            if (!current.is(log)) return false; // 落地气根不能再分出一棵树。
            var below = level.getBlockState(pos.below());
            if (supportsTrunk(below, mangrove)) return true;
            // 先用普通工具砍走最下面一节时，保留剩余树干的独立归属和原来的补种位置。
            if (fungus || pos.below().equals(job.origin) || !below.isAir()
                    || !supportsTrunk(level.getBlockState(pos.below(2)), mangrove)) return false;
            missingRoots.add(pos);
            return true;
        },pos -> hasCrown(level,pos,fungus),thick);
        if (missingRoots.isEmpty()) return tree;
        var roots = tree.roots().stream().map(pos -> missingRoots.contains(pos) ? pos.below() : pos).toList();
        return new WorkshopHarvestSearch.TreePlan(roots, tree.logs());
    }

    private static boolean supportsTrunk(BlockState below, boolean mangrove) {
        return below.is(BlockTags.DIRT) || below.is(BlockTags.SAND) || below.is(BlockTags.NYLIUM)
                || below.is(Blocks.MOSS_BLOCK) || below.is(Blocks.FARMLAND)
                || below.getBlock() instanceof SpiritSoilBlock || mangrove && (below.is(Blocks.MANGROVE_ROOTS)
                        || below.is(Blocks.MUDDY_MANGROVE_ROOTS));
    }

    private static ArrayDeque<Target> targets(ServerLevel level,WorkshopHarvestSearch.TreePlan plan){
        var result=new ArrayDeque<Target>();
        for (BlockPos pos : plan.logs()) result.addLast(new Target(pos,level.getBlockState(pos)));
        return result;
    }

    private static BlockItem sapling(Harvest job,WorkshopHarvestSearch.TreePlan plan){
        if (plan.roots().isEmpty()) return null;
        if (NingyuanRootBlock.treeWood(job.initial)) {
            var pos = plan.roots().getFirst();
            var root = pos.equals(job.origin) ? job.initial : job.level.getBlockState(pos);
            return root.getBlock() instanceof NingyuanRootBlock ? (BlockItem)NingyuanRootBlock.sapling(root).asItem() : null;
        }
        var log=BuiltInRegistries.BLOCK.getKey(treeLog(job.initial));
        var choices=WorkshopSpecialtyRules.get().saplings().stream().filter(s -> s.log().equals(log)).toList();
        if (choices.isEmpty()) return null;
        var choice=choices.getFirst();
        if (choices.size()>1){
            var wood=new ArrayDeque<>(plan.logs());
            wood.addFirst(job.origin);
            var visited=new HashSet<BlockPos>();
            var counts=new HashMap<ResourceLocation,Integer>();
            for (BlockPos trunk : wood) for (BlockPos pos : BlockPos.betweenClosed(trunk.offset(-1,-1,-1),trunk.offset(1,1,1))){
                if (!job.level.hasChunkAt(pos) || !visited.add(pos.immutable())) continue;
                var state=job.level.getBlockState(pos);
                if (state.is(BlockTags.LEAVES) && state.hasProperty(BlockStateProperties.PERSISTENT)
                        && !state.getValue(BlockStateProperties.PERSISTENT))
                    counts.merge(BuiltInRegistries.BLOCK.getKey(state.getBlock()),1,Integer::sum);
            }
            choice=choices.stream().max(java.util.Comparator.comparingInt(s -> s.crown().stream()
                    .mapToInt(leaf -> counts.getOrDefault(leaf,0)).sum())).orElseThrow();
        }
        return BuiltInRegistries.ITEM.get(choice.plant()) instanceof BlockItem seed ? seed : null;
    }

    private static void replant(ServerPlayer player,Harvest job){
        var plan=job.replant;
        if (plan==null || !job.complete || player.serverLevel()!=job.level || !player.isAlive()) return;
        var seed=new ItemStack(plan.sapling());
        var seedState=plan.sapling().getBlock().defaultBlockState();
        for (BlockPos pos : plan.roots()){
            if (!WorkshopToolWork.accessible(player,pos) || !job.level.getBlockState(pos).isAir()
                    || !seedState.canSurvive(job.level,pos)) return;
        }
        if (plan.sapling().getBlock() instanceof NingyuanSaplingBlock) {
            // Re-check after the asynchronous cutting queue. Never manufacture a replacement nursery item.
            for (var stack : player.getInventory().items) {
                if (stack.is(plan.sapling()) && WorkshopToolWork.placeOne(player, plan.roots().getFirst(), stack)) {
                    stack.shrink(1);
                    break;
                }
            }
        } else {
            for (BlockPos pos : plan.roots()) WorkshopToolWork.placeOne(player,pos,seed);
        }
    }

    private static boolean hasCrown(ServerLevel level,BlockPos pos,boolean fungus){
        for (BlockPos near : BlockPos.betweenClosed(pos.offset(-2,-1,-2),pos.offset(2,2,2))){
            if (!level.hasChunkAt(near)) continue;
            var state=level.getBlockState(near);
            if (state.is(BlockTags.LEAVES) && state.hasProperty(BlockStateProperties.PERSISTENT)
                    && !state.getValue(BlockStateProperties.PERSISTENT)) return true;
            if (fungus && (state.is(Blocks.NETHER_WART_BLOCK) || state.is(Blocks.WARPED_WART_BLOCK))) return true;
        }
        return false;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void placed(BlockEvent.EntityPlaceEvent event){
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) return;
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi){
            for (var snapshot : multi.getReplacedBlockSnapshots()) recordPlacement(level,snapshot.getPos());
        } else recordPlacement(level,event.getPos());
    }

    private static void recordPlacement(ServerLevel level,BlockPos pos){
        if (wood(level.getBlockState(pos))) WorkshopHarvestLedger.get(level).markPlacedLog(pos);
    }

    static void logMoved(ServerLevel level,BlockPos source,BlockPos destination){
        if (!wood(level.getBlockState(source))) return;
        WorkshopHarvestLedger.get(level).markPlacedLog(destination);
        checkRemoved(level,source);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void broken(BlockEvent.BreakEvent event){
        if (!event.isCanceled() && event.getLevel() instanceof ServerLevel level && wood(event.getState()))
            checkRemoved(level,event.getPos());
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void exploded(ExplosionEvent.Detonate event){
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        for (BlockPos pos : event.getAffectedBlocks()) checkRemoved(level,pos);
    }

    private static void checkRemoved(ServerLevel level,BlockPos pos){
        if (WorkshopHarvestLedger.get(level).playerPlacedLog(pos))
            CHECK_REMOVED_LOGS.computeIfAbsent(level,key -> new HashSet<>()).add(pos.immutable());
    }

    @SubscribeEvent
    public static void cleanPlacements(ServerTickEvent.Post event){
        CHECK_REMOVED_LOGS.forEach((level,positions) -> {
            var ledger=WorkshopHarvestLedger.get(level);
            for (BlockPos pos : positions){
                if (level.hasChunkAt(pos) && !wood(level.getBlockState(pos)) && !level.getBlockState(pos).is(Blocks.MOVING_PISTON))
                    ledger.forgetPlacedLog(pos);
            }
        });
        CHECK_REMOVED_LOGS.clear();
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event){ACTIVE.remove(event.getEntity().getUUID());}
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event){ACTIVE.remove(event.getEntity().getUUID());}
    @SubscribeEvent public static void stopping(ServerStoppingEvent event){ACTIVE.clear();BREAKING.clear();CHECK_REMOVED_LOGS.clear();}
}
