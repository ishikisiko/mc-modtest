package com.example.yuanxian.entity.beast;

import com.example.yuanxian.boss.BossBarPresentation;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatImpact;
import com.example.yuanxian.combat.runtime.SkyBattleAir;
import com.example.yuanxian.stats.MonsterGrowthRules;
import com.example.yuanxian.stats.RealmStats;
import com.example.yuanxian.stats.runtime.ModStatsAttributes;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 复用妖兽选招、失衡、服务器时钟和伤害结算。独立部位只削弱首领，不设阶段血门。 */
public abstract class FinalBossEntity extends BeastEntity {
    private static final EntityDataAccessor<CompoundTag> FLIGHT =
            SynchedEntityData.defineId(FinalBossEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Integer> BROKEN =
            SynchedEntityData.defineId(FinalBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> SECOND =
            SynchedEntityData.defineId(FinalBossEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> OPEN =
            SynchedEntityData.defineId(FinalBossEntity.class, EntityDataSerializers.BOOLEAN);
    private static final ResourceLocation WEAKNESS = ResourceLocation.parse("yuanxian:sky_boss.weakness");
    private static final ResourceLocation OPENING = ResourceLocation.parse("yuanxian:sky_boss.opening");
    private static final ResourceLocation POWER = ResourceLocation.parse("yuanxian:sky_boss.power");
    protected static final SkyBattleRules RULES = SkyBattleRules.get();

    private final float[] durability = new float[8];
    private final ServerBossEvent bar;
    private final Set<ServerPlayer> observers = new HashSet<>();
    private final AnimationState hurtPose = new AnimationState(), deathPose = new AnimationState();
    private final Map<String, AnimationState> clips;
    private final Map<Integer, Set<Integer>> hits = new HashMap<>();
    private SkyBossPart[] parts;
    private SkyFlight flight = SkyFlight.EMPTY;
    private LivingEntity opponent;
    private SkyBossPart contact;
    private DamageSource contactSource;
    private int lastHurt, strikeIndex;
    protected Vec3 previousFeet = Vec3.ZERO;

    protected FinalBossEntity(EntityType<? extends FinalBossEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        setPersistenceRequired();
        xpReward = RULES.experience();
        Arrays.fill(durability, RULES.partHealth());
        var poses = new LinkedHashMap<>(super.clipAnimationStates());
        poses.put("hurt", hurtPose);
        poses.put("death", deathPose);
        clips = Map.copyOf(poses);
        bar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
        if (!level.isClientSide()) {
            StatsRuntime.applyRealm(this, RULES.realm(), RULES.stage());
            setHealth(getMaxHealth());
        }
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(2, new BeastAttackGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, ServerPlayer.class, 6, true, false, this::canAttack));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FLIGHT, new CompoundTag());
        builder.define(BROKEN, 0);
        builder.define(SECOND, false);
        builder.define(OPEN, false);
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (FLIGHT.equals(key) && level().isClientSide()) flight = SkyFlight.decode(entityData.get(FLIGHT));
    }

    public final RealmStats.Derived derived(MonsterGrowthRules.Growth growth, double health, double attack) {
        return RULES.derived(growth, health, attack);
    }

    protected final void installParts(List<SkyBossPart> bodies) {
        parts = bodies.toArray(SkyBossPart[]::new);
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
    }

    @Override public void setId(int id) {
        super.setId(id);
        if (parts != null) for (int i = 0; i < parts.length; i++) parts[i].setId(id + i + 1);
    }

    @Override public boolean isMultipartEntity() { return parts != null; }
    @Override public SkyBossPart[] getParts() { return parts; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected boolean canLaunchMove() { return true; }
    @Override protected boolean chase(LivingEntity target) { return true; }
    @Override public Map<String, AnimationState> clipAnimationStates() { return clips; }
    @Override public AABB getBoundingBoxForCulling() { return super.getBoundingBoxForCulling().inflate(RULES.viewerRange()); }
    public final SkyFlight flight() { return flight; }
    public final boolean opening() { return entityData.get(OPEN); }
    public final boolean secondPhase() { return entityData.get(SECOND); }
    public final boolean intact(int part) { return part < 0 || (entityData.get(BROKEN) & 1 << part) == 0; }
    protected final Vec3 targetFeet() { return opponent == null ? flight.focus() : opponent.position(); }
    protected final Vec3 targetCenter() {
        return opponent == null ? flight.focus().add(0, 1, 0) : opponent.getBoundingBox().getCenter();
    }
    public abstract boolean foothold(AABB feet);
    protected abstract void placeParts();
    protected abstract void release(BeastMoveDefinition move, SkyBattleRules.Action action, int beat, int tick);
    protected abstract boolean dragon();

    public final Vec3 contactPoint(DamageSource source, Vec3 fallback) {
        return contactSource == source && contact != null ? contact.getBoundingBox().getCenter() : fallback;
    }

    final boolean hurtAt(SkyBossPart part, DamageSource source, float amount) {
        var previous = contact;
        var previousSource = contactSource;
        contact = part;
        contactSource = source;
        try {
            return hurt(source, amount);
        } finally {
            contact = previous;
            contactSource = previousSource;
        }
    }

    /** 只用这一笔实际损血扣相应部位的耐久，避免嵌套伤害错记到灯或石阶上。 */
    public final void received(DamageSource source, float loss) {
        if (contact == null || contactSource != source || !(source.getEntity() instanceof ServerPlayer)) return;
        int index = contact.weakPoint();
        if (index < 0 || !intact(index)) return;
        durability[index] = Math.max(0, durability[index] - loss);
        if (durability[index] == 0) breakPart(index);
    }

    protected final void breakPart(int index) {
        if (index < 0 || !intact(index)) return;
        durability[index] = 0;
        entityData.set(BROKEN, entityData.get(BROKEN) | 1 << index);
        playSound(dragon() ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.STONE_BREAK, 2, .7F);
        updateModifiers();
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        boolean accepted = super.hurt(source, amount);
        if (accepted && !level().isClientSide() && isAlive()) checkPhase();
        return accepted;
    }

    private void checkPhase() {
        if (!secondPhase() && getHealth() <= getMaxHealth() * RULES.phaseThreshold()) {
            entityData.set(SECOND, true);
            playSound(dragon() ? SoundEvents.ENDER_DRAGON_GROWL : SoundEvents.ANVIL_BREAK, 3, .65F);
            updateModifiers();
        }
    }

    private void setOpening(boolean open) {
        if (opening() == open) return;
        entityData.set(OPEN, open);
        updateModifiers();
    }

    private void updateModifiers() {
        int lost = Integer.bitCount(entityData.get(BROKEN));
        var defense = getAttribute(ModStatsAttributes.BODY_DEFENSE);
        modifier(defense, WEAKNESS, dragon() ? 0 : -lost * RULES.stoneDefense(), AttributeModifier.Operation.ADD_VALUE);
        modifier(defense, OPENING, opening() ? RULES.openingDefense() - 1 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        double attack = (secondPhase() ? 1 + RULES.phaseBonus() : 1) * (dragon() ? 1 - lost * RULES.lampAttack() : 1);
        modifier(getAttribute(Attributes.ATTACK_DAMAGE), POWER, attack - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    private static void modifier(AttributeInstance attribute, ResourceLocation id, double value, AttributeModifier.Operation op) {
        attribute.removeModifier(id);
        if (value != 0) attribute.addTransientModifier(new AttributeModifier(id, value, op));
    }

    protected final void setFlight(SkyFlight next) {
        flight = next;
        entityData.set(FLIGHT, next.encode());
    }

    @Override protected final void onMoveTick(BeastMoveDefinition move, int tick) {
        var action = RULES.action(move);
        if (tick == 0) {
            opponent = getTarget();
            hits.clear();
            Vec3 focus = lockedAimPoint();
            float yaw = BeastGeometry.yawToward(focus.x - getX(), focus.z - getZ());
            setFlight(new SkyFlight(position(), focus, yaw, List.of()));
        }
        if (opponent != null && (!opponent.isAlive() || opponent.level() != level() || !canAttack(opponent))) {
            cancelCurrentMove(definition().chase().cancelledCooldownTicks());
            return;
        }
        setOpening(action.open(tick));
        for (int i = 0; i < action.beats().size(); i++) {
            if (tick == action.beats().get(i).warn()) setFlight(flight.mark(targetFeet()));
        }
        previousFeet = position();
        Vec3 destination = destination(move, action, tick);
        flyTo(destination);
        Vec3 look = facing(move, action, tick, previousFeet);
        if (look.horizontalDistanceSqr() > .0001) redirectMove(BeastGeometry.yawToward(look.x, look.z));
        afterFlight(move, action, tick);
        placeParts();
    }

    protected Vec3 destination(BeastMoveDefinition move, SkyBattleRules.Action action, int tick) {
        return flight.position(action, tick);
    }

    protected Vec3 facing(BeastMoveDefinition move, SkyBattleRules.Action action, int tick, Vec3 before) {
        return targetCenter().subtract(position());
    }

    protected void afterFlight(BeastMoveDefinition move, SkyBattleRules.Action action, int tick) {}

    protected final void flyTo(Vec3 destination) {
        Vec3 step = destination.subtract(position());
        if (step.lengthSqr() > Mth.square(RULES.maxFlightStep())) step = step.normalize().scale(RULES.maxFlightStep());
        AABB swept = getBoundingBox().expandTowards(step);
        if (!level().getWorldBorder().isWithinBounds(swept) || swept.maxY > level().getMaxBuildHeight()
                || swept.minY < level().getMinBuildHeight()
                || !level().hasChunksAt(BlockPos.containing(swept.minX, swept.minY, swept.minZ),
                        BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ))) return;
        move(MoverType.SELF, step);
        setDeltaMovement(Vec3.ZERO);
        fallDistance = 0;
    }

    @Override protected final void strike(BeastMoveDefinition move, LivingEntity ignored) {
        var action = RULES.action(move);
        int tick = runningMoveTick();
        for (int i = 0; i < action.beats().size(); i++) {
            var beat = action.beats().get(i);
            if (!beat.active(tick)) continue;
            strikeIndex = action.repeat() == 0 ? i : (tick - beat.start()) / action.repeat();
            release(move, action, i, tick);
        }
    }

    /** 射线和近身冲撞均先验合法目标和遮挡；同一段的多个包围盒共享人数和去重记录。 */
    protected final void hit(BeastMoveDefinition move, AABB bounds, Vec3 origin, boolean melee, Predicate<AABB> intersects) {
        var victims = hits.computeIfAbsent(strikeIndex, ignored -> new HashSet<>());
        if (victims.size() >= move.maximumTargets()) return;
        CombatDodgeService.shadows(this, origin, (actor, box) -> isVictim(actor, opponent)
                && intersects.test(box) && clear(origin, box.getCenter()));
        for (var victim : level().getEntitiesOfClass(LivingEntity.class, bounds, actor -> isVictim(actor, opponent))) {
            if (victims.size() >= move.maximumTargets()) break;
            if (victims.contains(victim.getId()) || !intersects.test(victim.getBoundingBox())) continue;
            var center = victim.getBoundingBox().getCenter();
            if (!clear(origin, center)) continue;
            victims.add(victim.getId());
            float yaw = BeastGeometry.yawToward(center.x - origin.x, center.z - origin.z);
            DamageSource source = melee ? damageSources().mobAttack(this) : new CombatImpact.RangedMob(this, origin);
            hitVictim(move, victim, move.damageMultiplier(), move.knockback(), yaw, source);
        }
    }

    protected final void sweep(BeastMoveDefinition move, Vec3 from, Vec3 to, double radius, boolean melee) {
        var end = clip(from, to);
        hit(move, new AABB(from, end).inflate(radius), from, melee, box -> {
            var expanded = box.inflate(radius);
            return expanded.contains(from) || expanded.clip(from, end).isPresent();
        });
    }

    protected boolean clear(Vec3 from, Vec3 to) {
        return clip(from, to).distanceToSqr(to) <= .01;
    }

    protected final Vec3 clip(Vec3 from, Vec3 to) {
        // 视为昼的光柱可能越过玩家的模拟距离。到未加载区块前截止。
        AABB bounds = new AABB(from, to);
        if (!level().hasChunksAt(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
                BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ))) {
            Vec3 end = from;
            int samples = Mth.ceil(from.distanceTo(to));
            for (int i = 0; i <= samples; i++) {
                var point = from.lerp(to, i / (double) Math.max(1, samples));
                if (!level().hasChunkAt(BlockPos.containing(point))) break;
                end = point;
            }
            to = end;
        }
        var result = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return result.getType() == HitResult.Type.MISS ? to : result.getLocation();
    }

    @Override protected void onMoveFinished(BeastMoveDefinition move) {
        opponent = null;
        hits.clear();
        setOpening(false);
        setFlight(SkyFlight.EMPTY);
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide()) {
            int clock = (int) clipTime(0);
            if (isDeadOrDying()) deathPose.startIfStopped(clock - deathTime);
            if (hurtTime > lastHurt && isAlive() && !isMoveShown() && !isStaggerShown()) hurtPose.start(clock);
            lastHurt = hurtTime;
        } else if (isAlive()) {
            checkPhase();
            if (!isMoveRunning() && opening()) setOpening(false);
            updateBar();
        } else bar.removeAllPlayers();
        if (level().isClientSide() || !isMoveRunning()) placeParts();
    }

    private void updateBar() {
        bar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
        bar.setDarkenScreen(secondPhase() || night());
        if (tickCount % 4 != 0) return;
        observers.forEach(this::observe);
        var realm = Component.translatable("world_sim.stage." + ResourceLocation.parse(RULES.realm()).getPath()
                + "." + (RULES.stage() + 1));
        var status = opening() ? Component.translatable("hud.yuanxian.sky_boss.open")
                : shownMove().map(m -> Component.translatable("move.yuanxian." + m.id().getPath())).orElseGet(Component::empty);
        var remaining = Component.translatable(dragon() ? "hud.yuanxian.sky_boss.lamps" : "hud.yuanxian.sky_boss.stones",
                durability.length - Integer.bitCount(entityData.get(BROKEN)) + (dragon() ? 0 : 1));
        if (opening() || isMoveShown()) status.append(" · ");
        status.append(remaining);
        // 原版会把纯字面量参数压成 String。用有键的组件让远端仍能识别首领条的生命字段。
        int shownHealth = Math.max(1, Math.round(getHealth()));
        var hp = Component.translatable("hud.yuanxian.sky_boss.health", shownHealth, Math.round(getMaxHealth()));
        bar.setName(Component.translatable(BossBarPresentation.SKY_KEY, getDisplayName(), realm, status, hp));
        bar.setColor(opening() ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.RED);
    }

    protected boolean night() { return false; }

    private void observe(ServerPlayer player) {
        if (isAlive() && player.isAlive() && player.level() == level() && distanceToSqr(player) <= Mth.square(RULES.viewerRange())
                && com.example.yuanxian.wilderness.arena.ArenaRuntime.opponent(this,player)) {
            bar.addPlayer(player);
            SkyBattleAir.offer(player, this);
        } else bar.removePlayer(player);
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

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("SkySecond", secondPhase());
        var remaining = new CompoundTag();
        for (int i = 0; i < durability.length; i++) remaining.putFloat(Integer.toString(i), durability[i]);
        tag.put("SkyParts", remaining);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // /summon 也会读一次不带 NoGravity 的实体标签，覆盖构造时的悬停设置。
        setNoGravity(true);
        setPersistenceRequired();
        if (!(level() instanceof ServerLevel)) return;
        StatsRuntime.applyRealm(this, RULES.realm(), RULES.stage());
        var saved = tag.getCompound("SkyParts");
        int mask = 0;
        for (int i = 0; i < durability.length; i++) {
            String id = Integer.toString(i);
            float left = saved.contains(id) ? saved.getFloat(id) : RULES.partHealth();
            durability[i] = Float.isFinite(left) ? Mth.clamp(left, 0, RULES.partHealth()) : RULES.partHealth();
            if (durability[i] == 0) mask |= 1 << i;
        }
        entityData.set(BROKEN, mask);
        entityData.set(SECOND, tag.getBoolean("SkySecond"));
        updateModifiers();
    }
}
