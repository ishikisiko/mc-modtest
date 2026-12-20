package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.sect.SectLiftPlatform;
import com.example.yuanxian.worldplan.roads.RoadAStar.Point;
import com.example.yuanxian.worldplan.roads.RoadPlan.Cell;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.Direction;

/**
 * u 沿出城方向，v 指向折返平台。两端平路停在楼外，中线只在两个门槛之间走一次明确的换层边。
 * 每个台面有独立标高，楼梯、转台、井道和支撑均从同一份截面恢复，不在投影上铺一条假路。
 */
public record RoadTower(int x, int z, Direction along, int width, int run, int entryY, int exitY, boolean lift) {
    static final Codec<RoadTower> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("x").forGetter(RoadTower::x),
            Codec.INT.fieldOf("z").forGetter(RoadTower::z),
            Direction.CODEC.fieldOf("along").forGetter(RoadTower::along),
            Codec.INT.fieldOf("width").forGetter(RoadTower::width),
            Codec.INT.fieldOf("run").forGetter(RoadTower::run),
            Codec.INT.fieldOf("entry_y").forGetter(RoadTower::entryY),
            Codec.INT.fieldOf("exit_y").forGetter(RoadTower::exitY),
            Codec.BOOL.fieldOf("lift").forGetter(RoadTower::lift)
    ).apply(i, RoadTower::new));

    public RoadTower {
        if (!along.getAxis().isHorizontal() || width < 3 || width > 9 || width % 2 != 1
                || run < 6 || run > 16 || run % 2 != 0 || entryY == exitY
                || Math.min(entryY, exitY) < -58 || Math.max(entryY, exitY) > 312
                || Math.abs(entryY - exitY) % run != 0 || lift && Math.abs(entryY - exitY) > SectLiftPlatform.MAX_RISE)
            throw new IllegalArgumentException("折返阶楼尺寸或标高不合法");
    }

    public Point at(int u, int v) {
        return new Point(x + along.getStepX() * u - along.getStepZ() * v,
                z + along.getStepZ() * u + along.getStepX() * v);
    }
    int u(int px, int pz) { return (px - x) * along.getStepX() + (pz - z) * along.getStepZ(); }
    int v(int px, int pz) { return (pz - z) * along.getStepX() - (px - x) * along.getStepZ(); }
    public int lowY() { return Math.min(entryY, exitY); }
    public int highY() { return Math.max(entryY, exitY); }
    public int levels() { return (highY() - lowY()) / run; }
    int sign() { return Integer.signum(exitY - entryY); }
    int radius() { return width / 2; }
    int front() { return -radius() - 1; }
    int back() { return radius() + run + width + 1; }
    int right() { return 2 * width + 1; }

    public Point entry() { return at(-2 - radius(), 0); }
    public Point exit() { return at(right() + 1 + radius(), 0); }

    /** 里程按梯道中线、两处转台和门外缓冲格计算。升降台不参与步行图。 */
    int walkingLength() {
        int between = width + 1;
        return right() + 3 + 2 * radius() + levels() * 2 * (run + width) + (levels() - 1) * 2 * between;
    }

    boolean door(int u, int v) {
        return (u == -1 || u == right()) && Math.abs(v) <= radius();
    }
    boolean shaft(int u, int v) {
        return lift && Math.abs(u - width) <= 1 && v <= front() - 2 && v >= front() - 4;
    }
    boolean perimeter(int u, int v) {
        return u == -1 || u == right() || v == front() || v == back();
    }

    void columns(Consumer<Cell> visitor) {
        for (int u = -1; u <= right(); u++) {
            int first = lift && Math.abs(u - width) <= 2 ? front() - 5 : front();
            for (int v = first; v <= back(); v++) {
                var p = at(u, v);
                visitor.accept(new Cell(p.x(), p.z(), lowY() * 2, false, 3));
            }
        }
    }

    /** 门槛外一排全宽落脚处，交给平面坡度求解器锁定。 */
    void landings(Consumer<Cell> visitor) {
        for (int v = -radius(); v <= radius(); v++) {
            visitor.accept(tread(-2, v, entryY * 2));
            visitor.accept(tread(right() + 1, v, exitY * 2));
        }
    }

    private Cell tread(int u, int v, int feet2) {
        var p = at(u, v);
        return new Cell(p.x(), p.z(), feet2, false);
    }

    /** 只返回常设步行面；防坠门和可移动轿厢均不算作楼梯。 */
    List<Cell> treads(int u, int v) {
        if (door(u, v)) return List.of(tread(u, v, 2 * (u == -1 ? entryY : exitY)));
        if (v <= front() || perimeter(u, v)) return List.of();
        boolean near = v <= radius();
        boolean far = v > radius() + run;
        if (!near && !far && u == width) return List.of();
        int step = v - radius();
        int offset = near ? 0 : far ? run : u < width ? step : 2 * run + 1 - step;
        var result = new ArrayList<Cell>(levels() + 1);
        for (int n = 0; n < levels() + (near ? 1 : 0); n++)
            result.add(tread(u, v, 2 * entryY + sign() * (2 * run * n + offset)));
        return result;
    }

    /** 每跑半格，转台齐平。逐层检查净空和两个真实接头，不以首尾的投影相邻推断连通。 */
    void validate(RoadRules rules, RoadStairPlanner.Treads road) {
        if (run != rules.engineering.flightRun() || width != rules.width && width != rules.sectSpurs.width()
                || lift && highY() - lowY() < rules.engineering.liftMinRise())
            throw new IllegalArgumentException("阶楼与当前道路配置不一致");
        landings(c -> {
            var actual = road.at(c.x(), c.z());
            if (actual == null || actual.band() >= 2 || actual.feet2() != c.feet2()
                    || actual.cut() != RoadCut.PLAIN || actual.stairFacing() != null)
                throw new IllegalArgumentException("阶楼门槛没有接上完整路幅：" + c);
        });
        for (int u = 0; u < right(); u++) {
            for (int v = front() + 1; v < back(); v++) {
                var floors = treads(u, v);
                for (int i = 1; i < floors.size(); i++)
                    if (Math.abs(floors.get(i).floorY() - floors.get(i - 1).floorY()) <= rules.clearance + 1)
                        throw new IllegalArgumentException("阶楼上下跑净空不足");
            }
        }
        for (int row = 0; row < width; row++) {
            int feet = entryY * 2;
            for (int n = 0; n < levels(); n++) {
                for (int v = radius() + 1; v <= radius() + run; v++)
                    feet = next(feet, treads(row, v).get(n));
                feet = next(feet, treads(width, back() - 1).get(n));
                for (int v = radius() + run; v > radius(); v--)
                    feet = next(feet, treads(width + 1 + row, v).get(n));
                feet = next(feet, treads(width, 0).get(n + 1));
            }
            if (feet != exitY * 2) throw new IllegalArgumentException("阶楼标高没有闭合");
        }
    }
    private static int next(int previous, Cell c) {
        if (Math.abs(previous - c.feet2()) > 1) throw new IllegalArgumentException("阶楼踏步不连续：" + c);
        return c.feet2();
    }
}
