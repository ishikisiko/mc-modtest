package com.example.yuanxian.entity.npc;

import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.beast.FieldAmbientBeast;
import com.example.yuanxian.entity.tactics.MotionCue;
import com.example.yuanxian.portrait.NpcColours;
import com.example.yuanxian.sim.runtime.life.NpcLifeGoal;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;

/**
 * Humanoid body shared by summoned cultivators and ledger projections. Server AI submits
 * basic weapon intents to CombatSessionManager; the shared executor owns timing and damage.
 * A managed ledger body is temporary: identity, equipment and losses belong to WorldSim.
 * Copies of avatar NBT are refused by WorldSimAvatars, and stale leases cannot submit results.
 *
 * <p>Look, colours, dialogue role and an atomic combat snapshot are tracked to clients.
 * The snapshot seeds the current phase for late observers. Appearance assets and grip bones
 * remain owned by tools/npcgen; no client types are loaded by this entity.
 *
 * <p>Residents suspend their life executor during combat. On disengagement they must route
 * back to a workplace or home. Discard/unload checkpoints a body; only a completed die call
 * commits a death, with the original damage attribution.
 */
public abstract class NpcEntity extends PathfinderMob implements MotionCue.Tracker {
    public static final String IDLE_CLIP = "idle";
    public static final String WALK_CLIP = "walk";
    /** The ledger person id of an ordinary (summoned) NPC. */
    public static final int NO_LEDGER_PERSON = -1;
    /**
     * Written only for an avatar, which is never stored in a chunk: if a copy escapes some other way
     * (a structure template, an entity copied by data), it loads as an avatar its manager does not
     * know, and the manager refuses it on joining the level.
     */
    static final String LEDGER_PERSON_TAG = "WorldSimPerson";
    static final float LOOK_DISTANCE = 8.0F;
    /** The look every NPC type has; its files are the type's plain model, clips and texture. */
    public static final String LOOK_DEFAULT = "default";
    /** Saved only when the look is not {@link #LOOK_DEFAULT}. */
    public static final String LOOK_TAG = "Look";
    /** The packed {@link NpcColours}; saved only when set. */
    public static final String COLOURS_TAG = "Colours";
    /** No dialogue role (every summoned NPC, and avatars without a role). */
    public static final String ROLE_NONE = "none";
    /** The sect's steward (守山执事), who receives players at the gate. */
    public static final String ROLE_STEWARD = "steward";
    /** An elder or the sect master. */
    public static final String ROLE_ELDER = "elder";

    private static final EntityDataAccessor<Integer> DATA_LEDGER_PERSON =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DATA_LOOK =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_LEDGER_ROLE =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> DATA_PRODIGY =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.BOOLEAN);
    boolean cultivationInitialized;
    boolean testConfigured;
    long testPowerCap = -1;
    int foundationQuality, goldenCoreQuality;
    long spiritualPower;
    com.example.yuanxian.sim.fate.NpcFateRoll fates;
    com.example.yuanxian.cultivation.fate.FateState fateState;
    String fateRuntime = "";

    public com.example.yuanxian.sim.fate.NpcFateRoll innateFates() { return fates; }

    public boolean prodigy() { return entityData.get(DATA_PRODIGY); }
    void setProdigy(boolean value) { entityData.set(DATA_PRODIGY, value); }
    public int foundationQuality() { return foundationQuality; }
    public int goldenCoreQuality() { return goldenCoreQuality; }

    private static final EntityDataAccessor<Integer> DATA_COLOURS =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<CompoundTag> DATA_COMBAT =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Long> DATA_MANEUVER =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.LONG);
    static final String COMBAT_INITIALIZED_TAG = "NpcCombatInitialized";
    boolean combatInitialized;
    long combatEpoch = -1;
    long nextCombatDecision, lastThreatTick, nextRecoveryTick, combatLastDamageTick, nextDefense;
    String combatLastAttacker = "";
    /** 在交谈里挑明动手的玩家。只在服务器内存里，卸载或停手后恢复互不伤害。 */
    java.util.UUID quarrelPlayer;
    long quarrelUntil;
    public boolean quarrelsWith(Player player) { return player.getUUID().equals(quarrelPlayer); }
    /** 原版近战怪物没有招式时间轴，用它上次出手的时刻推算下一击。 */
    private int meleeAttacker = -1;
    private long meleeTick;
    net.minecraft.world.phys.Vec3 combatAnchor = net.minecraft.world.phys.Vec3.ZERO;
    private final NpcTactics tactics = new NpcTactics(this);
    public NpcTactics tactics() { return tactics; }

    private final AnimationState idleAnimationState = new AnimationState();
    private Goal strollGoal;
    @Nullable private WildFaction wildFaction;
    /** Transient executor only. Identity, activity, position and progress live in the world ledger. */
    private NpcLifeGoal lifeGoal;
    private Goal lifeDoorGoal;
    private Goal courtyardDoorGoal;
    private net.minecraft.core.BlockPos rogueAnchor;
    private String rogueDimension = "";
    /** 起居走动时准备去站的格子，供旁人另选位置。只在服务器内存里。 */
    @Nullable private net.minecraft.core.BlockPos headedFor;
    private long conversationUntil;
    /** 正在与这名修士交谈的玩家。读对话页时修士留在原地，玩家走开或告辞后才放行。 */
    private ServerPlayer conversationPartner;
    private long conversationExpires;

    public boolean isTemporaryRogue() { return this instanceof CultivatorEntity && !isLedgerAvatar(); }
    public net.minecraft.core.BlockPos rogueAnchor() { return rogueAnchor; }
    @Nullable public net.minecraft.core.BlockPos headedFor() { return headedFor; }
    public void headFor(@Nullable net.minecraft.core.BlockPos cell) { headedFor = cell; }
    public long combatEpoch() { return combatEpoch; }
    public void pauseConversation(int ticks) { conversationUntil = Math.max(conversationUntil, level().getGameTime() + ticks); }
    public void pauseConversation(int ticks, ServerPlayer player, int sessionTicks) {
        pauseConversation(ticks);
        conversationPartner = player;
        conversationExpires = level().getGameTime() + sessionTicks;
    }
    public void endConversation(ServerPlayer player) {
        if (conversationPartner == player) { conversationPartner = null; conversationUntil = 0; }
    }
    public boolean conversationPaused() {
        if (combatEngaged() || getTarget() != null) return false;
        long now = level().getGameTime();
        if (now < conversationUntil) return true;
        if (conversationPartner == null) return false;
        double range = com.example.yuanxian.npc.NpcInteractionRules.get().range() + 1;
        if (now < conversationExpires && conversationPartner.isAlive() && !conversationPartner.isRemoved()
                && conversationPartner.level() == level() && distanceToSqr(conversationPartner) <= range * range) return true;
        conversationPartner = null;
        return false;
    }

    protected NpcEntity(EntityType<? extends NpcEntity> entityType, Level level) {
        super(entityType, level);
    }

    /** Speed modifier of the stroll goal; the walk clip's rate does not depend on it. */
    protected abstract double strollSpeedModifier();

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_LEDGER_PERSON, NO_LEDGER_PERSON);
        builder.define(DATA_COMBAT, new CompoundTag());
        builder.define(DATA_MANEUVER, 0L);
        builder.define(DATA_LOOK, LOOK_DEFAULT);
        builder.define(DATA_LEDGER_ROLE, ROLE_NONE);
        builder.define(DATA_COLOURS, NpcColours.NONE);
        builder.define(DATA_PRODIGY, false);
    }

    /** The looks this type can wear, {@link #LOOK_DEFAULT} first. Subclasses with more looks list them. */
    protected List<String> looks() {
        return List.of(LOOK_DEFAULT);
    }

    /** 出生时选择一次，随后通过已有 Look 字段同步并保存。 */
    protected String spawnEggLook(net.minecraft.util.RandomSource random) {
        List<String> choices = looks();
        return choices.get(random.nextInt(choices.size()));
    }

    /** The current look name (synced). */
    public String look() {
        return entityData.get(DATA_LOOK);
    }

    /** Sets the look; null or empty means {@link #LOOK_DEFAULT}. */
    public void setLook(String look) {
        entityData.set(DATA_LOOK, look == null || look.isEmpty() ? LOOK_DEFAULT : look);
    }

    /** The hair and eye colours (synced), or null when the NPC keeps its texture's baked colours. */
    @Nullable
    public NpcColours colours() {
        return NpcColours.unpack(entityData.get(DATA_COLOURS));
    }

    /** The packed form of {@link #colours()}: {@link NpcColours#NONE} when unset. */
    public int packedColours() {
        return entityData.get(DATA_COLOURS);
    }

    /** Sets the hair and eye colours; null clears them. */
    public void setColours(@Nullable NpcColours colours) {
        entityData.set(DATA_COLOURS, colours == null ? NpcColours.NONE : colours.pack());
    }

    /** The avatar's dialogue role (synced, never saved): none, steward or elder. */
    public String ledgerRole() {
        return entityData.get(DATA_LEDGER_ROLE);
    }

    /** Sets the dialogue role; null or empty means {@link #ROLE_NONE}. */
    public void setLedgerRole(String role) {
        entityData.set(DATA_LEDGER_ROLE, role == null || role.isEmpty() ? ROLE_NONE : role);
    }

    @Override
    protected void registerGoals() {
        strollGoal = new NpcRogueStrollGoal(this, strollSpeedModifier());
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new NpcCombatGoal(this));
        goalSelector.addGoal(1, new Goal() {
            { setFlags(java.util.EnumSet.of(Flag.MOVE)); }
            @Override public boolean canUse() { return conversationPaused(); }
            @Override public void start() { getNavigation().stop(); }
        });
        goalSelector.addGoal(5, strollGoal);
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, LOOK_DISTANCE));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, NpcEntity.class, LOOK_DISTANCE / 2, 0.01F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    /**
     * Makes this NPC the world simulation's avatar of ledger person {@code personId} (server side,
     * before it is added to the level). Irreversible: an avatar is discarded, never turned back.
     */
    public void becomeLedgerAvatar(int personId) {
        if (personId < 0) {
            throw new IllegalArgumentException("a ledger person id is not negative, got " + personId);
        }
        entityData.set(DATA_LEDGER_PERSON, personId);
        if (strollGoal != null) {
            goalSelector.removeGoal(strollGoal);
        }
        getNavigation().stop();
    }

    final void enableWildCombat(WildFaction faction) {
        wildFaction = faction;
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, LivingEntity.class,
                NpcCombatRules.get().decisionTicks(), true, false, this::wildOpponent));
    }

    private boolean wildOpponent(LivingEntity candidate) {
        boolean rival = switch (candidate) {
            case Player player -> wildFaction.huntsPlayers();
            case NpcEntity other -> wildFaction.targets(other.wildFaction);
            case Mob mob -> wildFaction.huntsMonsters() && hostileMonster(mob);
            default -> false;
        };
        return rival && !candidate.isInvulnerable()
                && com.example.yuanxian.combat.runtime.CombatActors.mayHarm(this, candidate);
    }

    private boolean hostileMonster(Mob mob) {
        // 各州野生动物也继承了 Monster，需按注册分类区分。
        if (!(mob instanceof Enemy) || mob.getType().getCategory() != MobCategory.MONSTER
                || !mob.isAttackable()) return false;
        // 玩家召来的尸将和有专属对手的守场者沿用各自的交战限制。
        if (mob instanceof BeastEntity beast && !beast.canAttack(this)) return false;
        if (mob instanceof NeutralMob || mob instanceof FieldAmbientBeast field && field.retaliatesOnly()) {
            return mob.getTarget() != null;
        }
        return true;
    }

    final boolean seeksFoes() { return wildFaction != null; }

    @Override public void setTarget(@Nullable LivingEntity target) {
        if (seeksFoes() && target != null && target != getTarget()) {
            combatAnchor = position();
            lastThreatTick = level().getGameTime();
            nextCombatDecision = lastThreatTick + NpcCombatRules.get().reactionTicks();
        }
        super.setTarget(target);
    }

    /** 命簿投影的宗门弟子由投影管理者给出起居路线，走动时使用能开门、避开屋檐的导航。 */
    public void enableRoutine(Goal routine) {
        if (level().isClientSide() || !isLedgerAvatar()) throw new IllegalStateException("起居路线只用于服务器上的命簿修士");
        configureBuildingNavigation();
        goalSelector.addGoal(3, routine);
    }

    /** Installs the manager's current life executor; copied entity NBT never installs this goal. */
    public void enableLedgerLife(long epoch) {
        if (level().isClientSide() || !isLedgerAvatar()) {
            throw new IllegalStateException("life behaviour requires a server ledger avatar");
        }
        if (lifeGoal != null) {
            goalSelector.removeGoal(lifeGoal);
        }
        configureBuildingNavigation();
        lifeGoal = new NpcLifeGoal(this, epoch);
        goalSelector.addGoal(2, lifeGoal);
    }

    /** 正式居民和独立测试 NPC 共用相同的建筑导航、门框碰撞与开门配置。 */
    public void configureBuildingNavigation() {
        if(level().isClientSide())throw new IllegalStateException("建筑导航只能在服务器配置");
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.TRAPDOOR, -1.0F);
        if (lifeDoorGoal != null) {
            goalSelector.removeGoal(lifeDoorGoal);
        }
        if(courtyardDoorGoal!=null)goalSelector.removeGoal(courtyardDoorGoal);
        // Resident routes need collision-safe stairs, landings and interior corners.
        if (!(navigation instanceof com.example.yuanxian.sim.runtime.life.NpcLifeNavigation)) {
            navigation.stop();
            navigation = new com.example.yuanxian.sim.runtime.life.NpcLifeNavigation(this, level());
        }
        if (getNavigation() instanceof GroundPathNavigation ground) {
            ground.setCanOpenDoors(true);
            lifeDoorGoal = new OpenDoorGoal(this, true);
            goalSelector.addGoal(1, lifeDoorGoal);
            courtyardDoorGoal=new com.example.yuanxian.sim.runtime.life.NpcCourtyardDoorGoal(this);
            goalSelector.addGoal(1,courtyardDoorGoal);
        }
    }

    /** Rechecks an active job before ledger work can be paid, including a newly projected body. */
    public void validateLedgerLifeWorkplace() {
        if (lifeGoal != null) lifeGoal.validateWorkplaceBeforeSettlement();
    }

    public com.google.gson.JsonObject lifeNavigationSnapshot() {
        return lifeGoal == null ? new com.google.gson.JsonObject() : lifeGoal.navigationSnapshot();
    }

    /** The ledger person this NPC projects, or {@link #NO_LEDGER_PERSON}. */
    public int ledgerPersonId() {
        return entityData.get(DATA_LEDGER_PERSON);
    }

    public boolean isLedgerAvatar() {
        return ledgerPersonId() >= 0;
    }

    @Override
    public boolean shouldBeSaved() {
        return wildFaction != WildFaction.ROGUE && !isLedgerAvatar() && super.shouldBeSaved();
    }

    @Override
    public boolean isAttackable() {
        return (!isLedgerAvatar() || level().isClientSide() || NpcCombatRuntime.managed(this)) && super.isAttackable();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isLedgerAvatar() && !level().isClientSide()
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && com.example.yuanxian.sim.runtime.WorldSimRuntime.sim()
                    .map(sim -> sim.storyDamageProtected(ledgerPersonId())).orElse(false)) return false;
        if (isLedgerAvatar() && !NpcCombatRuntime.managed(this)) return false;
        if (source.getEntity() instanceof LivingEntity attacker
                && attacker != this && !com.example.yuanxian.combat.runtime.CombatActors.mayHarm(attacker, this)) return false;
        if (!level().isClientSide() && source.getDirectEntity() instanceof Mob mob && source.getEntity() == mob) {
            meleeAttacker = mob.getId();
            meleeTick = level().getGameTime();
        }
        boolean accepted = super.hurt(source, amount);
        if (accepted && !level().isClientSide()) NpcCombatRuntime.attacked(this, source);
        return accepted;
    }

    /** 贴身的原版怪物将在 {@code ticks} 刻内出手。原版近战每 20 刻一次，刚贴上来时随时会打。 */
    boolean meleeNear(LivingEntity target, int ticks) {
        return target instanceof Mob mob && mob.getTarget() == this && mob.isWithinMeleeAttackRange(this)
                && (meleeAttacker != mob.getId() || level().getGameTime() - meleeTick >= 20 - ticks);
    }

    @Override public void setHealth(float value) {
        super.setHealth(value);
        if (combatEpoch > 0 && !level().isClientSide()) NpcCombatRuntime.checkpoint(this);
    }

    @Override public void die(DamageSource source) {
        if (!level().isClientSide()) tactics.cancel();
        super.die(source);
        if (dead && !level().isClientSide()) NpcCombatRuntime.died(this, source);
    }

    @Override public void remove(RemovalReason reason) {
        if (!level().isClientSide()) NpcCombatRuntime.leaving(this);
        super.remove(reason);
    }

    @Override public long motionCue() { return entityData.get(DATA_MANEUVER); }
    @Override public void setMotionCue(long value) { entityData.set(DATA_MANEUVER, value); }
    void showMotion(MotionCue cue, int ticks) {
        setMotionCue(cue.pack(level().getGameTime(), ticks, 0));
    }

    public CompoundTag combatState() { return entityData.get(DATA_COMBAT); }
    public boolean combatEngaged() { return combatState().getBoolean("engaged"); }
    public void setCombatEngaged(boolean engaged) {
        if (combatEngaged() == engaged) return;
        CompoundTag state = combatState().copy(); state.putBoolean("engaged", engaged); entityData.set(DATA_COMBAT, state);
    }
    public void clearCombatAction() {
        if (!combatState().contains("move")) return;
        CompoundTag state = new CompoundTag(); state.putBoolean("engaged", combatEngaged());
        entityData.set(DATA_COMBAT, state);
    }
    public void syncCombat(com.example.yuanxian.combat.session.CombatSession session, long tick, boolean frozen) {
        if (session == null || !session.hasActiveAction()) { clearCombatAction(); return; }
        CompoundTag old = combatState();
        if (old.getLong("revision") == session.revision() && old.getLong("start") == session.actionStartTick()
                && old.getBoolean("frozen") == frozen && old.contains("move")) return;
        CompoundTag state = new CompoundTag();
        state.putBoolean("engaged", combatEngaged()); state.putString("move", session.currentMove().id().toString());
        state.putLong("revision", session.revision()); state.putLong("start", session.actionStartTick());
        state.putLong("stamp", tick); state.putInt("elapsed", session.actionTick(tick));
        state.putFloat("yaw", session.facingYaw()); state.putBoolean("frozen", frozen);
        state.putFloat("pitch", session.attackPitch());
        state.putFloat("projection", (float) com.example.yuanxian.combat.session.CombatSessionManager
                .projectionScale(session, session.currentMove()));
        state.putFloat("speed", (float) session.actionSpeed());
        entityData.set(DATA_COMBAT, state);
    }

    @Override
    public boolean fireImmune() {
        return super.fireImmune();
    }

    @Override
    public boolean isPushable() {
        return super.isPushable();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND
                && !com.example.yuanxian.housing.HousingRuntime.isSteward(this)
                && player.getMainHandItem().is(com.example.yuanxian.item.ModItems.FIVE_COLOR_GOLDEN_LOTUS.get())) {
            if (player instanceof ServerPlayer serverPlayer)
                NpcNascentRuntime.give(serverPlayer, this, serverPlayer.getMainHandItem());
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        if (combatEngaged()) {
            if (!level().isClientSide()) player.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable("entity.yuanxian.cultivator.in_combat"), true);
            return InteractionResult.CONSUME;
        }
        if (this instanceof Enemy || hand != InteractionHand.MAIN_HAND)
            return super.mobInteract(player, hand);
        if (player instanceof ServerPlayer serverPlayer) {
            com.example.yuanxian.npc.NpcDialogue.open(serverPlayer, this);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (isTemporaryRogue() && rogueAnchor != null) {
            tag.putLong("RogueWanderAnchor", rogueAnchor.asLong());
            tag.putString("RogueWanderDimension", rogueDimension);
        }
        tag.putBoolean(COMBAT_INITIALIZED_TAG, combatInitialized);
        NpcCultivationRuntime.save(this, tag);
        // Read-only /data diagnostics. Never read back as authority when an entity is copied.
        CompoundTag diagnostic = combatState().copy();
        diagnostic.putLong("epoch", combatEpoch);
        diagnostic.putBoolean("reaction_frozen", com.example.yuanxian.combat.runtime.CombatReactionService.isFrozen(this));
        diagnostic.putBoolean("reaction_stunned", com.example.yuanxian.combat.runtime.CombatReactionService.isStunned(this));
        diagnostic.putLong("recovery_until", com.example.yuanxian.combat.session.CombatSessionManager.recoveryUntil(this));
        if (getTarget() != null) diagnostic.putUUID("target", getTarget().getUUID());
        tag.put("NpcCombatView", diagnostic);
        if (isLedgerAvatar()) {
            tag.putInt(LEDGER_PERSON_TAG, ledgerPersonId());
        }
        if (!LOOK_DEFAULT.equals(look())) {
            tag.putString(LOOK_TAG, look());
        }
        if (colours() != null) {
            tag.putInt(COLOURS_TAG, packedColours());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("RogueWanderAnchor", Tag.TAG_LONG)) {
            rogueAnchor = net.minecraft.core.BlockPos.of(tag.getLong("RogueWanderAnchor"));
            rogueDimension = tag.getString("RogueWanderDimension");
        }
        combatInitialized = tag.getBoolean(COMBAT_INITIALIZED_TAG);
        if (tag.contains(LEDGER_PERSON_TAG, Tag.TAG_INT) && tag.getInt(LEDGER_PERSON_TAG) >= 0) {
            becomeLedgerAvatar(tag.getInt(LEDGER_PERSON_TAG));
        }
        NpcCultivationRuntime.load(this, tag);
        if (tag.contains(LOOK_TAG, Tag.TAG_STRING) && looks().contains(tag.getString(LOOK_TAG))) {
            setLook(tag.getString(LOOK_TAG));
        }
        if (tag.contains(COLOURS_TAG, Tag.TAG_INT)) {
            setColours(NpcColours.unpack(tag.getInt(COLOURS_TAG))); // an invalid value clears them
        }
    }

    @Override
    @SuppressWarnings("deprecation") // NeoForge deprecates calling it, not overriding it
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData spawnGroupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
        if (!level.isClientSide()) NpcCombatRuntime.equipInitial(this);
        if (!level.isClientSide() && isTemporaryRogue()) initializeRogueAnchor();
        if (spawnType == MobSpawnType.SPAWN_EGG && LOOK_DEFAULT.equals(look())) {
            setLook(spawnEggLook(level.getRandom()));
        }
        return data;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public void tick() {
        if (!level().isClientSide() && isTemporaryRogue()) initializeRogueAnchor();
        super.tick();
        if (level().isClientSide()) {
            idleAnimationState.startIfStopped(tickCount);
        }
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        tactics.tick();
    }

    @Override public void travel(net.minecraft.world.phys.Vec3 input) {
        if (!level().isClientSide() && tactics.moved() && !isNoAi()) return;
        super.travel(input);
    }

    public AnimationState idleAnimationState() {
        return idleAnimationState;
    }

    private void initializeRogueAnchor() {
        String dimension = level().dimension().location().toString();
        if (rogueAnchor == null || !rogueDimension.equals(dimension)) {
            rogueAnchor = blockPosition().immutable();
            rogueDimension = dimension;
        }
    }
}
