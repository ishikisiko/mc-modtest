package com.example.yuanxian.entity.beast;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/** 一招的起点、朝向与逐段锁定点。以施放时的坐标系采样，玩家闪身不会平移已发出的预警。 */
public record SkyFlight(Vec3 origin, Vec3 focus, float yaw, List<Vec3> marks) {
    public static final SkyFlight EMPTY = new SkyFlight(Vec3.ZERO, Vec3.ZERO, 0, List.of());

    public SkyFlight {
        marks = List.copyOf(marks);
    }

    public SkyFlight mark(Vec3 target) {
        var next = new ArrayList<>(marks);
        next.add(target);
        return new SkyFlight(origin, focus, yaw, next);
    }

    public Vec3 point(int index) {
        return index < marks.size() ? marks.get(index) : focus;
    }

    public Vec3 offset(double x, double y, double z) {
        return focus.add(new Vec3(x, y, z).yRot((float) -Math.toRadians(yaw)));
    }

    public Vec3 position(SkyBattleRules.Action action, double tick) {
        Vec3 last = origin;
        int time = 0;
        for (var key : action.path()) {
            var next = offset(key.x(), key.y(), key.z());
            if (tick <= key.tick()) {
                double k = HumanBossMotion.fraction(time, key.tick(), tick);
                // 密集的盘飞采样要保持匀速；只在长距离起落时收缓。
                if (key.tick() - time >= 10) k = k * k * (3 - 2 * k);
                return last.lerp(next, k);
            }
            last = next;
            time = key.tick();
        }
        return last;
    }

    public CompoundTag encode() {
        var path = new ArrayList<Vec3>();
        path.add(focus);
        path.addAll(marks);
        return HumanBossMotion.lock(origin, yaw).withPath(path).encode();
    }

    public static SkyFlight decode(CompoundTag tag) {
        var snapshot = HumanBossMotion.decode(tag);
        var path = snapshot.path();
        if (path.isEmpty()) return EMPTY;
        return new SkyFlight(snapshot.origin(), path.getFirst(), snapshot.yaw(), path.subList(1, path.size()));
    }
}
