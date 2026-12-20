package com.example.yuanxian.worldplan.mine;

import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.WorldPlanRules;
import com.example.yuanxian.worldplan.roads.RoadLayout;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** 存档冻结选址和勘测结果。区块索引只由冻结坐标和同一份设施资源还原。 */
public final class CavernSite {
    public record Plot(BlockPos origin, Rotation rotation, int area, int spanX, int spanZ) {
        static final Codec<Plot> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("origin").forGetter(Plot::origin),
                Rotation.CODEC.fieldOf("rotation").forGetter(Plot::rotation),
                Codec.INT.fieldOf("hall_area").forGetter(Plot::area),
                Codec.INT.fieldOf("span_x").forGetter(Plot::spanX),
                Codec.INT.fieldOf("span_z").forGetter(Plot::spanZ)
        ).apply(i, Plot::new));

        BlockPos at(BlockPos local) { return origin.offset(local.rotate(rotation)); }

        BoundingBox volume(CavernTemplate def) {
            var b = def.bounds;
            return BoundingBox.fromCorners(at(new BlockPos(b.minX(), -def.drop, b.minZ())),
                    at(new BlockPos(b.maxX(), def.rise, b.maxZ())));
        }
    }

    public record Selection(Optional<Plot> plot, int attempted, int surveyed, String hash) {
        public static final Codec<Selection> CODEC = RecordCodecBuilder.create(i -> i.group(
                Plot.CODEC.optionalFieldOf("plot").forGetter(Selection::plot),
                Codec.intRange(0, 4096).fieldOf("attempted").forGetter(Selection::attempted),
                Codec.intRange(0, 32).fieldOf("surveyed").forGetter(Selection::surveyed),
                Codec.STRING.fieldOf("hash").forGetter(Selection::hash)
        ).apply(i, Selection::new));

        static Selection create(WorldPlan world, RoadLayout roads, Optional<Plot> plot, int attempted, int surveyed) {
            String signature = world.fingerprint() + ":" + roads.hash() + ":" + world.rules().starterMine.hash
                    + ":" + attempted + ":" + surveyed + ":" + plot.map(p -> p.origin().asLong() + ":"
                    + p.rotation().name() + ":" + p.area() + ":" + p.spanX() + ":" + p.spanZ()).orElse("-");
            return new Selection(plot, attempted, surveyed, WorldPlanRules.sha256(signature));
        }

        void validate(WorldPlan world, RoadLayout roads, StarterMineGeneration mines) {
            var def = world.rules().starterMine.cavern;
            if (!equals(create(world, roads, plot, attempted, surveyed)) || attempted > def.attempts
                    || surveyed > Math.min(attempted, def.surveys))
                throw new IllegalArgumentException("东荒矿场存档与世界、道路或资源不一致");
            plot.ifPresent(p -> {
                int width = def.hallRadius * 2 + 1;
                int floor = p.at(def.bottomExit).getY();
                if (surveyed == 0 || floor < def.minFloor || floor > def.maxFloor
                        || p.spanX < def.span || p.spanZ < def.span || p.spanX > width || p.spanZ > width
                        || p.area < def.requiredArea || p.area > p.spanX * p.spanZ
                        || !CavernPlanner.available(world, roads, mines, p.volume(def)))
                    throw new IllegalArgumentException("东荒矿场存档的洞厅或占地不合法");
            });
        }
    }

    static final class Slice {
        final List<CavernTemplate.Cell> cells = new ArrayList<>();
        final List<CavernTemplate.Anchor> anchors = new ArrayList<>();
        final List<CavernTemplate.Cart> carts = new ArrayList<>();
    }

    final CavernTemplate template;
    private final Plot plot;
    private final BoundingBox volume;
    private final Map<Long, Slice> slices = new HashMap<>();
    private final LongOpenHashSet reserved = new LongOpenHashSet();

    CavernSite(CavernTemplate template, Plot plot) {
        this.template = template;
        this.plot = plot;
        volume = plot.volume(template);
        reserved.add(bottomExit().below().asLong());
        for (var cell : template.cells) {
            var pos = plot.at(cell.pos());
            part(pos).cells.add(new CavernTemplate.Cell(pos, cell.palette()));
            reserved.add(pos.asLong());
        }
        for (var anchor : template.anchors) {
            var pos = plot.at(anchor.start());
            part(pos).anchors.add(new CavernTemplate.Anchor(pos, anchor.step()));
            for (int y = pos.getY(); y >= volume.minY() && y <= volume.maxY(); y += anchor.step())
                reserved.add(BlockPos.asLong(pos.getX(), y, pos.getZ()));
        }
        for (var cart : template.carts) {
            var pos = plot.at(cart.pos());
            part(pos).carts.add(new CavernTemplate.Cart(pos, cart.loaded()));
        }
    }

    private Slice part(BlockPos pos) {
        return slices.computeIfAbsent(ChunkPos.asLong(pos), ignored -> new Slice());
    }

    Slice slice(ChunkPos chunk) { return slices.get(chunk.toLong()); }
    public String name() { return template.name; }
    public Plot plot() { return plot; }
    public BoundingBox bounds() { return plot.volume(template); }
    public BlockPos arrival() { return plot.at(template.arrival); }
    public BlockPos waystone() { return plot.at(template.waystone); }
    public BlockPos bottomExit() { return plot.at(template.bottomExit); }
    public Direction facing() { return plot.rotation().rotate(Direction.NORTH); }

    boolean reserved(int x, int y, int z) {
        return volume.isInside(x, y, z) && reserved.contains(BlockPos.asLong(x, y, z));
    }

    boolean intersects(int x0, int y0, int z0, int x1, int y1, int z1) {
        return volume.intersects(x0, z0, x1, z1) && y0 <= volume.maxY() && y1 >= volume.minY();
    }
}
