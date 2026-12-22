package com.example.yuanxian.worldplan.mine;

import com.example.yuanxian.worldplan.mine.MineShaftTemplate.Cell;
import com.example.yuanxian.worldplan.mine.MineShaftTemplate.Design;
import com.example.yuanxian.worldplan.mine.MineShaftTemplate.Lane;
import com.example.yuanxian.worldplan.mine.MineShaftTemplate.Mode;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * 一座拼好的下行竖井。井心在原点，井口脚面为 0，向下为负。
 * 回折木梯绕井心下行，每段下降不超过一边的长度。两层之间总是奇数段，因此各层到达面都在南北两侧，东西马头门保持平整。
 */
public final class MineShaft {
    private static final int MODE_BITS = 3;
    private static final String[] RISE = {"step_west", "step_north", "step_east", "step_south"};

    /** 大矿洞额外接出的两条长巷。offset 是旧巷端头相对井心的横向距离。 */
    record Reach(int window, boolean open, int link, int offset) {}

    final MineShaftTemplate template;
    /** 各层脚面，自上而下。 */
    final List<Integer> levels;
    final int half;
    private final Design design;
    private final Reach reach;
    private final Long2IntOpenHashMap cells = new Long2IntOpenHashMap();
    private final List<int[]> parts = new ArrayList<>();

    private MineShaft(MineShaftTemplate template, Design design, List<Integer> depths, Reach reach) {
        this.template = template;
        this.design = design;
        this.reach = reach;
        half = design.half();
        levels = depths.stream().map(d -> -d).toList();
        cells.defaultReturnValue(-1);
        part();
        well();
        for (int i = 0; i < design.levels().size(); i++) {
            mouth(levels.get(i), 1);
            mouth(levels.get(i), -1);
        }
        if (reach != null) mouth(bottom(), -1);
        int bucket = levels.get(design.bucketLevel()) + design.bucketAbove();
        set(0, bucket, 0, "bucket");
        box(0, 0, bucket + 1, 5, 0, 0, "chain");
        part();
        add(design.head(), 0, 0, 0);
        for (int i = 0; i < design.levels().size(); i++) {
            part();
            add(design.levels().get(i).cells(), 0, levels.get(i), 0);
        }
        if (reach != null) {
            window();
            link();
        }
        seal();
    }

    static MineShaft surface(MineShaftTemplate template) {
        return new MineShaft(template, template.surface, template.depths, null);
    }

    static MineShaft great(MineShaftTemplate template, List<Integer> depths, Reach reach) {
        return new MineShaft(template, template.great, depths, reach);
    }

    int bottom() { return levels.getLast(); }
    int lowest() { return bottom() - 5; }
    BlockPos entrance() { return new BlockPos(0, 0, half + 6); }

    // ---- 井身 ----
    private void well() {
        int wall = half + 4, n = 2 * (half + 1) + 1, base = bottom(), r = half + 1;
        box(1 - wall, wall - 1, base, 3, 1 - wall, wall - 1, "air");
        for (int y = base - 1; y < 0; y++)
            for (int a = -wall; a <= wall; a++)
                for (int[] at : new int[][]{{a, -wall}, {a, wall}, {-wall, a}, {wall, a}})
                    put(at[0], y, at[1], Mode.WALL, 0);
        for (int x : new int[]{-r, r}) for (int z : new int[]{-r, r}) box(x, x, base - 1, -1, z, z, "post");

        int side = 0, y = 0;
        station(0, side, true, false);
        for (int target : levels) {
            int drop = y - target, flights = Math.ceilDiv(drop, n);
            flights += 1 - flights % 2;
            station(target, (side + flights - 1) % 4, false, target == base);
            for (int k = 0; k < flights; k++) {
                int down = drop / flights + (k < drop % flights ? 1 : 0);
                flight(side, y, down, n);
                y -= down;
                if (k + 1 == flights) break;
                corner(side, y);
                side = (side + 1) % 4;
            }
        }
        // 横撑嵌进井壁，不占踏步。
        for (int h = base + 5; h < -2; h += 7)
            for (int a = -wall; a <= wall; a++) {
                for (int z : new int[]{-wall, wall}) set(a, h, z, "beam_x");
                for (int x : new int[]{-wall, wall}) set(x, h, a, "beam_z");
            }
        // 井底水窝接住掉下来的人。
        box(-r, r, base - 5, base - 1, -r, r, "brick");
        box(-half, half, base - 4, base - 1, -half, half, "water");
        for (int x : new int[]{-r, r}) for (int z : new int[]{-r, r}) set(x, base - 1, z, "post");
        for (int i = half; i <= half + 2; i++) {
            var at = side((side + 2) % 4, i, 0);
            set(at.getX(), base, at.getZ(), "air");
        }
    }

    /** s 为所在边，i 沿下行方向，j 为 0 护栏、1 至 2 踏步。 */
    private BlockPos side(int s, int i, int j) {
        int a = i - half - 1, b = half + 1 + j;
        return switch (s) {
            case 0 -> new BlockPos(a, 0, -b);
            case 1 -> new BlockPos(b, 0, a);
            case 2 -> new BlockPos(-a, 0, b);
            default -> new BlockPos(-b, 0, -a);
        };
    }

    private void flight(int s, int y, int drop, int n) {
        for (int i = 0; i < n; i++) {
            int down = Math.max(0, i - (n - drop) + 1);
            for (int j = 1; j <= 2; j++) {
                var at = side(s, i, j);
                if (down > 0) {
                    set(at.getX(), y - down, at.getZ(), RISE[s]);
                    set(at.getX(), y - down - 1, at.getZ(), "sill");
                } else set(at.getX(), y - 1, at.getZ(), "plank");
            }
            var at = side(s, i, 0);
            if (Math.abs(at.getX()) == Math.abs(at.getZ())) continue;
            int h = down > 0 ? y - down : y - 1;
            set(at.getX(), h, at.getZ(), down > 0 ? "post" : s % 2 == 0 ? "beam_x" : "beam_z");
            set(at.getX(), h + 1, at.getZ(), "fence");
        }
    }

    private void corner(int s, int y) {
        int sx = s < 2 ? 1 : -1, sz = s == 1 || s == 2 ? 1 : -1;
        for (int a = half + 2; a <= half + 3; a++)
            for (int b = half + 2; b <= half + 3; b++) set(sx * a, y - 1, sz * b, "plank");
        for (int a = half + 2; a <= half + 3; a++) set(sx * a, y - 2, sz * (half + 2), "beam_x");
        light(sx * (half + 3), y, sz * (half + 3));
    }

    /** 到达面铺满三边，剩下一边留给到达的木梯。 */
    private void station(int y, int arrive, boolean ground, boolean bottom) {
        int n = 2 * (half + 1) + 1;
        String deck = bottom ? "brick" : "plank";
        for (int s = 0; s < 4; s++) {
            int sx = s < 2 ? 1 : -1, sz = s == 1 || s == 2 ? 1 : -1;
            for (int a = half + 2; a <= half + 3; a++)
                for (int b = half + 2; b <= half + 3; b++) set(sx * a, y - 1, sz * b, deck);
            if (!ground) light(sx * (half + 3), y, sz * (half + 3));
            if (s == arrive && !bottom) continue;
            for (int i = 0; i < n; i++) for (int j = 0; j <= 2; j++) {
                var at = side(s, i, j);
                if (j > 0) set(at.getX(), y - 1, at.getZ(), deck);
                else if (Math.abs(at.getX()) != Math.abs(at.getZ())) {
                    set(at.getX(), y - 1, at.getZ(), bottom ? "brick" : s % 2 == 0 ? "beam_x" : "beam_z");
                    set(at.getX(), y, at.getZ(), "fence");
                }
            }
        }
    }

    private void light(int x, int y, int z) {
        set(x, y, z, "post");
        set(x, y + 1, z, "lantern");
    }

    private void mouth(int y, int sign) {
        int x = sign * (half + 4);
        box(x, x, y, y + 3, -2, 2, "air");
        for (int z = -2; z <= 2; z++) put(x, y - 1, z, Mode.FLOOR, 0);
        for (int z : new int[]{-3, 3}) box(x, x, y, y + 3, z, z, "post");
        box(x, x, y + 4, y + 4, -3, 3, "beam_z");
        set(x, y + 3, -2, "bracket_north");
        set(x, y + 3, 2, "bracket_south");
    }

    // ---- 横向矿道 ----
    /** 沿途遇到天然洞时停在洞口架平台，否则收成开采面。 */
    private void window() {
        part();
        var spec = template.window;
        int y = levels.get(spec.level());
        cut(spec.lane(), reach.window(), y, i -> 0);
        add(reach.open() ? spec.platform() : spec.face(), -design.reach() - reach.window(), y,
                spec.lane().shift().get(reach.window() - 1));
    }

    /** 联络巷逐格侧移到旧巷端头，再拆掉端头的护栏。 */
    private void link() {
        part();
        int length = reach.link(), y = bottom();
        cut(template.link, length, y, i -> drift(i, length, reach.offset()));
        for (int z = -2; z <= 2; z++) set(-design.reach() - length, y, reach.offset() + z, "air");
    }

    static int drift(int i, int length, int offset) {
        return (int) Math.round(offset * Math.clamp((i - 2) / (length - 5.0), 0, 1));
    }

    private void cut(Lane lane, int length, int y, java.util.function.IntUnaryOperator shift) {
        for (var cell : lane.cells()) {
            int i = -cell.pos().getX() - design.reach();
            if (i < length) add(cell, 0, y, shift.applyAsInt(Math.max(0, i)));
        }
    }

    private void add(List<Cell> source, int dx, int dy, int dz) {
        for (var cell : source) add(cell, dx, dy, dz);
    }

    private void add(Cell cell, int dx, int dy, int dz) {
        var pos = cell.pos();
        put(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz, cell.mode(), cell.state() + 1);
    }

    // ---- 登记 ----
    private void part() {
        parts.add(new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE,
                Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE});
    }

    private void set(int x, int y, int z, String name) {
        put(x, y, z, name.equals("air") ? Mode.AIR : Mode.SET, template.part(name) + 1);
    }

    private void box(int x0, int x1, int y0, int y1, int z0, int z1, String name) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = y0; y <= y1; y++) set(x, y, z, name);
    }

    /** 岩面和底板只补空位，不改已经定好的构件。state 为 0 时保留原岩。 */
    private void put(int x, int y, int z, Mode mode, int state) {
        long key = BlockPos.asLong(x, y, z);
        if (mode.ordinal() >= Mode.SKIN.ordinal() && cells.containsKey(key)) return;
        cells.put(key, mode.ordinal() | state << MODE_BITS);
        int[] b = parts.getLast();
        b[0] = Math.min(b[0], x); b[1] = Math.min(b[1], y); b[2] = Math.min(b[2], z);
        b[3] = Math.max(b[3], x); b[4] = Math.max(b[4], y); b[5] = Math.max(b[5], z);
    }

    /** 空腔和不满格的构件外侧全部登记成岩面，世界里若是流体就砌石封住。水沟四周必须是实的。 */
    private void seal() {
        int water = template.part("water") + 1;
        for (long at : cells.keySet().toLongArray()) {
            var pos = BlockPos.of(at);
            int cell = cells.get(at), state = cell >> MODE_BITS;
            Mode mode = mode(cell);
            if (pos.getY() >= 0 || mode.ordinal() >= Mode.SKIN.ordinal() || mode == Mode.SET && template.full(state - 1)) continue;
            for (var dir : Direction.values()) {
                var next = pos.relative(dir);
                long key = next.asLong();
                int old = cells.get(key);
                if (state == water && dir != Direction.UP) {
                    if (old < 0 || mode(old) == Mode.SKIN || mode(old) == Mode.FLOOR)
                        cells.put(key, Mode.WALL.ordinal() | Math.max(0, old >> MODE_BITS) << MODE_BITS);
                } else if (old < 0) {
                    boolean floor = dir == Direction.DOWN && levels.contains(pos.getY());
                    cells.put(key, (floor ? Mode.FLOOR : Mode.SKIN).ordinal());
                }
            }
        }
    }

    // ---- 读取 ----
    static Mode mode(int cell) { return Mode.values()[cell & (1 << MODE_BITS) - 1]; }
    /** 没有指定材料的岩面返回 -1。 */
    static int state(int cell) { return (cell >> MODE_BITS) - 1; }

    Long2IntMap cells() { return cells; }
    boolean contains(int x, int y, int z) { return cells.containsKey(BlockPos.asLong(x, y, z)); }
    boolean open(int x, int y, int z) {
        int cell = cells.get(BlockPos.asLong(x, y, z));
        return cell >= 0 && mode(cell) == Mode.AIR;
    }

    /** 依次为井身、井楼、各层矿道和长巷的外框，含一格岩面。 */
    List<BoundingBox> bounds() {
        return parts.stream().map(b -> new BoundingBox(b[0] - 1, b[1] - 1, b[2] - 1, b[3] + 1, b[4] + 1, b[5] + 1)).toList();
    }
}
