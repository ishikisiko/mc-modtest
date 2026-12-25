package com.example.yuanxian.entity.beast;

import java.util.ArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static com.example.yuanxian.entity.beast.HumanBossMotion.smooth;

/** 晏登真。中央踏脚阶不消耗，其余八阶飞出后各有一份耐久。 */
public final class YanDengzhenEntity extends FinalBossEntity {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("yuanxian", "yan_dengzhen");
    private static final int[] ORDER = {4, 6, 1, 3, 7, 2, 5, 0, 8};
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final SkyBattleRules.Stones STONES = RULES.stones();
    private int sheltered;

    public YanDengzhenEntity(EntityType<? extends YanDengzhenEntity> type, Level level) {
        super(type, level);
        var pieces = new ArrayList<SkyBossPart>();
        pieces.add(new SkyBossPart(this, getBbWidth(), getBbHeight(), -1));
        for (int i = 0; i < 9; i++) pieces.add(new SkyBossPart(this, 1, 1, weakIndex(i)));
        installParts(pieces);
    }

    @Override protected ResourceLocation beastId() { return ID; }
    @Override protected boolean dragon() { return false; }
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.EVOKER_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.STONE_HIT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.ANVIL_BREAK; }
    @Override protected void playWindupSound(BeastMoveDefinition move) {
        playSound(SoundEvents.EVOKER_PREPARE_ATTACK, 2, .7F);
    }

    private static int weakIndex(int i) { return i == 4 ? -1 : i < 4 ? i : i - 1; }
    public boolean present(int i) { return intact(weakIndex(i)); }
    public boolean dropPresent(int lane) { return present(ORDER[lane]); }

    public record Stone(Vec3 center, double scale, double yaw, boolean upright, double blend) {
        public AABB bounds() {
            double width = .36 * scale, depth = .24 * scale, height = .16 * scale;
            if (upright) {
                height = width;
                width = .16 * scale;
            }
            double c = Math.abs(Math.cos(yaw)), s = Math.abs(Math.sin(yaw));
            return new AABB(center, center).inflate(c * width + s * depth, height, s * width + c * depth);
        }
    }

    @Override protected void placeParts() {
        getParts()[0].place(getBoundingBox());
        var move = shownMove().orElse(null);
        double tick = level().isClientSide() ? shownMoveTime(1) : runningMoveTick();
        for (int i = 0; i < 9; i++) {
            var part = getParts()[i + 1];
            Stone stone = move == null ? null : stone(move, i, tick);
            if (stone == null || stone.blend() < .98) part.hide();
            else part.place(stone.bounds());
        }
    }

    @Override public boolean foothold(AABB feet) {
        for (int i = 1; i < getParts().length; i++) {
            var part = getParts()[i];
            if (!part.isPickable()) continue;
            var box = part.getBoundingBox();
            if (box.inflate(0, .3, 0).intersects(feet) && feet.minY >= box.maxY - .55) return true;
        }
        return false;
    }

    /** 按真实部位编号布置；碎掉中间一阶时，其余在途的石阶不能突然换位。 */
    public Stone stone(BeastMoveDefinition move, int index, double tick) {
        if (!present(index) || flight() == SkyFlight.EMPTY) return null;
        int lane = 0;
        while (lane < ORDER.length && ORDER[lane] != index) lane++;
        var action = RULES.action(move);
        double angle = lane * Math.PI / 4 - Math.toRadians(flight().yaw());
        double scale, open, close, k;
        Vec3 point;
        boolean upright = false;
        switch (move.animation()) {
            case "chase" -> {
                if (lane >= action.beats().size()) return null;
                var beat = action.beats().get(lane);
                point = flight().position(action, beat.start());
                open = lane == 0 ? 0 : action.beats().get(lane - 1).start() - STONES.returnTicks();
                close = beat.end() + 3;
                scale = STONES.stairScale();
                k = smooth(open, open + STONES.returnTicks(), tick);
            }
            case "fall" -> {
                if (lane >= STONES.stairCount()) return null;
                var step = action.path().get(lane);
                point = flight().offset(step.x(), step.y(), step.z());
                open = step.tick() - STONES.returnTicks();
                close = step.tick() + STONES.returnTicks() * 2;
                scale = STONES.stairScale();
                k = smooth(open, step.tick() - 1, tick);
            }
            case "rain" -> {
                var beat = action.beats().get(lane);
                if (lane >= flight().marks().size()) return null;
                open = beat.warn();
                close = beat.end() + STONES.returnTicks();
                scale = STONES.dropScale();
                k = smooth(open, beat.start(), tick);
                point = rainPosition(lane, tick);
            }
            case "level" -> {
                if (index == 4) return null;
                upright = true;
                var center = ringCenter(action);
                point = center.add(Math.sin(angle) * STONES.ringRadius(), 0, Math.cos(angle) * STONES.ringRadius());
                scale = STONES.ringScale();
                open = action.first().warn() - STONES.returnTicks() + lane;
                close = action.beats().getLast().end() + lane;
                k = smooth(open, open + STONES.returnTicks(), tick);
            }
            default -> { return null; }
        }
        k *= 1 - smooth(close, close + STONES.returnTicks(), tick);
        if (k <= 0) return null;
        if (!upright) point = point.add(0, -.132 * scale, 0);
        return new Stone(point, scale, angle, upright, k);
    }

    private Vec3 rainPosition(int lane, double tick) {
        var beat = RULES.actions().get("rain").beats().get(lane);
        double t = beat.progress(tick);
        return flight().point(lane).add(0, STONES.dropHeight() * (1 - t*t*t), 0);
    }

    public Vec3 ringCenter(SkyBattleRules.Action action) {
        return flight().position(action, action.first().start()).add(0, 1.1, 0);
    }

    public Vec3 ringNormal(int stage) {
        return stage == 0 ? UP : new Vec3(STONES.tilt(), 1, STONES.tilt()).normalize();
    }

    @Override protected Vec3 destination(BeastMoveDefinition move, SkyBattleRules.Action action, int tick) {
        if (move.animation().equals("fall") && tick >= action.first().start()) {
            var drop = action.first();
            var start = flight().position(action, drop.start());
            var end = flight().point(0);
            if (tick <= drop.end()) return start.lerp(end, drop.progress(tick));
            var rest = action.path().get(action.path().size() - 3);
            double back = smooth(rest.tick(), action.path().getLast().tick(), tick);
            return flight().position(action, tick).add(end.subtract(flight().focus()).scale(1 - back));
        }
        return super.destination(move, action, tick);
    }

    @Override protected Vec3 facing(BeastMoveDefinition move, SkyBattleRules.Action action, int tick, Vec3 before) {
        if (move.animation().equals("level")) {
            if (tick == 0) sheltered = 0;
            double spin = 0;
            for (var beat : action.beats()) spin += 360 * smooth(beat.start() - 5, beat.end(), tick);
            return BeastGeometry.forward((float) (flight().yaw() - spin));
        }
        if (move.animation().equals("chase")) {
            for (var beat : action.beats()) {
                if (tick >= beat.warn() && tick <= beat.end())
                    return flight().position(action, beat.end()).subtract(flight().position(action, beat.start()));
            }
        }
        if (move.animation().equals("cleave")) {
            for (int i = 0; i < action.beats().size(); i++) {
                var beat = action.beats().get(i);
                if (tick >= beat.warn() && tick <= beat.end()) return flight().point(i).subtract(position());
            }
        }
        return super.facing(move, action, tick, before);
    }

    /** 竖劈和横扫分别绕侧轴和竖轴转动；预警扇面也取这条刃线。 */
    public Vec3 blade(Vec3 from, int stage, double t, double reach) {
        Vec3 aim = flight().point(stage).add(0, 1, 0).subtract(from).normalize();
        if (aim.lengthSqr() < .001) aim = BeastGeometry.forward(flight().yaw());
        double angle = (t - .5) * STONES.bladeArc();
        Vec3 side = aim.cross(UP).normalize();
        if (side.lengthSqr() < .001) side = BeastGeometry.forward(flight().yaw() + 90);
        Vec3 across = stage == 0 ? aim.cross(side) : side;
        return from.add(aim.scale(Math.cos(angle) * reach)).add(across.scale(Math.sin(angle) * reach));
    }

    @Override protected void release(BeastMoveDefinition move, SkyBattleRules.Action action, int stage, int tick) {
        var beat = action.beats().get(stage);
        double radius = move.hit().halfWidth();
        if (tick == beat.start()) playSound(SoundEvents.TRIDENT_THUNDER.value(), 1.6F, 1.45F);
        switch (move.animation()) {
            case "chase" -> sweep(move, previousFeet.add(0, 1.45, 0), position().add(0, 1.45, 0), radius, true);
            case "rain" -> {
                if (dropPresent(stage)) sweep(move, rainPosition(stage, tick - 1), rainPosition(stage, tick), radius, false);
            }
            case "cleave" -> {
                var from = position().add(0, 2, 0);
                // 一刻之间的刀尖也要连续，避免远处目标从两次采样间穿过。
                int slices = (int) Math.ceil(STONES.bladeArc() * move.hit().far() / (beat.end() - beat.start()) / radius);
                for (int i = 1; i <= slices; i++) {
                    double t = beat.progress(tick - 1 + (double) i / slices);
                    sweep(move, from, blade(from, stage, t, move.hit().far()), radius, false);
                }
            }
            case "level" -> wave(move, action, stage, tick);
            case "fall" -> {
                sweep(move, previousFeet.add(0, 1, 0), position().add(0, 1, 0), radius, true);
                if (tick == beat.end()) {
                    Vec3 at = position().add(0, 1, 0);
                    double reach = move.hit().far();
                    hit(move, new AABB(at, at).inflate(reach), at, false, box -> box.distanceToSqr(at) <= reach * reach);
                    playSound(SoundEvents.GENERIC_EXPLODE.value(), 2, .8F);
                }
            }
        }
    }

    private void wave(BeastMoveDefinition move, SkyBattleRules.Action action, int stage, int tick) {
        var beat = action.beats().get(stage);
        var center = ringCenter(action);
        var normal = ringNormal(stage);
        double radius = beat.progress(tick) * move.hit().far();
        double previous = beat.progress(tick - 1) * move.hit().far();
        double width = move.hit().halfWidth();
        double span = radius + width;
        hit(move, new AABB(center, center).inflate(span), center, false, box -> {
            Vec3 delta = box.getCenter().subtract(center);
            double height = delta.dot(normal);
            if (Math.abs(height) > width + box.getYsize() * .5) return false;
            double r = delta.subtract(normal.scale(height)).length();
            if (r < previous - width || r > span) return false;
            if (stage == 0 && r > STONES.ringRadius()) {
                for (int i = 0; i < 9; i++) {
                    if (i == 4) continue;
                    var stone = getParts()[i + 1];
                    int bit = 1 << weakIndex(i);
                    if (!stone.isPickable() && (sheltered & bit) == 0) continue;
                    double angle = laneAngle(i) - Math.toRadians(flight().yaw());
                    var cover = center.add(Math.sin(angle) * STONES.ringRadius(), 0, Math.cos(angle) * STONES.ringRadius());
                    if (center.add(delta.normalize().scale(STONES.ringRadius())).distanceTo(cover) < STONES.coverRadius()) {
                        sheltered |= bit;
                        return false;
                    }
                }
            }
            return true;
        });
        for (int i = 0; i < 8; i++) if ((sheltered & 1 << i) != 0) breakPart(i);
    }

    private static double laneAngle(int index) {
        for (int lane = 0; lane < ORDER.length; lane++) if (ORDER[lane] == index) return lane * Math.PI / 4;
        throw new IllegalArgumentException("无效石阶编号");
    }
}
