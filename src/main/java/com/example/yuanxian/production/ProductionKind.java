package com.example.yuanxian.production;

import com.example.yuanxian.arrayterminal.ArrayBlueprint.Cell;
import com.example.yuanxian.gathering.GatheringTier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public enum ProductionKind {
    MINE("mine", ProductionPart.MINE_STATION, null, 1),
    LOW("low", ProductionPart.BRONZE_CONDENSER, GatheringTier.LOW, 0),
    MEDIUM("medium", ProductionPart.JADE_CONDENSER, GatheringTier.MEDIUM, 1),
    HIGH("high", ProductionPart.GOLDEN_CONDENSER, GatheringTier.HIGH, 3);

    final String id;
    final ProductionPart controller;
    final GatheringTier gatheringTier;
    final int lastMode;

    ProductionKind(String id, ProductionPart controller, GatheringTier gatheringTier, int lastMode) {
        this.id = id;
        this.controller = controller;
        this.gatheringTier = gatheringTier;
        this.lastMode = lastMode;
    }

    public boolean mining() { return this == MINE; }
    public GatheringTier gatheringTier() { return gatheringTier; }
    public static ProductionKind controller(BlockState state) {
        return state.getBlock() instanceof ProductionBlock block && block.part().controller()
                ? forController(block.part()) : null;
    }

    public BlockPos anchor(BlockPos root, Direction front) {
        return root.subtract(ProductionPattern.layout(this, front).controller().offset());
    }

    public boolean formed(Level level, BlockPos root, Direction front) {
        return ProductionPattern.check(level, root, this, front).formed();
    }

    public static boolean mineEye(BlockState state) {
        return state.getBlock() instanceof ProductionBlock block && block.part().eye();
    }

    public static BlockState eyeExample() {
        return ProductionContent.block(ProductionPart.IRON_MINE_EYE).defaultBlockState();
    }

    public List<Cell> blueprint(BlockPos root, Direction front) {
        var origin = anchor(root, front);
        var states = new LinkedHashMap<BlockPos, BlockState>();
        for (var part : ProductionPattern.layout(this, front).cells()) {
            var state = ProductionContent.block(part.part()).defaultBlockState().setValue(ProductionBlock.FACING, part.facing());
            states.put(origin.offset(part.offset()), state);
        }
        var cells = new ArrayList<Cell>();
        states.forEach((pos, state) -> {
            var part = ((ProductionBlock) state.getBlock()).part();
            var connected = part == ProductionPart.CRYSTAL_CHANNEL ? CrystalChannelBlock.connected(state, pos, states) : state;
            cells.add(new Cell(pos, connected, part.directional()));
        });
        return List.copyOf(cells);
    }
    public String id() { return id; }
    public String controllerId() { return controller.id; }
    public int condensationRate() { return ProductionRules.get().rate(this); }
    public int gradeCount() { return mining() ? 1 : ordinal(); }
    public boolean hasModes() { return lastMode != 0; }

    static ProductionKind forController(ProductionPart part) {
        for (var kind : values()) if (kind.controller == part) return kind;
        throw new IllegalArgumentException(part.id);
    }
}
