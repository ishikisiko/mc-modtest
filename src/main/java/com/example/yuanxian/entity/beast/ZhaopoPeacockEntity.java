package com.example.yuanxian.entity.beast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 一轮里三次脚印各自独立锁定。金翎遮挡羽雨和回收时使用同一个世界坐标。 */
public final class ZhaopoPeacockEntity extends NascentBossEntity {
    private static final NascentRules.Plume PLUME = RULES.plume();
    private final Set<Integer> recalledHits = new HashSet<>();
    private Vec3 takeoff;
    private Vec3 slide = Vec3.ZERO;

    public ZhaopoPeacockEntity(EntityType<? extends ZhaopoPeacockEntity> type, Level level) {
        super(type, level, PLUME.count(), (float) PLUME.coverWidth(), (float) PLUME.height());
    }

    public boolean displaying() { return shownMove().filter(m -> m.animation().equals("fan")).isPresent(); }
    @Override protected boolean prefersMove(BeastMoveDefinition move, LivingEntity target) {
        return move.animation().equals("fan");
    }

    @Override protected String status() {
        if (!displaying()) return isMoveShown() ? "" : "照魄";
        if (runningMoveTick() >= PLUME.recallAt()) return "收翎";
        if (runningMoveTick() >= PLUME.slideAt()) return "羽雨";
        return "开屏记步";
    }

    @Override protected void playWindupSound(BeastMoveDefinition move) {
        playSound(move.animation().equals("fan") ? SoundEvents.PHANTOM_SWOOP : SoundEvents.ENDER_DRAGON_FLAP, 1.5F, 1.35F);
    }

    @Override protected void onMoveTick(BeastMoveDefinition move, int tick) {
        if (!move.animation().equals("fan")) return;
        if (tick == 0) {
            takeoff = position();
            slide = Vec3.ZERO;
            setNoGravity(true);
            recalledHits.clear();
        }
        takeMovement();
        if (tick <= move.turnLockTick()) {
            double t = (tick + 1.) / (move.turnLockTick() + 1.);
            move(MoverType.SELF, new Vec3(0, takeoff.y + t * PLUME.hover() - getY(), 0));
        }
        int first = move.turnLockTick();
        if (tick >= first && (tick - first) % PLUME.interval() == 0 && marks().size() < PLUME.count()) {
            LivingEntity target = getTarget();
            Vec3 feet = target != null && isVictim(target, target) ? target.position() : lockedAimPoint();
            var next = new ArrayList<>(marks());
            next.add(new Mark(feet, floor(feet), tick + PLUME.fallTicks()));
            marks(next);
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 2, .72F + .23F * next.size());
        }
        if (marks().isEmpty()) return;
        // 侧掠结束即停住，最后一个脚印和羽雨方向对所有人保持不变。
        if (tick == PLUME.slideAt() && getHealth() <= getMaxHealth() * PLUME.secondPhase()) chooseFlank();
        if (tick >= PLUME.slideAt() && tick < PLUME.slideAt() + PLUME.slideTicks())
            move(MoverType.SELF, slide.scale(1. / PLUME.slideTicks()));
        if (tick < PLUME.rainAt()) {
            Vec3 delta = marks().getLast().end().subtract(position());
            redirectMove(BeastGeometry.yawToward(delta.x, delta.z));
        }
        if (tick == PLUME.rainAt() - PLUME.rainWarning())
            playSound(SoundEvents.ENDER_DRAGON_FLAP, 2, .68F);
        if (tick > move.activeTicks().last()) {
            double remaining = move.totalTicks() - tick;
            double feet = floor(position()).y;
            move(MoverType.SELF, new Vec3(0, (feet - getY()) / remaining, 0));
        }
    }

    private void chooseFlank() {
        Vec3 across = BeastGeometry.forward(lockedMoveYaw() + 90);
        for (int side : new int[]{1, -1}) {
            Vec3 path = across.scale(PLUME.slide() * side);
            Vec3 destination = position().add(path);
            if (!level().noCollision(this, getBoundingBox().expandTowards(path))) continue;
            if (Math.abs(floor(destination).y - takeoff.y) > PLUME.hover()) continue;
            slide = path;
            playSound(SoundEvents.PHANTOM_SWOOP, 2, .85F);
            return;
        }
    }

    /** 重叠的脚印仍会落羽，但不会额外生成掩体、弱点和收翎伤害。 */
    public boolean unique(int index) {
        Vec3 point = marks().get(index).end();
        for (int i = 0; i < index; i++) {
            if (marks().get(i).end().distanceToSqr(point) < Mth.square(PLUME.overlap()) && unique(i)) return false;
        }
        return true;
    }

    public Vec3 feather(int index, double tick) {
        Vec3 root = marks().get(index).end();
        if (tick < PLUME.pullAt(index)) return root;
        double t = Mth.clamp((tick - PLUME.pullAt(index)) / PLUME.recallTravel(), 0, 1);
        return root.lerp(new Vec3(getX(), root.y, getZ()), t);
    }

    public Vec3 origin() { return position().add(0, getBbHeight() * .4, 0); }

    public Vec3 intercept(Vec3 end) {
        Vec3 first = end;
        Vec3 start = origin();
        for (int i = 0; i < marks().size(); i++) {
            if (!unique(i)) continue;
            Vec3 at = marks().get(i).end();
            var post = new AABB(at, at.add(0, PLUME.height(), 0)).inflate(PLUME.coverWidth() * .5, 0, PLUME.coverWidth() * .5);
            if (!post.contains(end)) first = post.clip(start, first).orElse(first);
        }
        return first;
    }

    @Override protected void strike(BeastMoveDefinition move, LivingEntity target) {
        if (!move.animation().equals("fan")) {
            super.strike(move, target);
            return;
        }
        int tick = runningMoveTick();
        for (int i = 0; i < marks().size(); i++) {
            Mark mark = marks().get(i);
            if (tick == mark.tick()) fall(move, mark);
            if (tick >= PLUME.pullAt(i) && tick < PLUME.pullAt(i) + PLUME.recallTravel() && unique(i))
                recall(move, i, tick);
        }
        if (tick >= PLUME.rainAt() && tick < PLUME.recallAt() && (tick - PLUME.rainAt()) % PLUME.rainInterval() == 0)
            rain(move);
    }

    private void fall(BeastMoveDefinition move, Mark mark) {
        double radius = move.hit().halfWidth();
        Vec3 top = mark.at().add(0, PLUME.height(), 0);
        AABB column = new AABB(mark.end(), top).inflate(radius, .12, radius);
        playSound(SoundEvents.TRIDENT_HIT_GROUND, 2, .85F);
        for (LivingEntity enemy : enemies(column)) {
            var delta = enemy.position().subtract(mark.end());
            if (delta.horizontalDistanceSqr() <= Mth.square(radius + enemy.getBbWidth() * .5))
                ranged(move, enemy, top, PLUME.fallPower());
        }
    }

    private void rain(BeastMoveDefinition move) {
        Vec3 start = origin();
        Vec3 direction = BeastGeometry.forward(lockedMoveYaw());
        double distance = move.useRange().maximum();
        double cutoff = Math.cos(Math.toRadians(PLUME.angle() * .5));
        playSound(SoundEvents.CROSSBOW_SHOOT, 2, .75F);
        for (LivingEntity enemy : enemies(getBoundingBox().inflate(distance))) {
            Vec3 point = enemy.getBoundingBox().getCenter();
            Vec3 delta = point.subtract(start);
            if (delta.lengthSqr() > Mth.square(distance) || delta.multiply(1, 0, 1).normalize().dot(direction) < cutoff
                    || !intercept(point).equals(point)) continue;
            ranged(move, enemy, start, move.damageMultiplier());
        }
    }

    private void recall(BeastMoveDefinition move, int index, int tick) {
        Vec3 from = feather(index, tick);
        Vec3 to = feather(index, tick + 1);
        if (tick == PLUME.pullAt(index)) playSound(SoundEvents.TRIDENT_RETURN, 2, 1.1F);
        double width = PLUME.recallWidth();
        for (LivingEntity enemy : enemies(new AABB(from, to).inflate(width))) {
            if (recalledHits.contains(enemy.getId())) continue;
            var box = enemy.getBoundingBox().inflate(width);
            if (!box.contains(from) && box.clip(from, to).isEmpty()) continue;
            recalledHits.add(enemy.getId());
            ranged(move, enemy, from.add(0, .45, 0), PLUME.recallPower());
        }
    }

    @Override protected void placeWeakPoints(double tick) {
        for (int i = 0; i < PLUME.count(); i++) {
            BossPart part = getParts()[i + 1];
            if (displaying() && i < marks().size() && PLUME.glowing(i, tick) && unique(i))
                part.place(marks().get(i).end().add(0, PLUME.height() * .5, 0));
            else part.hide();
        }
    }

    @Override protected boolean breakWeakPoint(int index) {
        if (!displaying() || index >= marks().size() || !unique(index)
                || !PLUME.glowing(index, runningMoveTick())) return false;
        playSound(SoundEvents.GLASS_BREAK, 2, .62F);
        // 终止整轮会同时撤去其余弱点，不能靠连续命中延长倒地。
        collapse(PLUME.fallStun());
        return true;
    }
}
