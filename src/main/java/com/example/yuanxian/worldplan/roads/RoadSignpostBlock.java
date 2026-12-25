package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.wonder.HeavenStair;
import com.example.yuanxian.worldplan.runtime.WorldPlanRuntime;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/** 三段共用一座路标。无方块实体，沿路里程来自冻结布局，宗门名来自服务端当前命簿。 */
final class RoadSignpostBlock extends Block {
    private static final MapCodec<RoadSignpostBlock> CODEC = simpleCodec(RoadSignpostBlock::new);
    private static final IntegerProperty PART = IntegerProperty.create("part", 0, 2);
    private static final IntegerProperty ARMS = IntegerProperty.create("arms", 0, 15);

    RoadSignpostBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PART, 0).setValue(ARMS, 0));
    }

    @Override protected MapCodec<? extends Block> codec() { return CODEC; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART, ARMS);
    }

    List<BlockState> parts(RoadDirections.Guide guide, BlockState base) {
        return List.of(base, defaultBlockState().setValue(PART, 1).setValue(ARMS, guide.arms(1)),
                defaultBlockState().setValue(PART, 2).setValue(ARMS, guide.arms(2)));
    }

    @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return RoadFittings.shape("post_" + state.getValue(PART));
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape shape = getCollisionShape(state, level, pos, context);
        int part = state.getValue(PART), arms = state.getValue(ARMS);
        if (part == 0) return shape;
        for (int bit = 0; bit < 4; bit++) {
            if ((arms & 1 << bit) == 0) continue;
            var side = part == 1 ? Direction.NORTH : Direction.EAST;
            if (bit >= 2) side = side.getOpposite();
            boolean diagonal = (bit & 1) != 0;
            int dx = side.getStepX() + (diagonal ? side.getClockWise().getStepX() : 0);
            int dz = side.getStepZ() + (diagonal ? side.getClockWise().getStepZ() : 0);
            int y = diagonal ? 8 : 1;
            shape = Shapes.or(shape, box(dx < 0 ? 0 : 6, y, dz < 0 ? 0 : 6,
                    dx > 0 ? 16 : 10, y + 5, dz > 0 ? 16 : 10));
        }
        return shape;
    }

    @Override protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor,
                                                LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        int part = state.getValue(PART);
        if (side == Direction.DOWN && part == 0 && !neighbor.isFaceSturdy(level, neighborPos, Direction.UP))
            return Blocks.AIR.defaultBlockState();
        if (side == Direction.DOWN && part == 1 && neighbor.is(RoadContent.GUARDRAIL.get())) return state;
        if (side == Direction.DOWN && part > 0 || side == Direction.UP && part < 2) {
            if (!neighbor.is(this) || neighbor.getValue(PART) != part + side.getStepY())
                return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, side, neighbor, level, pos, neighborPos);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                                         BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            var root = pos.below(state.getValue(PART));
            var generator = WorldPlanRuntime.generator(server).orElse(null);
            var layout = generator == null ? null : generator.roads().snapshot().orElse(null);
            var cell = layout == null ? null : layout.at(root.getX(), root.getZ());
            var guide = layout == null ? null : layout.guide(root.getX(), root.getZ());
            var base = level.getBlockState(root);
            if (guide == null || cell == null || cell.floorY() + 1 != root.getY()
                    || !base.is(this) && !base.is(RoadContent.GUARDRAIL.get())) {
                player.displayClientMessage(Component.literal("这块指路牌没有对应的官道。"), true);
            } else {
                var names = locations(generator.plan());
                var directions = new LinkedHashMap<List<RoadDirections.Target>, StringJoiner>();
                for (var line : guide.lines()) {
                    directions.computeIfAbsent(line.targets(), key -> new StringJoiner("、"))
                            .add(guide.direction(line.exit()));
                }
                directions.forEach((targets, label) ->
                        player.displayClientMessage(describe(label.toString(), targets, names), false));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    private static Map<String, String> locations(WorldPlan plan) {
        var names = new HashMap<String, String>();
        for (var city : plan.cities()) names.put(city.regionId(), city.bundle().displayName);
        for (var site : plan.builtSectSites()) names.put(site.id(), "山门（" + site.gateX() + "，" + site.gateZ() + "）");
        plan.heavenStair().ifPresent(stair -> names.put(HeavenStair.ID, HeavenStair.NAME));
        WorldSimRuntime.sim().ifPresent(sim -> {
            for (var sect : sim.sects(false)) {
                if (!sect.state().equals("active")) continue;
                plan.sectAtGate(sect.gateX(), sect.gateZ()).filter(site -> site.regionId().equals(sect.regionId()))
                        .ifPresent(site -> names.put(site.id(), sect.name()));
            }
        });
        return names;
    }

    private static Component describe(String direction, List<RoadDirections.Target> targets, Map<String, String> names) {
        var message = Component.empty().append(Component.literal(direction + "  ").withStyle(ChatFormatting.GOLD));
        for (var target : targets) {
            message.append(names.get(target.id())).append(Component.literal(" " + target.distance() + " 格  ")
                    .withStyle(ChatFormatting.GRAY));
        }
        return message;
    }
}
