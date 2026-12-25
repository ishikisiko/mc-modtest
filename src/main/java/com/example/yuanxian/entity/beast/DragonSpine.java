package com.example.yuanxian.entity.beast;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/** 龙头走过的折线按弧长重采样。四种鳞片共用 56 个骨节锚点，尾端逐渐收窄。 */
public final class DragonSpine {
    private static final List<List<Double>> REST = SkyBattleRules.get().spine();
    public static final int COUNT = REST.size();
    private static final double QUANTIZATION = 128;
    private final Vec3[] current = new Vec3[COUNT], previous = new Vec3[COUNT];
    private final Vec3[] rest = new Vec3[COUNT];
    private final double[] along = new double[COUNT];
    private final Deque<Vec3> trail = new ArrayDeque<>();
    private Vec3 lastHead;

    DragonSpine() {
        for (int i = 0; i < COUNT; i++) {
            rest[i] = SkyBattleRules.vector(REST.get(i));
            along[i] = i == 0 ? rest[i].length() : along[i - 1] + rest[i].distanceTo(rest[i - 1]);
        }
    }

    public static double scale(int index) { return REST.get(index).get(3); }

    public Vec3 point(int index, float partial) {
        if (current[index] == null) return Vec3.ZERO;
        return previous[index].lerp(current[index], partial);
    }

    public Vec3 forward(int index, float partial) {
        return point(Math.max(0, index - 1), partial).subtract(point(Math.min(COUNT - 1, index + 1), partial)).normalize();
    }

    public boolean ready() { return lastHead != null; }

    void advance(Vec3 head, float yaw, boolean resting, double age) {
        boolean reset = lastHead == null || head.distanceToSqr(lastHead) > 24 * 24;
        System.arraycopy(current, 0, previous, 0, COUNT);
        if (reset || resting) {
            trail.clear();
            for (int i = 0; i < COUNT; i++) {
                Vec3 at = rest[i].add(.14 * Math.sin(age * .05 - i * .32), .09 * Math.sin(age * .04 + i * .4), 0);
                Vec3 target = head.add(at.yRot((float) -Math.toRadians(yaw)));
                current[i] = reset ? target : current[i].lerp(target, .12);
                trail.addLast(current[i]);
            }
            if (reset) System.arraycopy(current, 0, previous, 0, COUNT);
        } else {
            if (trail.isEmpty() || trail.getFirst().distanceToSqr(lastHead) > .04) trail.addFirst(lastHead);
            sample(head);
        }
        lastHead = head;
    }

    private void sample(Vec3 head) {
        Vec3 from = head, direction = new Vec3(0, 0, -1);
        double length = 0;
        int next = 0, used = 0;
        for (Vec3 to : trail) {
            used++;
            double span = from.distanceTo(to);
            if (span < 1e-5) continue;
            direction = to.subtract(from).scale(1 / span);
            while (next < COUNT && along[next] <= length + span) {
                current[next] = from.add(direction.scale(along[next] - length));
                next++;
            }
            if (next == COUNT) break;
            length += span;
            from = to;
        }
        while (trail.size() > used) trail.removeLast();
        while (next < COUNT) {
            current[next] = from.add(direction.scale(along[next] - length));
            next++;
        }
    }

    /** 收紧时从头向尾逐渐增加偏移；底端铜罩向笼心合上。 */
    Vec3 coiled(int i, float partial, Vec3 center, double grip) {
        var at = point(i, partial);
        if (grip <= 0) return at;
        double tail = (double) i / (COUNT - 1);
        double squeeze = .30 * Math.min(1, tail * 5);
        Vec3 relative = at.subtract(center);
        Vec3 closed = center.add(relative.multiply(1 - squeeze, 1 - .2 * tail, 1 - squeeze));
        closed = closed.lerp(center.add(0, -SkyBattleRules.get().dragon().coilHeight() / 2, 0),
                HumanBossMotion.smooth(.8, 1, tail));
        return at.lerp(closed, grip);
    }

    /** 新观察者和丢失一段移动的客户端从这一帧恢复，平常按实体位置前进。 */
    CompoundTag checkpoint() {
        int[] points = new int[3 * COUNT];
        for (int i = 0; i < COUNT; i++) {
            Vec3 p = current[i].subtract(lastHead).scale(QUANTIZATION);
            points[i * 3] = (int) Math.round(p.x);
            points[i * 3 + 1] = (int) Math.round(p.y);
            points[i * 3 + 2] = (int) Math.round(p.z);
        }
        var tag = new CompoundTag();
        tag.putDouble("x", lastHead.x);
        tag.putDouble("y", lastHead.y);
        tag.putDouble("z", lastHead.z);
        tag.putIntArray("spine", points);
        return tag;
    }

    void restore(CompoundTag tag) {
        int[] data = tag.getIntArray("spine");
        if (data.length != 3 * COUNT) return;
        Vec3 base = new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"));
        trail.clear();
        for (int i = 0; i < COUNT; i++) {
            Vec3 p = new Vec3(data[i * 3], data[i * 3 + 1], data[i * 3 + 2]).scale(1 / QUANTIZATION);
            previous[i] = current[i] = base.add(p);
            trail.addLast(current[i]);
        }
        lastHead = base;
    }
}
