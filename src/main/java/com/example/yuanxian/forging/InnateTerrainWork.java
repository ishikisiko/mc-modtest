package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.equipment.traits.InnateGearRules;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class InnateTerrainWork {
    private record Location(ServerLevel level, BlockPos block) { }
    private record Moisture(boolean wet, long until, int duration) { }
    private static final Map<Location, Long> FALLING = new HashMap<>();
    private static final Map<Location, Long> FLOW = new HashMap<>();
    private static final Map<Location, Moisture> SOIL = new HashMap<>();

    private InnateTerrainWork() { }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void protect(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || player.isCreative()) return;
        String item = InnateGearRules.id(player.getMainHandItem()).getPath();
        if (!item.equals("huashen_xuanji_pickaxe") && !item.equals("huashen_xuanji_axe")) return;
        var load = attachedTo(player.serverLevel(), event.getPos());
        if (load != null && !player.isShiftKeyDown()) {
            player.displayClientMessage(Component.literal("此方块支撑").append(player.level().getBlockState(load).getBlock().getName()), true);
            event.setCanceled(true);
        }
    }

    private static BlockPos attachedTo(ServerLevel level, BlockPos support) {
        for (var direction : Direction.values()) {
            var pos = support.relative(direction);
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (direction == Direction.UP && (state.is(BlockTags.RAILS) || state.is(Blocks.TORCH)
                    || state.is(Blocks.SOUL_TORCH) || state.is(Blocks.REDSTONE_TORCH)
                    || state.is(Blocks.REDSTONE_WIRE) || state.is(Blocks.REPEATER) || state.is(Blocks.COMPARATOR))) return pos;
            if (direction.getAxis().isHorizontal() && (state.is(Blocks.WALL_TORCH) || state.is(Blocks.SOUL_WALL_TORCH)
                    || state.is(Blocks.REDSTONE_WALL_TORCH))
                    && state.getValue(BlockStateProperties.HORIZONTAL_FACING) == direction) return pos;
        }
        return null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void mined(BlockDropsEvent event) {
        if (event.isCanceled() || !(event.getBreaker() instanceof ServerPlayer player) || player.isCreative()) return;
        var item = InnateGearRules.id(event.getTool()).getPath();
        var level = event.getLevel();
        var pos = event.getPos();
        var above = level.getBlockState(pos.above());
        if (item.equals("jindan_jinwu_pickaxe") && event.getState().is(Tags.Blocks.ORES) && above.is(Blocks.GRAVEL)) {
            pauseFall(level, pos.above(), (int) InnateGearRules.special(item, 0).value());
        } else if (item.equals("qi_chixia_shovel") && event.getState().is(BlockTags.SAND) && above.is(BlockTags.SAND)) {
            pauseFall(level, pos.above(), (int) InnateGearRules.special(item, 0).value());
        } else if (item.equals("jindan_taiyin_pickaxe") && event.getState().is(Tags.Blocks.ORES)) {
            boolean water = java.util.Arrays.stream(Direction.values()).filter(dir -> dir != Direction.DOWN)
                    .map(pos::relative).anyMatch(p -> level.getFluidState(p).is(FluidTags.WATER) && level.getFluidState(p).isSource());
            if (water) FLOW.putIfAbsent(new Location(level, pos.immutable()),
                    level.getGameTime()+(int) InnateGearRules.special(item, 0).value());
        }
        if (item.equals("zhuji_baiqing_lingyun_pickaxe") || item.equals("zhuji_wuyao_yeque_pickaxe") && event.getState().is(Tags.Blocks.ORES))
            visibleMineFaces(player, pos, item);
        if (item.equals("yuanying_qingdi_pickaxe") && event.getState().is(Tags.Blocks.ORES))
            moveMoss(player, pos, above, event.getDrops());
    }

    private static void moveMoss(ServerPlayer player, BlockPos origin, BlockState above,
                                 java.util.List<net.minecraft.world.entity.item.ItemEntity> drops) {
        var level = player.serverLevel();
        var adjacent = java.util.Arrays.stream(Direction.values()).map(origin::relative)
                .filter(pos -> WorkshopToolWork.accessible(player,pos))
                .filter(pos -> level.getBlockState(pos).is(Blocks.MOSS_BLOCK) || level.getBlockState(pos).is(Blocks.MOSS_CARPET))
                .findFirst().orElse(null);
        if (adjacent == null) return;
        var ground = InnateToolWork.ground(player, origin, 2);
        if (ground != null && ground.getY() == origin.getY()) {
            var at = net.minecraft.world.phys.Vec3.atBottomCenterOf(ground).add(0,.1,0);
            drops.forEach(good -> { good.setPos(at.x,at.y,at.z);good.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO); });
        }
        BlockPos carpet = origin.above();
        if (!above.is(Blocks.MOSS_CARPET) || level.getBlockState(carpet) != above || above.canSurvive(level,carpet)
                || !WorkshopToolWork.accessible(player,carpet)) return;
        for (var dir : Direction.Plane.HORIZONTAL) {
            var destination = carpet.relative(dir);
            var material = new net.minecraft.world.item.ItemStack(above.getBlock().asItem());
            if (!WorkshopToolWork.placeOne(player,destination,material)) continue;
            if (!level.removeBlock(carpet,false)) level.removeBlock(destination,false);
            return;
        }
        if (level.removeBlock(carpet,false)) net.minecraft.world.level.block.Block.popResource(level,carpet,
                new net.minecraft.world.item.ItemStack(above.getBlock().asItem()));
    }

    private static void visibleMineFaces(ServerPlayer player, BlockPos opening, String item) {
        var level = player.serverLevel();
        boolean oreOnly = item.equals("zhuji_baiqing_lingyun_pickaxe");
        int radius = oreOnly ? 1 : (int) InnateGearRules.special(item, 0).value();
        for (var pos : BlockPos.betweenClosed(opening.offset(-radius,-radius,-radius), opening.offset(radius,radius,radius))) {
            if (!WorkshopToolWork.accessible(player, pos) || pos.distSqr(opening) > radius*radius) continue;
            var state = level.getBlockState(pos);
            if (oreOnly ? !state.is(Tags.Blocks.ORES) : state.isAir()) continue;
            var near = net.minecraft.world.phys.Vec3.atCenterOf(pos);
            var hit = level.clip(new net.minecraft.world.level.ClipContext(player.getEyePosition(), near,
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, player));
            if (!hit.getBlockPos().equals(pos)) continue;
            var at = hit.getLocation().add(net.minecraft.world.phys.Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(.08));
            level.sendParticles(player, oreOnly ? ParticleTypes.END_ROD : ParticleTypes.WAX_ON, false,
                    at.x, at.y, at.z, 8, .12, .12, .12, 0);
        }
    }

    private static void pauseFall(ServerLevel level, BlockPos falling, int ticks) {
        FALLING.putIfAbsent(new Location(level, falling.immutable()), level.getGameTime() + ticks);
        level.scheduleTick(falling, level.getBlockState(falling).getBlock(), ticks);
    }

    public static boolean delayFall(ServerLevel level, BlockPos pos, BlockState state) {
        int left = (int) (FALLING.getOrDefault(new Location(level, pos), 0L) - level.getGameTime());
        if (left <= 0) return false;
        level.scheduleTick(pos, state.getBlock(), left);
        return true;
    }

    public static boolean delayFlow(LevelAccessor level, BlockPos destination, Direction direction) {
        if (!(level instanceof ServerLevel server)) return false;
        int left = (int) (FLOW.getOrDefault(new Location(server, destination), 0L) - server.getGameTime());
        if (left <= 0) return false;
        BlockPos from = destination.relative(direction.getOpposite());
        var fluid = server.getFluidState(from);
        if (!fluid.is(FluidTags.WATER)) return false;
        server.scheduleTick(from, fluid.getType(), left);
        return true;
    }

    @SubscribeEvent
    public static void soil(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator() || player.tickCount % 5 != 0) return;
        var item = InnateGearRules.id(player.getMainHandItem()).getPath();
        int duration = switch (item) {
            case "qi_tingyu_hoe" -> (int) InnateGearRules.special(item, 1).value();
            case "jindan_taiyin_hoe" -> (int) InnateGearRules.special(item, 0).value();
            case "huashen_taixu_hoe" -> (int) InnateGearRules.special(item, 0).value();
            case "huashen_xuanji_hoe" -> (int) InnateGearRules.special(item, 3).duration();
            default -> 0;
        };
        boolean hint = item.equals("qi_tingyu_hoe") || item.equals("forged_hoe");
        if (duration == 0 && !hint) return;
        var level = player.serverLevel();
        var hit = player.pick(4, 0, false);
        if (!(hit instanceof net.minecraft.world.phys.BlockHitResult bh)
                || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return;
        var pos = bh.getBlockPos();
        if (level.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.CropBlock) pos = pos.below();
        if (!WorkshopToolWork.accessible(player, pos)) return;
        var state = level.getBlockState(pos);
        if (!state.is(Blocks.FARMLAND) || state.getValue(FarmBlock.MOISTURE) == 0 || !wet(level,pos,duration == 80 ? 1 : 4)) return;
        if (duration > 0) SOIL.put(new Location(level, pos.immutable()), new Moisture(true, level.getGameTime() + duration, duration));
        if (hint && player.isShiftKeyDown()) player.displayClientMessage(Component.literal("当前耕地水分 " + state.getValue(FarmBlock.MOISTURE) + " / 7"), true);
    }

    private static boolean wet(ServerLevel level, BlockPos pos, int reach) {
        return java.util.stream.StreamSupport.stream(BlockPos.betweenClosed(pos.offset(-reach, 0, -reach),
                        pos.offset(reach, 1, reach)).spliterator(), false)
                .anyMatch(at -> level.hasChunkAt(at) && level.getFluidState(at).is(FluidTags.WATER));
    }

    public static boolean retainMoisture(ServerLevel level, BlockPos pos, boolean natural) {
        var key = new Location(level, pos);
        var state = SOIL.get(key);
        if (state == null) return natural;
        if (natural) return true;
        if (state.wet) {
            state = new Moisture(false, level.getGameTime() + state.duration, state.duration);
            SOIL.put(key, state);
        }
        return level.getGameTime() < state.until;
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        FALLING.entrySet().removeIf(e -> e.getValue() <= e.getKey().level.getGameTime());
        FLOW.entrySet().removeIf(e -> e.getValue() <= e.getKey().level.getGameTime());
        for (var entry : SOIL.entrySet()) {
            var pos = entry.getKey();
            var value = entry.getValue();
            if (value.wet && pos.level.getGameTime() % 5 == 0 && !wet(pos.level, pos.block, 4))
                entry.setValue(new Moisture(false, pos.level.getGameTime() + value.duration, value.duration));
        }
        SOIL.entrySet().removeIf(e -> e.getValue().until <= e.getKey().level.getGameTime());
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        FALLING.keySet().removeIf(k -> k.level == event.getLevel());
        FLOW.keySet().removeIf(k -> k.level == event.getLevel());
        SOIL.keySet().removeIf(k -> k.level == event.getLevel());
    }
}
