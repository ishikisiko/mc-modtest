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
import java.util.stream.Stream;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** 存档冻结选址和勘测结果。区块索引只由冻结坐标和同一份设施资源还原。 */
public final class CavernSite {
    public enum Tier { STANDARD, REDUCED, SEALED }

    /** 选址时按真实岩层定好的栏杆：不铺的格子，以及用岩石补上的小豁口。坐标为设施局部坐标。 */
    public record Rails(List<BlockPos> bare, List<BlockPos> fill) {
        static final Codec<Rails> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.listOf().fieldOf("bare").forGetter(Rails::bare),
                BlockPos.CODEC.listOf().fieldOf("fill").forGetter(Rails::fill)
        ).apply(i, Rails::new));

        String signature() {
            var text = new StringBuilder();
            for (var pos : bare) text.append(pos.asLong()).append(',');
            text.append('/');
            for (var pos : fill) text.append(pos.asLong()).append(',');
            return text.toString();
        }
    }

    public record Plot(BlockPos origin, Rotation rotation, int area, int spanX, int spanZ, int lift, boolean sealFluids,
                       Optional<CavernShaft> shaft, Optional<Rails> rails) {
        static final Codec<Plot> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("origin").forGetter(Plot::origin),
                Rotation.CODEC.fieldOf("rotation").forGetter(Plot::rotation),
                Codec.INT.fieldOf("hall_area").forGetter(Plot::area),
                Codec.INT.fieldOf("span_x").forGetter(Plot::spanX),
                Codec.INT.fieldOf("span_z").forGetter(Plot::spanZ),
                Codec.intRange(0, 128).optionalFieldOf("stair_lift", 0).forGetter(Plot::lift),
                Codec.BOOL.optionalFieldOf("seal_fluids", false).forGetter(Plot::sealFluids),
                CavernShaft.CODEC.optionalFieldOf("shaft").forGetter(Plot::shaft),
                Rails.CODEC.optionalFieldOf("rails").forGetter(Plot::rails)
        ).apply(i, Plot::new));

        Plot(BlockPos origin, Rotation rotation, int area, int spanX, int spanZ, int lift, boolean sealFluids) {
            this(origin, rotation, area, spanX, spanZ, lift, sealFluids, Optional.empty());
        }

        Plot(BlockPos origin, Rotation rotation, int area, int spanX, int spanZ, int lift, boolean sealFluids,
             Optional<CavernShaft> shaft) {
            this(origin, rotation, area, spanX, spanZ, lift, sealFluids, shaft, Optional.empty());
        }

        Plot with(Optional<CavernShaft> shaft) {
            return new Plot(origin, rotation, area, spanX, spanZ, lift, sealFluids, shaft, rails);
        }

        Plot with(Rails rails) {
            return new Plot(origin, rotation, area, spanX, spanZ, lift, sealFluids, shaft, Optional.of(rails));
        }

        BlockPos at(BlockPos local) { return origin.offset(local.rotate(rotation)); }

        Tier tier(CavernTemplate def) {
            if (sealFluids) return Tier.SEALED;
            return area >= def.requiredArea ? Tier.STANDARD : Tier.REDUCED;
        }

        BoundingBox volume(CavernTemplate def) {
            var b = def.bounds;
            int pad = sealFluids ? 1 : 0;
            return BoundingBox.fromCorners(at(new BlockPos(b.minX() - pad, -def.drop, b.minZ() - pad)),
                    at(new BlockPos(b.maxX() + pad, def.rise, b.maxZ() + pad)));
        }
    }

    public record Selection(Optional<Plot> plot, int attempted, int surveyed, boolean shelves, String hash) {
        public static final Codec<Selection> CODEC = RecordCodecBuilder.create(i -> i.group(
                Plot.CODEC.optionalFieldOf("plot").forGetter(Selection::plot),
                Codec.intRange(0, 4096).fieldOf("attempted").forGetter(Selection::attempted),
                Codec.intRange(0, 32).fieldOf("surveyed").forGetter(Selection::surveyed),
                Codec.BOOL.optionalFieldOf("surveyed_shelves", false).forGetter(Selection::shelves),
                Codec.STRING.fieldOf("hash").forGetter(Selection::hash)
        ).apply(i, Selection::new));

        static Selection create(WorldPlan world, RoadLayout roads, Optional<Plot> plot, int attempted, int surveyed) {
            return signed(world, roads, plot, attempted, surveyed, true);
        }

        private static Selection signed(WorldPlan world, RoadLayout roads, Optional<Plot> plot,
                                        int attempted, int surveyed, boolean shelves) {
            String signature = world.fingerprint() + ":" + roads.hash() + ":" + world.rules().starterMine.hash
                    + ":" + attempted + ":" + surveyed + ":" + plot.map(p -> p.origin().asLong() + ":"
                    + p.rotation().name() + ":" + p.area() + ":" + p.spanX() + ":" + p.spanZ()).orElse("-");
            if (shelves) signature += ":" + world.rules().starterMine.cavern.shelfHash + ":"
                    + plot.map(p -> p.lift() + ":" + p.sealFluids() + ":" + p.shaft()
                            + p.rails().map(r -> ":" + r.signature()).orElse("")).orElse("-");
            return new Selection(plot, attempted, surveyed, shelves, WorldPlanRules.sha256(signature));
        }

        void validate(WorldPlan world, RoadLayout roads, StarterMineGeneration mines) {
            var def = world.rules().starterMine.cavern;
            if (!equals(signed(world, roads, plot, attempted, surveyed, shelves)) || attempted > def.attempts
                    || surveyed > Math.min(attempted, def.surveys))
                throw new IllegalArgumentException("东荒矿场存档与世界、道路或资源不一致");
            plot.ifPresent(p -> {
                int width = def.hallRadius * 2 + 1;
                int floor = p.at(def.descent(p.lift).exit()).getY();
                if ((!shelves && (p.lift != 0 || p.sealFluids)) || surveyed == 0 || floor < def.minFloor || floor > def.maxFloor
                        || p.spanX < def.span || p.spanZ < def.span || p.spanX > width || p.spanZ > width
                        || p.area < (shelves ? def.fallbackArea : def.requiredArea) || p.area > p.spanX * p.spanZ
                        || !CavernPlanner.available(world, roads, mines, p.volume(def)))
                    throw new IllegalArgumentException("东荒矿场存档的洞厅或占地不合法");
                p.shaft().ifPresent(s -> {
                    var shafts = world.rules().starterMine.shaft.template;
                    s.validate(def, shafts);
                    if (!CavernShaft.available(world, roads, mines, shafts, s.frame(p))
                            || !CavernShaft.covered(world, mines, s.build(def, shafts), s.frame(p)))
                        throw new IllegalArgumentException("东荒矿场存档的竖井占地不合法");
                });
            });
        }
    }

    static final class Slice {
        final List<CavernTemplate.Cell> cells = new ArrayList<>();
        final List<CavernTemplate.Anchor> anchors = new ArrayList<>();
        final List<BlockPos> seal = new ArrayList<>();
        final List<BlockPos> fill = new ArrayList<>();
    }

    final CavernTemplate template;
    final List<String> palette;
    private final CavernTemplate.Descent descent;
    private final Plot plot;
    private final BoundingBox volume;
    private final Map<Long, Slice> slices = new HashMap<>();
    private final LongOpenHashSet reserved = new LongOpenHashSet();

    final MineShaft shaft;
    final MineShaftPlacement.Frame frame;
    private final List<BoundingBox> shaftBounds;

    CavernSite(CavernTemplate template, MineShaftTemplate shafts, Plot plot) {
        this.template = template;
        this.plot = plot;
        descent = template.descent(plot.lift());
        volume = plot.volume(template);
        reserved.add(bottomExit().below().asLong());
        var cells = descent.cells();
        if (plot.rails().isPresent()) {
            var fitted = CavernRails.dress(template, descent, plot.rails().get());
            cells = fitted.cells();
            palette = fitted.palette();
            for (var local : plot.rails().get().fill()) {
                var pos = plot.at(local);
                part(pos).fill.add(pos);
                reserved.add(pos.asLong());
            }
        } else palette = template.palette;
        for (var cell : cells) {
            var pos = plot.at(cell.pos());
            part(pos).cells.add(new CavernTemplate.Cell(pos, cell.palette()));
            reserved.add(pos.asLong());
        }
        if (plot.sealFluids()) {
            for (var cell : descent.cells()) reserveBoundary(plot.at(cell.pos()));
            reserveBoundary(bottomExit().below());
        }
        for (var anchor : descent.anchors()) {
            var pos = plot.at(anchor.start());
            part(pos).anchors.add(new CavernTemplate.Anchor(pos, anchor.step()));
            for (int y = pos.getY(); y >= volume.minY() && y <= volume.maxY(); y += anchor.step())
                reserved.add(BlockPos.asLong(pos.getX(), y, pos.getZ()));
        }
        shaft = plot.shaft().map(s -> s.build(template, shafts)).orElse(null);
        frame = plot.shaft().map(s -> s.frame(plot)).orElse(null);
        shaftBounds = shaft == null ? List.of()
                : Stream.concat(Stream.of(CavernShaft.pad(shafts, frame)),
                        shaft.bounds().stream().map(b -> CavernShaft.world(b, frame))).toList();
    }

    /** 封边分派给邻格所属区块。只登记施工边界，实际放置时再判断是否有流体。 */
    private void reserveBoundary(BlockPos pos) {
        for (var direction : Direction.values()) {
            var next = pos.relative(direction);
            if (reserved.add(next.asLong())) part(next).seal.add(next);
        }
    }

    private Slice part(BlockPos pos) {
        return slices.computeIfAbsent(ChunkPos.asLong(pos), ignored -> new Slice());
    }

    Slice slice(ChunkPos chunk) { return slices.get(chunk.toLong()); }
    public String name() { return template.name; }
    public Plot plot() { return plot; }
    public Tier tier() { return plot.tier(template); }
    public BoundingBox bounds() { return plot.volume(template); }
    public BlockPos arrival() { return plot.at(template.arrival); }
    public BlockPos waystone() { return plot.at(template.waystone); }
    public BlockPos bottomExit() { return plot.at(descent.exit()); }
    public Direction facing() { return plot.rotation().rotate(Direction.NORTH); }

    /** 井口平地连同坡边；没有竖井时为空。 */
    public Optional<BoundingBox> pad() { return shaftBounds.stream().findFirst(); }
    public Optional<BlockPos> shaftHead() { return Optional.ofNullable(frame).map(f -> f.at(shaft.entrance())); }
    /** 各层脚面的世界高度，自上而下。 */
    public List<Integer> shaftLevels() {
        return shaft == null ? List.of() : shaft.levels.stream().map(y -> frame.origin().getY() + y).toList();
    }

    boolean reserved(int x, int y, int z) {
        if (volume.isInside(x, y, z) && reserved.contains(BlockPos.asLong(x, y, z))) return true;
        if (shaft == null) return false;
        if (shaftBounds.getFirst().isInside(x, y, z)) return true;
        if (shaftBounds.stream().noneMatch(b -> b.isInside(x, y, z))) return false;
        var at = frame.local(x, y, z);
        return shaft.contains(at.getX(), at.getY(), at.getZ());
    }

    boolean intersects(int x0, int y0, int z0, int x1, int y1, int z1) {
        return meets(volume, x0, y0, z0, x1, y1, z1)
                || shaftBounds.stream().anyMatch(b -> meets(b, x0, y0, z0, x1, y1, z1));
    }

    private static boolean meets(BoundingBox box, int x0, int y0, int z0, int x1, int y1, int z1) {
        return box.intersects(x0, z0, x1, z1) && y0 <= box.maxY() && y1 >= box.minY();
    }
}
