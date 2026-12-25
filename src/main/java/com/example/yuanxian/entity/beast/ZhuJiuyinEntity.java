package com.example.yuanxian.entity.beast;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static com.example.yuanxian.entity.beast.HumanBossMotion.smooth;

/** 烛九阴。父实体跟随龙头，身段、角灯和尾钟由同一条空间脊线驱动。 */
public final class ZhuJiuyinEntity extends FinalBossEntity {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("yuanxian", "zhu_jiuyin");
    private static final EntityDataAccessor<CompoundTag> SPINE =
            SynchedEntityData.defineId(ZhuJiuyinEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<CompoundTag> ICE =
            SynchedEntityData.defineId(ZhuJiuyinEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Float> RANGE =
            SynchedEntityData.defineId(ZhuJiuyinEntity.class, EntityDataSerializers.FLOAT);
    private static final SkyBattleRules.Dragon DRAGON = RULES.dragon();
    private static final int BODY = 2;
    private static final int LAMPS = BODY + DragonSpine.COUNT;

    private final DragonSpine spine = new DragonSpine();
    private final List<Peak> ice = new ArrayList<>();
    private final Deque<Vec3> gaze = new ArrayDeque<>();
    private Vec3 pursuit = Vec3.ZERO;
    private Vec3 brake = Vec3.ZERO;
    private boolean restored;

    public ZhuJiuyinEntity(EntityType<? extends ZhuJiuyinEntity> type, Level level) {
        super(type, level);
        var pieces = new ArrayList<SkyBossPart>();
        pieces.add(new SkyBossPart(this, getBbWidth(), getBbHeight(), -1));
        pieces.add(new SkyBossPart(this, 2.6F, 2.7F, -1));
        for (int i = 0; i < DragonSpine.COUNT; i++) {
            float diameter = (float) (1.2 * DragonSpine.scale(i));
            pieces.add(new SkyBossPart(this, diameter, diameter, -1));
        }
        for (int i = 0; i < RULES.lamps().size(); i++) pieces.add(new SkyBossPart(this, 1.16F, 1.8F, i));
        pieces.add(new SkyBossPart(this, 3.2F, 3.2F, -1));
        installParts(pieces);
    }

    @Override protected ResourceLocation beastId() { return ID; }
    @Override protected boolean dragon() { return true; }
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.ENDER_DRAGON_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.ENDER_DRAGON_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.ENDER_DRAGON_DEATH; }
    @Override protected void playWindupSound(BeastMoveDefinition move) {
        playSound(move.animation().equals("coil") ? SoundEvents.BELL_BLOCK : SoundEvents.ENDER_DRAGON_GROWL, 2, .7F);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SPINE, new CompoundTag());
        builder.define(ICE, new CompoundTag());
        builder.define(RANGE, 0F);
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (!level().isClientSide()) return;
        if (SPINE.equals(key)) spine.restore(entityData.get(SPINE));
        if (ICE.equals(key)) {
            ice.clear();
            for (var entry : entityData.get(ICE).getList("peaks", Tag.TAG_COMPOUND))
                ice.add(Peak.read((CompoundTag) entry));
        }
    }

    public record Peak(Vec3 base, double radius, double height, long born) {
        public double extent(double now) { return height * smooth(born, born + 9, now); }
        public AABB bounds(long now) {
            return new AABB(base, base.add(0, extent(now), 0)).inflate(radius * .64, 0, radius * .64);
        }

        CompoundTag write() {
            var tag = new CompoundTag();
            tag.putDouble("x", base.x);
            tag.putDouble("y", base.y);
            tag.putDouble("z", base.z);
            tag.putDouble("r", radius);
            tag.putDouble("h", height);
            tag.putLong("born", born);
            return tag;
        }

        static Peak read(CompoundTag tag) {
            return new Peak(new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z")),
                    tag.getDouble("r"), tag.getDouble("h"), tag.getLong("born"));
        }
    }

    public List<Peak> peaks() { return List.copyOf(ice); }

    private void syncIce() {
        var tag = new CompoundTag();
        var peaks = new ListTag();
        for (var peak : ice) peaks.add(peak.write());
        tag.put("peaks", peaks);
        entityData.set(ICE, tag);
    }

    @Override public void tick() {
        if (!level().isClientSide()) {
            if (!restored) {
                // 刷怪蛋以地面为落点。为盘身留出净高，在空中召唤时保持给定位置。
                restored = true;
                double rise = DRAGON.spawnRise();
                if (!level().noCollision(this, getBoundingBox().move(0, -1, 0))
                        && getY() + rise + getBbHeight() < level().getMaxBuildHeight()
                        && level().noCollision(this, getBoundingBox().expandTowards(0, rise, 0)))
                    setPos(position().add(0, rise, 0));
            }
            if (ice.removeIf(p -> level().getGameTime() - p.born() >= DRAGON.iceLifetime())) syncIce();
        }
        super.tick();
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        restored = tag.contains("SkyParts");
    }

    public Vec3 head(float partial) { return getPosition(partial).add(0, getBbHeight() * .5, 0); }

    public Vec3 oriented(Vec3 local, float partial) {
        float pitch = Mth.rotLerp(partial, xRotO, getXRot());
        float yaw = Mth.rotLerp(partial, yBodyRotO, yBodyRot);
        return local.xRot(-pitch * Mth.DEG_TO_RAD).yRot(-yaw * Mth.DEG_TO_RAD);
    }

    public Vec3 lamp(int i, float partial) {
        return head(partial).add(oriented(SkyBattleRules.vector(RULES.lamps().get(i)), partial));
    }

    public Vec3 rayStart(boolean eye, float partial) {
        var point = eye ? new Vec3(0, 1.85, 2.97) : new Vec3(0, -.22, 4.6);
        return head(partial).add(oriented(point, partial));
    }

    public Vec3 rayEnd(boolean eye, float partial) {
        return rayStart(eye, partial).add(oriented(new Vec3(0, 0, entityData.get(RANGE)), partial));
    }

    public boolean ready() { return spine.ready(); }

    public double grip(double tick) {
        if (shownMove().filter(move -> move.animation().equals("coil")).isEmpty()) return 0;
        var action = RULES.actions().get("coil");
        return smooth(action.first().start(), action.first().end(), tick)
                * (1 - smooth(action.opening().getLast(), action.opening().getLast() + 16, tick));
    }

    public Vec3 section(int i, float partial, double grip) {
        return spine.coiled(i, partial, flight().focus(), grip);
    }

    public Vec3 bell(float partial, double grip) {
        var tail = section(DragonSpine.COUNT - 1, partial, grip);
        Vec3 direction = tail.subtract(section(DragonSpine.COUNT - 2, partial, grip)).normalize();
        return tail.add(direction.scale(.45));
    }

    @Override public boolean foothold(AABB feet) {
        for (int i = BODY; i < LAMPS; i++) {
            var box = getParts()[i].getBoundingBox();
            if (feet.minY >= box.maxY - .65 && feet.intersects(box.inflate(0, .4, 0))) return true;
        }
        for (var peak : ice) {
            var box = peak.bounds(level().getGameTime());
            if (feet.minY >= box.maxY - .85 && feet.intersects(box.inflate(0, .4, 0))) return true;
        }
        return false;
    }

    @Override protected void placeParts() {
        var parts = getParts();
        var center = getBoundingBox().getCenter();
        parts[0].place(center.add(oriented(new Vec3(0, 0, .84), 1)));
        parts[1].place(center.add(oriented(new Vec3(0, -.3, 3.82), 1)));
        spine.advance(center, yBodyRot, !isMoveShown() && !isAggressive(), tickCount);
        if (!level().isClientSide() && (tickCount == 1 || tickCount % 12 == 0)) entityData.set(SPINE, spine.checkpoint());
        double grip = grip(level().isClientSide() ? shownMoveTime(1) : runningMoveTick());
        for (int i = 0; i < DragonSpine.COUNT; i++) parts[BODY + i].place(section(i, 1, grip));
        for (int i = 0; i < RULES.lamps().size(); i++) {
            if (intact(i)) parts[LAMPS + i].place(lamp(i, 1).add(0, .35, 0));
            else parts[LAMPS + i].hide();
        }
        parts[parts.length - 1].place(bell(1, grip));
    }

    @Override protected boolean night() {
        return shownMove().filter(move -> move.animation().equals("shut")).isPresent()
                && runningMoveTick() < RULES.actions().get("shut").first().end();
    }

    @Override protected Vec3 destination(BeastMoveDefinition move, SkyBattleRules.Action action, int tick) {
        Vec3 planned = super.destination(move, action, tick);
        if (move.animation().equals("shut")) {
            var bite = action.first();
            double across = smooth(bite.warn(), bite.start(), tick) * (1 - smooth(bite.end(), action.path().getLast().tick(), tick));
            return planned.add(flight().point(0).subtract(flight().focus()).scale(across));
        }
        if (!move.animation().equals("summer") || tick < action.first().start()) return planned;
        if (tick <= action.first().end()) {
            Vec3 toward = targetCenter().add(0, 1, 0).subtract(getBoundingBox().getCenter()).normalize();
            if (tick == action.first().start()) pursuit = toward;
            else pursuit = pursuit.lerp(toward, DRAGON.flameTurn()).normalize();
            if (tick == action.first().end()) brake = position().add(pursuit.scale(move.hit().far()));
            return position().add(pursuit.scale(DRAGON.breathSpeed()));
        }
        int stop = action.opening().getFirst();
        if (tick <= stop) return position().lerp(brake, 1.0 / (stop + 1 - tick));
        if (tick <= action.opening().getLast()) return position();
        return brake.lerp(planned, smooth(action.opening().getLast(), move.totalTicks(), tick));
    }

    @Override protected Vec3 facing(BeastMoveDefinition move, SkyBattleRules.Action action, int tick, Vec3 before) {
        Vec3 at = getBoundingBox().getCenter();
        Vec3 travel = position().subtract(before);
        Vec3 look = targetCenter().subtract(at);
        if (move.animation().equals("see")) {
            if (tick == 0) gaze.clear();
            gaze.addLast(targetCenter());
            if (gaze.size() > DRAGON.eyeLag() + 1) gaze.removeFirst();
            look = gaze.getFirst().subtract(at);
        } else if (move.animation().equals("summer") && action.first().active(tick)) {
            look = pursuit;
        } else if (move.animation().equals("coil")) {
            look = flight().focus().subtract(at);
        } else if (move.animation().equals("shut") && action.first().active(tick)) {
            look = travel;
        } else if (travel.lengthSqr() > .04 && !opening()) {
            look = travel.normalize().lerp(look.normalize(), .4);
        }
        setXRot((float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())));
        return look;
    }

    @Override protected void afterFlight(BeastMoveDefinition move, SkyBattleRules.Action action, int tick) {
        boolean eye = move.animation().equals("see");
        if (!eye && !move.animation().equals("summer")) return;
        Vec3 start = rayStart(eye, 1);
        Vec3 end = clip(start, start.add(oriented(new Vec3(0, 0, move.hit().far()), 1)));
        if (eye) {
            for (var peak : ice) {
                var point = peak.bounds(level().getGameTime()).clip(start, end);
                if (point.isPresent()) end = point.get();
            }
        } else if (tick >= action.first().start() && tick < action.opening().getFirst()) {
            Vec3 tip = end;
            if (ice.removeIf(p -> p.bounds(level().getGameTime()).inflate(move.hit().halfWidth()).clip(start, tip).isPresent()
                    || p.bounds(level().getGameTime()).intersects(getBoundingBox()))) {
                playSound(SoundEvents.GLASS_BREAK, 2, .64F);
                syncIce();
            }
        }
        entityData.set(RANGE, (float) start.distanceTo(end));
    }

    public Vec3 peakBase(int index) {
        Vec3 mark = flight().point(index);
        return clip(mark.add(0, .25, 0), mark.add(0, -DRAGON.peakBase(), 0));
    }

    @Override protected boolean clear(Vec3 from, Vec3 to) {
        if (shownMove().filter(move -> move.animation().equals("see")).isPresent()) {
            for (var peak : ice) {
                if (peak.bounds(level().getGameTime()).clip(from, to).isPresent()) return false;
            }
        }
        return super.clear(from, to);
    }

    @Override protected void release(BeastMoveDefinition move, SkyBattleRules.Action action, int stage, int tick) {
        var beat = action.beats().get(stage);
        double radius = move.hit().halfWidth();
        boolean first = tick == beat.start();
        switch (move.animation()) {
            case "see", "summer" -> {
                boolean eye = move.animation().equals("see");
                if (first) playSound(eye ? SoundEvents.GUARDIAN_ATTACK : SoundEvents.ENDER_DRAGON_SHOOT, 2, .6F);
                sweep(move, rayStart(eye, 1), rayEnd(eye, 1), radius, false);
            }
            case "shut" -> {
                Vec3 head = getBoundingBox().getCenter();
                sweep(move, head.subtract(position().subtract(previousFeet)), head.add(oriented(new Vec3(0, 0, 4), 1)), radius, true);
            }
            case "winter" -> {
                Vec3 base = peakBase(stage);
                if (first) {
                    if (ice.size() >= action.beats().size()) ice.removeFirst();
                    ice.add(new Peak(base, radius, move.hit().far(), level().getGameTime()));
                    syncIce();
                    playSound(SoundEvents.GLASS_BREAK, 2, .5F);
                }
                // 冰峰从目标下方升起，地下部分只作根部，不隔着地面伤人。
                Vec3 top = base.add(0, move.hit().far() * smooth(beat.start(), beat.end(), tick), 0);
                Vec3 start = flight().point(stage).add(0, .2, 0);
                if (top.y > start.y) sweep(move, start, top, radius, false);
            }
            case "coil" -> {
                if (tick != beat.end()) return;
                playSound(SoundEvents.BELL_BLOCK, 4, .55F);
                Vec3 center = flight().focus().add(0, 1, 0);
                double half = move.hit().far() * .5;
                hit(move, new AABB(center, center).inflate(radius, half, radius), center, false, box -> {
                    Vec3 d = box.getCenter().subtract(center);
                    return d.horizontalDistanceSqr() <= radius * radius && Math.abs(d.y) <= half;
                });
            }
        }
    }
}
