package com.example.yuanxian.arrayterminal;

import com.example.yuanxian.arrayterminal.ArrayBlueprint.Cell;
import com.example.yuanxian.arrayterminal.ArrayTerminalMenu.Status;
import com.example.yuanxian.enchanting.EnchantingContent;
import com.example.yuanxian.enchanting.EnchantingDevice;
import com.example.yuanxian.enchanting.EnchantingStructure;
import com.example.yuanxian.gathering.GatheringBlock;
import com.example.yuanxian.gathering.GatheringConstruction;
import com.example.yuanxian.gathering.GatheringPattern;
import com.example.yuanxian.gathering.GatheringRules;
import com.example.yuanxian.gathering.GatheringTier;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.item.QualityPickerArrays;
import com.example.yuanxian.logistics.array.SpaceArrayContent;
import com.example.yuanxian.production.ProductionKind;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Fixed-size assemblies share their actual construction cells with creative placement and JEI.
 * Foundation surfaces and natural ore eyes are site requirements, not inventory components. */
public record FixedAssembly(String id, Component title, List<Cell> cells, Set<BlockPos> foundation,
                            BlockPos oreEye, Predicate<Level> complete) {
    public FixedAssembly {
        cells = List.copyOf(cells);
        foundation = Set.copyOf(foundation);
    }

    public static FixedAssembly gathering(GatheringTier tier, BlockPos core) {
        var cells = new ArrayList<Cell>();
        var floor = new LinkedHashSet<BlockPos>();
        int r = GatheringRules.get().tier(tier).radius();
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            if (x != 0 || z != 0) floor.add(core.offset(x, 0, z));
        }
        var blocks = BuiltInRegistries.BLOCK;
        cells.add(new Cell(core, blocks.get(ResourceLocation.fromNamespaceAndPath("yuanxian", tier.coreId)).defaultBlockState(), false));
        // The first tier has free-standing nodes. Higher tiers include nodes in the authored ornaments.
        var pieces = GatheringConstruction.pieces(tier);
        if (pieces.isEmpty()) {
            var node = blocks.get(ResourceLocation.fromNamespaceAndPath("yuanxian", tier.nodeId));
            for (var offset : GatheringPattern.nodes(tier)) {
                cells.add(new Cell(core.offset(offset), node.defaultBlockState().setValue(GatheringBlock.FACING,
                        Direction.getNearest(-offset.getX(), 0, -offset.getZ())), false));
            }
        }
        for (var piece : pieces) {
            var state = blocks.get(piece.block()).defaultBlockState().trySetValue(GatheringBlock.FACING, piece.facing());
            cells.add(new Cell(core.offset(piece.offset()), state, piece.directional()));
        }
        return new FixedAssembly("gathering_" + tier.id, Component.literal(tier.label), cells, floor, null,
                level -> GatheringPattern.check(level, core).formed());
    }

    public static FixedAssembly production(ProductionKind kind, BlockPos root, Direction front) {
        var origin = kind.anchor(root, front);
        var cells = new ArrayList<>(kind.blueprint(root, front));
        var floor = new LinkedHashSet<BlockPos>();
        for (var cell : cells) {
            var below = cell.pos().below();
            if (below.getY() == origin.getY() && !below.equals(origin)) floor.add(below);
        }
        if (!kind.mining()) {
            var base = gathering(kind.gatheringTier(), origin);
            cells.addAll(base.cells());
            floor.addAll(base.foundation());
        }
        var title = kind.mining() ? "采矿门架" : kind.gatheringTier().label + "·凝晶";
        return new FixedAssembly("production_" + kind.id(), Component.literal(title), cells, floor,
                kind.mining() ? origin : null, level -> kind.formed(level, root, front));
    }

    public static FixedAssembly enchanting(boolean library, BlockPos root, Direction front) {
        var layout = library ? QualityPickerArrays.Layout.LIBRARY : QualityPickerArrays.Layout.SEAL;
        var build = QualityPickerArrays.blueprint(layout, BlockPos.ZERO, front);
        var cells = build.cells().stream().map(cell -> {
            var pos = root.offset(cell.pos().subtract(build.controller()));
            return new Cell(pos, cell.blockState(), root.equals(pos));
        }).toList();
        return new FixedAssembly(library ? "library" : "seal", Component.literal(layout.title()), cells, Set.of(), null,
                level -> EnchantingStructure.assembled(level, root, front, library));
    }

    public static FixedAssembly space(BlockPos core, Level level) {
        return new FixedAssembly("space", Component.literal("空间法阵"), SpaceArrayContent.blueprint(core, level),
                Set.of(), null, world -> SpaceArrayContent.formed(world, core));
    }

    static boolean isCore(BlockState state) {
        return state.getBlock() instanceof GatheringBlock block && block.isCore()
                || ProductionKind.controller(state) != null || SpaceArrayContent.isCore(state)
                || state.is(EnchantingContent.SEAL.get()) || state.is(EnchantingContent.PORT.get());
    }

    private static FixedAssembly at(Level level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof GatheringBlock block) return gathering(block.tier(), pos);
        if (SpaceArrayContent.isCore(state)) return space(pos, level);
        var front = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        var kind = ProductionKind.controller(state);
        if (kind != null) return production(kind, pos, front);
        return enchanting(state.is(EnchantingContent.PORT.get()), pos, front);
    }

    static void build(ServerPlayer player, InteractionHand hand, BlockPos root) {
        var level = player.serverLevel();
        var terminal = player.getItemInHand(hand);
        if (!player.isCreative() || !terminal.is(ModItems.ARRAY_TERMINAL.get()) || !level.hasChunkAt(root)
                || !level.mayInteract(player, root) || !player.canInteractWithBlock(root, 0)) return;
        var state = level.getBlockState(root);
        if (!isCore(state)) return;
        if (state.is(EnchantingContent.SEAL.get()) && level.getBlockEntity(root) instanceof EnchantingDevice device
                && device.formed()) return;
        var assembly = at(level, root, state);
        var eye = assembly.oreEye();
        if (eye != null && (!level.hasChunkAt(eye) || !ProductionKind.mineEye(level.getBlockState(eye)))) {
            player.displayClientMessage(Component.literal("采掘头正下方需要天然矿眼或庚金矿母"), true);
            return;
        }
        var cells = new ArrayList<>(assembly.cells());
        for (var pos : assembly.foundation()) {
            if (!level.hasChunkAt(pos) || !level.getBlockState(pos).isFaceSturdy(level, pos, Direction.UP)) {
                cells.add(new Cell(pos, Blocks.STONE_BRICKS.defaultBlockState(), false));
            }
        }
        var plan = ArrayTerminalBuild.inspectCells(player, root, cells, terminal, Set.of());
        var result = plan.status();
        if (result == Status.READY) {
            result = ArrayTerminalBuild.place(player, plan, cells,
                    () -> player.isCreative() && player.isAlive() && player.level() == level && player.getItemInHand(hand) == terminal
                            && player.canInteractWithBlock(root, 0) && level.getBlockState(root) == state,
                    () -> assembly.complete().test(level), () -> {});
        }
        player.displayClientMessage(result.label(), true);
    }
}
