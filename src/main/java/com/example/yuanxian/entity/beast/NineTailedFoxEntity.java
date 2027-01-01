package com.example.yuanxian.entity.beast;

import com.example.yuanxian.boss.BossBarPresentation;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import com.example.yuanxian.wilderness.arena.ArenaRuntime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 真身拥有唯一的仇恨、血量、韧性和招式冷却。法相头爪、活动狐尾和九枚狐火有独立命中部件。 */
public final class NineTailedFoxEntity extends MultipartBossEntity {
    public static final int HISTORY = 20;
    private static final EntityDataAccessor<CompoundTag> BATTLE =
            SynchedEntityData.defineId(NineTailedFoxEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("yuanxian", "nine_tailed_fox");
    private static final SkyBattleRules SKY = SkyBattleRules.get();
    private static final FoxRules RULES = FoxRules.get();
    private static final int BODY = 0, HIP = 1, HEAD = 2, NEAR = 3, FAR = 4;
    private static final int GIANT_HEAD = 5, GIANT_NEAR = 6, GIANT_FAR = 7;
    private static final int TAIL = 8, FIRE = TAIL + 12;
    private final Map<String, Integer> slots = new HashMap<>();
    private final FoxFrame[] frames = new FoxFrame[HISTORY];
    private final ServerBossEvent bar;
    private final Set<ServerPlayer> observers = new HashSet<>();
    private final FoxCombat battle;
    private int newest;
    private double stride, step;

    public NineTailedFoxEntity(EntityType<? extends NineTailedFoxEntity> type, Level level) {
        super(type, level);
        Arrays.fill(frames, FoxFrame.EMPTY);
        for (int i = 0; i < definition().moves().size(); i++) slots.put(definition().move(i).animation(), i);
        bar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
        battle = new FoxCombat(this);
        var parts = new ArrayList<BossPart>();
        for (int i = 0; i < FIRE + FoxRules.TAILS; i++) parts.add(new BossPart(this, 1, 1, i));
        installParts(parts);
        xpReward = SKY.experience();
        setPersistenceRequired();
        if (!level.isClientSide()) {
            StatsRuntime.applyRealm(this, SKY.realm(), SKY.stage());
            setHealth(getMaxHealth());
        }
    }

    @Override protected ResourceLocation beastId() { return ID; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }

    @Override protected void registerGoals() {
        goalSelector.addGoal(2, new BeastAttackGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, ServerPlayer.class, 6, true, false, this::canAttack));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BATTLE, new CompoundTag());
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (BATTLE.equals(key) && level().isClientSide()) remember(FoxFrame.decode(entityData.get(BATTLE)));
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setPersistenceRequired();
        if (!level().isClientSide()) {
            battle.reset();
            StatsRuntime.applyRealm(this, SKY.realm(), SKY.stage());
        }
    }

    public BeastMoveDefinition art(String clip) { return definition().move(slots.get(clip)); }
    boolean ready(String clip) { return moveReady(slots.get(clip)); }
    void reserve(String clip) { consumeMove(slots.get(clip), art(clip).cooldownTicks()); }

    @Override protected boolean canLaunchMove() { return true; }
    @Override protected boolean siegeEligible(BeastMoveDefinition move) { return false; }

    @Override protected boolean moveEligible(BeastMoveDefinition move, LivingEntity target) {
        double distance = distanceTo(target);
        if (distance > move.useRange().maximum()) return false;
        return switch (move.animation()) {
            case "descent" -> !battle.manifested() && getHealth() < getMaxHealth() * RULES.avatar().threshold();
            case "copies" -> !battle.manifested() && ready("sparks") && ready("breath") && ready("chase") && ready("claw");
            default -> true;
        };
    }

    @Override protected boolean prefersMove(BeastMoveDefinition move, LivingEntity target) {
        return move.animation().equals("descent");
    }

    @Override public boolean forceMove(ResourceLocation moveId) {
        var move = definition().move(moveId);
        if (move.isEmpty()) return false;
        String clip = move.get().animation();
        if (battle.manifested() && (clip.equals("copies") || clip.equals("descent"))) return false;
        return super.forceMove(moveId);
    }

    @Override protected void onMoveTick(BeastMoveDefinition move, int tick) {
        takeMovement();
        battle.cast(move, tick);
    }

    // 同一个 active tick 内可能有多个命中体；只在 FoxCombat 中按真实轨迹结算一次。
    @Override protected void strike(BeastMoveDefinition move, LivingEntity target) {}
    @Override protected void onMoveFinished(BeastMoveDefinition move) { battle.finish(); }
    @Override protected void stopScriptMovement() { battle.interrupt(); }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        var target = getTarget();
        if (isMoveRunning() || isStaggerShown() || target == null || !target.isAlive() || !canAttack(target)) return;
        if (!getSensing().hasLineOfSight(target) || onGround() && target.getY() - getY() < getBbHeight()) return;
        // 高空对手离开射程时主动追上，接近后留出足够的出招距离。
        Vec3 gap = target.position().subtract(position());
        if (gap.lengthSqr() < 9) return;
        takeMovement();
        faceYaw(BeastGeometry.yawToward(gap.x, gap.z));
        glide(position().add(gap.normalize().scale(RULES.pursuit())));
    }

    void glide(Vec3 destination) {
        Vec3 step = destination.subtract(position());
        if (step.lengthSqr() > Mth.square(SKY.maxFlightStep())) step = step.normalize().scale(SKY.maxFlightStep());
        AABB area = getBoundingBox().expandTowards(step);
        if (!level().getWorldBorder().isWithinBounds(area) || area.maxY > level().getMaxBuildHeight()
                || area.minY < level().getMinBuildHeight() || !loaded(area)) return;
        move(MoverType.SELF, step);
        setDeltaMovement(Vec3.ZERO);
        fallDistance = 0;
    }

    boolean loaded(AABB box) {
        return level().hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ));
    }

    public static Vec3 gazeAxis(FoxPose pose, Vec3 aim) {
        Vec3 direction = aim.subtract(pose.brow());
        return direction.lengthSqr() < .0001 ? pose.forward() : direction.normalize();
    }

    public FoxFrame frame(int age) {
        return frames[Math.floorMod(newest - age, HISTORY)];
    }

    /** 客户端的尾部选框和渲染都跟随受缚者，服务器不使用显示位置结算。 */
    public FoxPose alignGrip(FoxPose pose, float partial) {
        var current = frame(0);
        var grip = current.grip();
        if (grip == null || !level().isClientSide()
                || !(level().getEntity(grip.id()) instanceof LivingEntity target) || !target.isAlive()) return pose;
        var previous = frame(1);
        return grip.align(pose, previous.sequence() == current.sequence() ? previous.grip() : null,
                target.getPosition(partial), partial);
    }

    @Override public String debugStatus() {
        var frame = frame(0);
        FoxPose giant = frame.avatar();
        return super.debugStatus() + " bound=" + frame.bound() + " flames=" + frame.flames().size()
                + " links=" + frame.links().size() + " avatar=" + (giant == null ? "none" :
                String.format(Locale.ROOT, "%s:%.2f@(%.2f,%.2f,%.2f)", giant.clip(), giant.time(),
                        giant.feet().x, giant.feet().y, giant.feet().z));
    }

    private void remember(FoxFrame frame) {
        newest = (newest + 1) % HISTORY;
        frames[newest] = frame;
    }

    public FoxPose rest(float partial) {
        Vec3 at = getPosition(partial);
        float yaw = Mth.rotLerp(partial, yBodyRotO, yBodyRot);
        double age = tickCount + partial;
        if (!isAlive()) return FoxPose.body("death", (deathTime + partial) / 20, at, yaw);
        if (isStaggerShown() || hurtTime > 0) return FoxPose.body("stagger", (10 - hurtTime + partial) / 20, at, yaw);
        if (step > .009) {
            boolean run = isAggressive() || step > .16;
            String clip = run ? "run" : "walk";
            double u = (stride + partial * step) / (RULES.scale() * (run ? 5 : 2));
            return FoxPose.body(clip, (u - Math.floor(u)) * FoxPose.duration(clip), at, yaw);
        }
        return FoxPose.body("idle", age / 20 % FoxPose.duration("idle"), at, yaw);
    }

    @Override public void tick() {
        if (!level().isClientSide()) battle.beginTick();
        super.tick();
        stride += step;
        step = Math.min(1, Math.hypot(getX() - xo, getZ() - zo));
        if (!level().isClientSide()) {
            if (isAlive() && !isNoAi()) battle.advance();
            else battle.reset();
            var frame = battle.frame();
            if (frame != FoxFrame.EMPTY || frame(0) != FoxFrame.EMPTY) {
                remember(frame);
                entityData.set(BATTLE, frame.encode());
            }
            updateBar();
        }
        placeParts(frame(0));
    }

    private void placeParts(FoxFrame frame) {
        var parts = getParts();
        if (!isAlive()) {
            for (var part : parts) part.hide();
            return;
        }
        FoxPose real = frame.body() == null ? rest(1) : frame.body();
        parts[BODY].place(AABB.ofSize(real.chest().add(0, -.37, 0), 2.15, 2.32, 2.15));
        parts[HIP].place(AABB.ofSize(real.hip().add(0, -.32, 0), 1.72, 2.13, 1.72));
        parts[HEAD].place(AABB.ofSize(real.brow().lerp(real.mouth(), .34), 1.48, 1.67, 1.48));
        parts[NEAR].place(AABB.ofSize(real.near().add(0, .44, 0), .74, 1.18, .74));
        parts[FAR].place(AABB.ofSize(real.far().add(0, .44, 0), .74, 1.18, .74));
        for (int i = GIANT_HEAD; i < parts.length; i++) parts[i].hide();
        var giant = frame.avatar();
        if (giant != null && giant.alpha() > .32) {
            parts[GIANT_HEAD].place(AABB.ofSize(giant.brow().lerp(giant.mouth(), .4), 8.4, 8.1, 8.4));
            parts[GIANT_NEAR].place(AABB.ofSize(giant.near().add(0, 1.1, 0), 4.4, 3.9, 4.4));
            parts[GIANT_FAR].place(AABB.ofSize(giant.far().add(0, 1.1, 0), 4.4, 3.9, 4.4));
        }
        if (frame.bound()) {
            real = alignGrip(real, 1);
            for (int i = TAIL; i < FIRE; i++) {
                double t = (i - TAIL) / (double) (FIRE - TAIL);
                Vec3 a = real.tail(5, t), b = real.tail(5, t + 1.0 / (FIRE - TAIL));
                parts[i].place(new AABB(a, b).inflate(t > .5 ? .27 : .57));
            }
        }
        for (var orb : frame.flames()) {
            if (orb.power() > .12) parts[FIRE + orb.index()].place(AABB.ofSize(orb.at(), 1.06, 1.06, 1.06));
        }
    }

    @Override boolean hurtAt(BossPart part, DamageSource source, float amount) {
        int index = part.weakPoint();
        if (index < GIANT_HEAD) return hurt(source, amount);
        if (level().isClientSide() || amount <= 0 || !(source.getEntity() instanceof LivingEntity actor)
                || !ArenaRuntime.opponent(this, actor) || !CombatActors.mayHarm(actor, this)) return false;
        Vec3 point = part.getBoundingBox().getCenter();
        if (index >= FIRE) return battle.shatter(index - FIRE);
        if (index >= TAIL) return battle.cut(point);
        if (!battle.manifested()) return false;
        float before = getHealth();
        boolean hit = hurt(source, (float) (amount * RULES.avatar().relay()));
        if (hit && getHealth() < before) battle.impact("relay", point);
        return hit;
    }

    @Override public AABB getBoundingBoxForCulling() {
        var frame = frame(0);
        if (frame == FoxFrame.EMPTY) return getBoundingBox().inflate(8);
        var bounds = getBoundingBox().inflate(SKY.viewerRange());
        if (frame.avatar() == null) return bounds;
        Vec3 giant = frame.avatar().feet();
        return bounds.minmax(new AABB(giant, giant).inflate(80));
    }
    @Override public boolean shouldRenderAtSqrDistance(double distance) {
        return distance <= Mth.square(SKY.viewerRange() * 1.5);
    }

    private void updateBar() {
        if (!isAlive()) {
            bar.removeAllPlayers();
            return;
        }
        bar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
        if (tickCount % 4 != 0) return;
        observers.forEach(this::observe);
        var realm = Component.translatable("world_sim.stage." + ResourceLocation.parse(SKY.realm()).getPath()
                + "." + (SKY.stage() + 1));
        var state = shownMove().map(m -> Component.translatable("move.yuanxian." + m.id().getPath()))
                .orElseGet(Component::empty);
        var avatar = frame(0).avatar();
        if (avatar != null && !"descent".equals(avatar.clip())) {
            if (isMoveShown()) state.append(" · ");
            state.append(Component.translatable("move.yuanxian.nine_tailed_fox_" + avatar.clip().toLowerCase(Locale.ROOT)));
        }
        var hp = Component.translatable("hud.yuanxian.sky_boss.health", Mth.ceil(getHealth()), Mth.ceil(getMaxHealth()));
        bar.setName(Component.translatable(BossBarPresentation.SKY_KEY, getDisplayName(), realm, state, hp));
    }

    private void observe(ServerPlayer player) {
        if (isAlive() && player.isAlive() && player.level() == level()
                && distanceToSqr(player) <= Mth.square(SKY.viewerRange()) && ArenaRuntime.opponent(this, player))
            bar.addPlayer(player);
        else bar.removePlayer(player);
    }

    @Override public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        observers.add(player);
        observe(player);
    }

    @Override public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        observers.remove(player);
        bar.removePlayer(player);
    }

    @Override public void remove(RemovalReason reason) {
        if (bar != null) bar.removeAllPlayers();
        super.remove(reason);
    }

    @Override protected SoundEvent getAmbientSound() { return SoundEvents.FOX_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.FOX_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.FOX_DEATH; }

    @Override protected void playWindupSound(BeastMoveDefinition move) {
        SoundEvent cue = switch (move.animation()) {
            case "descent" -> SoundEvents.ENDER_DRAGON_GROWL;
            case "copies", "gaze" -> SoundEvents.EVOKER_PREPARE_SUMMON;
            case "lotus", "sparks", "breath" -> SoundEvents.BLAZE_AMBIENT;
            default -> SoundEvents.FOX_SCREECH;
        };
        playSound(cue, 1.8F, .92F);
    }
}
