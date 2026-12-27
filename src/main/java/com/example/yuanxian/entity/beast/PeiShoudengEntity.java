package com.example.yuanxian.entity.beast;

import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.entity.ModEntities;
import com.example.yuanxian.entity.beast.TombCorpseKingEntity.Charge;
import com.example.yuanxian.wilderness.arena.ArenaRuntime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/** 尸王和邪修分别受击；元婴沿用肉身的实体身份，锁定目标不中断。 */
public final class PeiShoudengEntity extends NascentBossEntity {
    private static final NascentRules.Soul SOUL = RULES.soul();
    private static final EntityDataAccessor<Integer> KING =
            SynchedEntityData.defineId(PeiShoudengEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> SPIRIT =
            SynchedEntityData.defineId(PeiShoudengEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> LINKED =
            SynchedEntityData.defineId(PeiShoudengEntity.class, EntityDataSerializers.BOOLEAN);
    private UUID corpse;
    private int linkingDelay;
    private int soulTicks;
    private int missing;
    private boolean escape;
    private boolean orderAfterEscape;
    private Vec3 beforeEscape;
    private Vec3 retreat;

    public PeiShoudengEntity(EntityType<? extends PeiShoudengEntity> type, Level level) {
        super(type, level, EntityDimensions.scalable(1.15F, 1.4F));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(KING, 0);
        builder.define(SPIRIT, false);
        builder.define(LINKED, false);
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SPIRIT.equals(key)) refreshDimensions();
    }

    public boolean spirit() { return entityData.get(SPIRIT); }
    public boolean linked() { return entityData.get(LINKED); }
    public int kingId() { return entityData.get(KING); }
    public boolean owns(TombCorpseKingEntity king) { return king.getUUID().equals(corpse); }

    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        return entityData != null && spirit() ? EntityDimensions.scalable(.92F, 1.15F) : super.getDefaultDimensions(pose);
    }

    private TombCorpseKingEntity king() {
        if (corpse == null || !(level() instanceof ServerLevel level)) return null;
        return level.getEntity(corpse) instanceof TombCorpseKingEntity king && king.isAlive()
                && king.isBoundCorpse() && king.pact().belongsTo(this) ? king : null;
    }

    /** 保留已经召唤过的 UUID，即使尸王战死也不能再召第二具。 */
    public boolean begin() {
        if (!openCoffin()) return false;
        return forceMove(beastId().withSuffix("_bind"));
    }

    private boolean openCoffin() {
        if (corpse != null) return false;
        var level = (ServerLevel) level();
        var king = ModEntities.TOMB_CORPSE_KING.get().create(level);
        if (king == null) return false;
        for (int angle : new int[]{180, -90, 90, 0, -45, 45, -135, 135}) {
            Vec3 step = BeastGeometry.forward(getYRot() + angle).scale(SOUL.summonDistance());
            Vec3 at = floor(position().add(step));
            king.moveTo(at.x, at.y, at.z, getYRot(), 0);
            if (!level.hasChunkAt(king.blockPosition()) || !level.noCollision(king)
                    || level.getBlockState(king.blockPosition().below()).isAir()) continue;
            if (!ArenaRuntime.bindCorpse(this, king)) return false;
            corpse = king.getUUID();
            king.bind(this);
            if (!level.addFreshEntity(king)) {
                ArenaRuntime.unbindCorpse(this, corpse);
                corpse = null;
                return false;
            }
            king.setTarget(getTarget());
            entityData.set(KING, king.getId());
            level.sendParticles(ParticleTypes.SOUL, at.x, at.y + 1, at.z, 32, .85, 1.6, .85, .04);
            playSound(SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 1.4F, .65F);
            return true;
        }
        return false;
    }

    @Override public void tick() {
        super.tick();
        placeLamp(level().isClientSide() ? shownMoveTime(0) : runningMoveTick());
        if (!(level() instanceof ServerLevel level) || !isAlive() || corpse == null) return;
        var king = king();
        if (king == null) {
            entityData.set(KING, 0);
            entityData.set(LINKED, false);
            if (spirit() && ++missing >= SOUL.orphanTicks()) {
                entityData.set(SPIRIT, false);
                setNoGravity(false);
            }
            return;
        }
        missing = 0;
        entityData.set(KING, king.getId());
        if (spirit()) {
            king.pact().hold(Charge.BRACE);
            setDeltaMovement(Vec3.ZERO);
            Vec3 chest = king.position().add(0, king.getBbHeight() * .52, 0)
                    .add(BeastGeometry.forward(king.getYRot()).scale(1.1));
            setPos(position().lerp(chest, 1.0 / Math.max(1, soulTicks - SOUL.soulTicks() * .8)));
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY(), getZ(), 2, .2, .3, .2, .01);
            if (--soulTicks <= 0 && ArenaRuntime.possess(this, king)) {
                king.pact().possess();
                discard();
            }
        } else if (linkingDelay > 0) {
            if (--linkingDelay == 0) {
                entityData.set(LINKED, true);
                king.pact().hold(Charge.NONE);
            } else king.pact().hold(Charge.CRASH);
        } else if (linked() && !ordering()) king.pact().hold(Charge.NONE);
    }

    /** 这里只分配已经过护甲、境界和闪避判定的最终损失，尸王不再重复减免。 */
    public void distribute(LivingDamageEvent.Pre event) {
        float loss = event.getNewDamage();
        var king = king();
        if (spirit()) {
            event.setNewDamage(Math.max(getHealth(), loss));
            return;
        }
        if (king == null) return;
        if (linked()) {
            float share = Math.min(king.getHealth(), (float) (loss * SOUL.transfer()));
            king.setHealth(king.getHealth() - share);
            loss -= share;
            event.setNewDamage(loss);
            if (king.getHealth() <= 0) {
                king.die(event.getSource());
                return;
            }
        }
        if (loss < getHealth()) return;
        event.setNewDamage(Math.max(0, getHealth() - 1));
        stopForScript();
        linkingDelay = 0;
        entityData.set(LINKED, false);
        entityData.set(SPIRIT, true);
        soulTicks = SOUL.soulTicks();
        setNoGravity(true);
        setDeltaMovement(Vec3.ZERO);
        king.pact().hold(Charge.BRACE);
        playSound(SoundEvents.TOTEM_USE, .8F, 1.5F);
    }

    @Override public void die(DamageSource source) {
        var king = king();
        super.die(source);
        if (king != null && !isAlive() && !king.isRemoved()) {
            king.setHealth(0);
            king.die(source);
        }
    }

    @Override protected String status() {
        if (spirit()) return "元婴离体";
        if (linkingDelay > 0) return "命索断裂";
        if (ordering() && shownMove().orElseThrow().activeAt(runningMoveTick())) return "冲阵";
        if (isMoveShown()) return "";
        return linked() ? "命索" : "御尸邪修";
    }

    private boolean ordering() { return shownMove().filter(m -> m.animation().equals("order")).isPresent(); }
    @Override protected boolean scriptMoving() { return spirit() || super.scriptMoving(); }
    @Override protected boolean canLaunchMove() { return !spirit() && !down(); }
    @Override protected boolean moveEligible(BeastMoveDefinition move, LivingEntity target) {
        if (spirit() || down()) return false;
        if (corpse == null) return move.animation().equals("bind");
        return switch (move.animation()) {
            case "bind" -> false;
            case "order" -> linked() && king() != null;
            default -> true;
        };
    }

    @Override protected boolean prefersMove(BeastMoveDefinition move, LivingEntity target) {
        return switch (move.animation()) {
            case "order" -> orderAfterEscape;
            case "lamp" -> distanceToSqr(target) < Mth.square(SOUL.escapeRange())
                    || target.getY() > getY() + SOUL.airHeight();
            default -> false;
        };
    }

    @Override protected void playWindupSound(BeastMoveDefinition move) {
        playSound(move.animation().equals("order") ? SoundEvents.BELL_BLOCK : SoundEvents.EVOKER_PREPARE_ATTACK, 2, .75F);
    }

    @Override protected void onMoveTick(BeastMoveDefinition move, int tick) {
        switch (move.animation()) {
            case "bind" -> {
                if (tick == 0 && corpse == null && !openCoffin()) {
                    cancelCurrentMove(definition().chase().cancelledCooldownTicks());
                    return;
                }
                var summoned = king();
                if (tick == move.activeTicks().first() && summoned != null) {
                    entityData.set(LINKED, true);
                    summoned.pact().hold(Charge.NONE);
                    playSound(SoundEvents.CHAIN_PLACE, 2, .6F);
                }
            }
            case "paper" -> {
                if (tick == move.turnLockTick()) {
                    Vec3 side = BeastGeometry.forward(lockedMoveYaw() + 90).scale(SOUL.paperSpacing());
                    var seals = new ArrayList<Mark>();
                    for (int i = 0; i < 3; i++) {
                        Vec3 pos = floor(lockedAimPoint().add(side.scale(i - 1)));
                        seals.add(new Mark(pos, pos.add(0, SOUL.paperHeight(), 0),
                                move.activeTicks().first() + i * SOUL.paperInterval()));
                    }
                    marks(seals);
                }
            }
            case "order" -> order(move, tick);
            case "lamp" -> lamp(move, tick);
            default -> throw new IllegalStateException(move.animation());
        }
    }

    private void order(BeastMoveDefinition move, int tick) {
        var king = king();
        if (king == null || !linked()) {
            cancelCurrentMove(definition().chase().cancelledCooldownTicks());
            return;
        }
        // 第二声铃响后裴守灯留在原地，尸王沿锁定方向冲锋。
        takeMovement();
        if (tick < move.activeTicks().first()) king.pact().hold(Charge.BRACE);
        if (tick <= move.turnLockTick()) {
            Vec3 aim = orderAfterEscape && beforeEscape != null ? beforeEscape : lockedAimPoint();
            Vec3 delta = aim.subtract(king.position()).multiply(1, 0, 1);
            float yaw = BeastGeometry.yawToward(delta.x, delta.z);
            king.faceYaw(yaw);
            if (tick == move.turnLockTick()) {
                orderAfterEscape = false;
                var end = king.position().add(BeastGeometry.forward(yaw).scale(SOUL.chargeRange()));
                marks(List.of(new Mark(king.position(), end, move.activeTicks().first())));
                king.playSound(SoundEvents.BELL_BLOCK, 3, 1.42F);
            }
        }
        if (!move.activeAt(tick) || marks().isEmpty()) return;
        king.pact().hold(Charge.RUSH);
        var mark = marks().getFirst();
        Vec3 axis = mark.end().subtract(mark.at()).normalize();
        Vec3 from = king.position();
        double step = Math.min(SOUL.chargeSpeed(), Math.max(0, mark.end().subtract(from).dot(axis)));
        // 渡台边有深沟。冲到桥头或侧崖时先探脚下，不能把唯一一具尸王送进沟底。
        Vec3 travel = axis.scale(step);
        Vec3 foot = from.add(travel);
        AABB support = new AABB(foot.x - .35, foot.y - 1.1, foot.z - .35, foot.x + .35, foot.y + .04, foot.z + .35);
        if (!level().getBlockCollisions(king, support).iterator().hasNext()) {
            cancelCurrentMove(move.cooldownTicks());
            return;
        }
        king.move(MoverType.SELF, travel);
        king.setDeltaMovement(Vec3.ZERO);
        AABB path = king.getBoundingBox().expandTowards(from.subtract(king.position())).inflate(.16, 0, .16);
        for (var enemy : enemies(path)) {
            if (king.hasLineOfSight(enemy) && registerMoveVictim(move, enemy))
                king.hitVictim(move, enemy, move.damageMultiplier(), move.knockback(), king.getYRot(), damageSources().mobAttack(king));
        }
        if (king.horizontalCollision || move.activeTicks().last() == tick) {
            king.pact().hold(Charge.NONE);
            if (king.horizontalCollision) cancelCurrentMove(move.cooldownTicks());
        }
    }

    private void lamp(BeastMoveDefinition move, int tick) {
        if (tick == 0) {
            escape = getTarget() != null && distanceToSqr(getTarget()) < Mth.square(SOUL.escapeRange());
            Vec3 axis = BeastGeometry.forward(getYRot());
            retreat = position();
            if (escape) {
                for (int turn : new int[]{180, 90, -90}) {
                    Vec3 pos = floor(position().add(BeastGeometry.forward(getYRot() + turn).scale(SOUL.retreat())));
                    if (Math.abs(pos.y - getY()) > 2 || !level().noCollision(this, getBoundingBox().move(pos.subtract(position())))
                            || !CombatTargetLock.clear(this, getEyePosition(), pos.add(0, getEyeHeight(), 0))) continue;
                    retreat = pos;
                    break;
                }
            }
            Vec3 to = escape ? retreat.add(0, 1.3, 0) : getEyePosition().add(axis.scale(2.5)).add(0, 1.2, 0);
            marks(List.of(new Mark(getEyePosition(), to, move.turnLockTick())));
        }
        if (marks().isEmpty()) return;
        if (tick == move.turnLockTick()) {
            Mark lamp = marks().getFirst();
            Vec3 aim = lockedAimPoint().add(0, getTarget() == null ? 1 : getTarget().getBbHeight() * .5, 0);
            Vec3 ray = aim.subtract(lamp.end()).normalize().scale(move.useRange().maximum());
            marks(List.of(lamp, new Mark(lamp.end(), lamp.end().add(ray), move.activeTicks().first())));
            if (escape && retreat.distanceToSqr(position()) > 1
                    && level().noCollision(this, getBoundingBox().move(retreat.subtract(position())))) {
                beforeEscape = position();
                setPos(retreat);
                orderAfterEscape = linked();
                playSound(SoundEvents.ENDERMAN_TELEPORT, 1, 1.35F);
            }
        }
        if (tick == move.turnLockTick() || tick == (move.turnLockTick() + move.activeTicks().first()) / 2)
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 2, 1.3F);
    }

    @Override protected void strike(BeastMoveDefinition move, LivingEntity target) {
        if (move.animation().equals("paper")) {
            for (var seal : marks()) if (runningMoveTick() == seal.tick()) {
                double radius = move.hit().halfWidth();
                playSound(SoundEvents.FIRECHARGE_USE, 1.5F, .72F);
                for (var enemy : enemies(new AABB(seal.at(), seal.end()).inflate(radius, .2, radius)))
                    ranged(move, enemy, seal.at().add(0, .3, 0), move.damageMultiplier());
            }
        } else if (move.animation().equals("lamp") && marks().size() == 2) {
            Mark ray = marks().getLast();
            double width = move.hit().halfWidth();
            for (var enemy : enemies(new AABB(ray.at(), ray.end()).inflate(width)))
                if (enemy.getBoundingBox().inflate(width).clip(ray.at(), ray.end()).isPresent())
                    ranged(move, enemy, ray.at(), move.damageMultiplier());
            playSound(SoundEvents.BLAZE_SHOOT, 2, 1.5F);
        }
    }

    @Override protected void onBodyHit(BeastMoveDefinition move, int tick) {
        if (!move.animation().equals("order") || !move.activeAt(tick) || !linked()) return;
        var king = king();
        if (king == null) return;
        playSound(SoundEvents.SHIELD_BREAK, 2, .65F);
        collapse(SOUL.orderStun());
        linkingDelay = SOUL.orderStun();
        entityData.set(LINKED, false);
        king.pact().hold(Charge.CRASH);
    }

    private void placeLamp(double tick) {
        BossPart lamp = getParts()[1];
        var move = shownMove().orElse(null);
        if (move != null && move.animation().equals("lamp") && tick < move.turnLockTick() && !marks().isEmpty())
            lamp.place(marks().getFirst().between(tick / move.turnLockTick()));
        else lamp.hide();
    }

    @Override boolean hurtAt(BossPart part, DamageSource source, float amount) {
        if (part.weakPoint() < 0) return super.hurtAt(part, source, amount);
        if (level().isClientSide() || !(source.getEntity() instanceof LivingEntity attacker)
                || !CombatActors.mayHarm(attacker, this) || !ArenaRuntime.opponent(this, attacker)
                || !(amount > 0) || isInvulnerableTo(source)) return false;
        if (shownMove().filter(m -> m.animation().equals("lamp")
                && runningMoveTick() < m.turnLockTick()).isEmpty()) return false;
        playSound(SoundEvents.GLASS_BREAK, 1.6F, .8F);
        cancelCurrentMove(definition().chase().cancelledCooldownTicks());
        return true;
    }

    @Override protected void onMoveFinished(BeastMoveDefinition move) {
        super.onMoveFinished(move);
        var king = king();
        if (king == null) return;
        if (move.animation().equals("bind") && !linked()) {
            linkingDelay = SOUL.brokenTicks();
            king.pact().hold(Charge.CRASH);
        } else if (move.animation().equals("order")) {
            king.pact().hold(Charge.NONE);
            orderAfterEscape = false;
        }
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (corpse != null) tag.putUUID("SummonedKing", corpse);
        tag.putBoolean("Linked", linked());
        tag.putInt("LinkingDelay", linkingDelay);
        tag.putInt("SoulTicks", soulTicks);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        corpse = tag.hasUUID("SummonedKing") ? tag.getUUID("SummonedKing") : null;
        soulTicks = Math.max(0, tag.getInt("SoulTicks"));
        linkingDelay = Math.max(0, tag.getInt("LinkingDelay"));
        entityData.set(LINKED, tag.getBoolean("Linked"));
        entityData.set(SPIRIT, soulTicks > 0);
        setNoGravity(spirit());
        if (corpse != null && !linked() && !spirit() && linkingDelay == 0) linkingDelay = SOUL.brokenTicks();
    }
}
