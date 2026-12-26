package com.example.yuanxian.entity.beast;

import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatImpact;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.entity.beast.TombCorpseKingEntity.Charge;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import com.example.yuanxian.wilderness.arena.ArenaRuntime;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 只存在于受铃控制的尸王上。古陵仍由 DungeonSkills 控制。 */
final class CorpsePact {
    private static final NascentRules RULES = NascentRules.get();
    private final TombCorpseKingEntity king;
    private final UUID master;
    private final long expires;
    private boolean possessed;
    private Charge charge = Charge.NONE;
    private int missing;
    private Vec3 bolt;

    CorpsePact(TombCorpseKingEntity king, UUID master, long expires) {
        this.king = king;
        this.master = master;
        this.expires = expires;
    }

    boolean guarding() { return expires > 0; }
    boolean belongsTo(Entity entity) { return !possessed && master.equals(entity.getUUID()); }
    private ServerLevel level() { return (ServerLevel) king.level(); }

    void save(CompoundTag data) {
        var tag = new CompoundTag();
        tag.putUUID("Master", master);
        tag.putBoolean("Possessed", possessed);
        tag.putLong("Expires", expires);
        data.put("CorpsePact", tag);
    }

    static CorpsePact restore(TombCorpseKingEntity king, CompoundTag tag) {
        if (!tag.hasUUID("Master")) return null;
        var bond = new CorpsePact(king, tag.getUUID("Master"), tag.getLong("Expires"));
        bond.possessed = tag.getBoolean("Possessed");
        return bond;
    }

    void initialize() {
        king.setPersistenceRequired();
        StatsRuntime.applyRealm(king, RULES.realm(), RULES.fighter(king).stage());
        king.setHealth(king.getMaxHealth());
        if (guarding()) king.setCustomName(Component.literal("持钺尸将"));
        else hold(Charge.BRACE);
    }

    void possess() {
        possessed = true;
        king.setCustomName(Component.literal("裴守灯·借尸还魂"));
        king.playSound(SoundEvents.WITHER_SPAWN, .6F, 1.4F);
        hold(Charge.NONE);
    }

    private List<ServerPlayer> viewers() {
        double range = king.definition().attributes().followRange();
        return level().players().stream().filter(p -> p.isAlive() && ArenaRuntime.opponent(king, p)
                && p.distanceToSqr(king) <= Mth.square(range)).toList();
    }

    void hold(Charge next) {
        if (next == charge && king.isNoAi() == (next != Charge.NONE)) return;
        charge = next;
        if (next != Charge.NONE) {
            king.stopForScript();
            king.setDeltaMovement(Vec3.ZERO);
        }
        king.setNoAi(next != Charge.NONE);
        king.encounter(next, viewers());
    }

    void tick() {
        if (guarding()) {
            if (level().getGameTime() >= expires || !(level().getEntity(master) instanceof ServerPlayer owner)
                    || !owner.isAlive() || owner.isSpectator()) {
                king.discard();
                return;
            }
            if (king.getTarget() != null && !target(king.getTarget())) king.setTarget(null);
            if (king.getTarget() == null && king.distanceToSqr(owner) > 25 && king.tickCount % 10 == 0)
                king.getNavigation().moveTo(owner, 1.3);
            return;
        }
        if (!possessed) {
            if (level().getEntity(master) instanceof PeiShoudengEntity owner && owner.isAlive() && owner.owns(king)) {
                missing = 0;
                if (!king.isNoAi() && king.getTarget() == null) king.setTarget(owner.getTarget());
            } else {
                hold(Charge.BRACE);
                if (++missing > RULES.soul().orphanTicks()) king.discard();
                return;
            }
        }
        if (king.tickCount % 4 == 0) king.encounter(charge, viewers());
    }

    boolean target(LivingEntity candidate) {
        if (belongsTo(candidate)) return false;
        if (!guarding()) return true;
        if (!(candidate instanceof Enemy) || candidate instanceof TombCorpseKingEntity other && other.isGuard())
            return false;
        return level().getEntity(master) instanceof ServerPlayer owner && CombatActors.mayHarm(owner, candidate)
                && owner.distanceToSqr(candidate) <= Mth.square(RULES.artifacts().guardRange())
                && (!(candidate instanceof BeastEntity beast) || ArenaRuntime.opponent(beast, owner));
    }

    void guardHit(BeastMoveDefinition move, LivingEntity victim) {
        if (level().getEntity(master) instanceof ServerPlayer owner && target(victim)) {
            king.hitVictim(move, victim, move.damageMultiplier() * RULES.artifacts().guardPower(),
                    move.knockback(), king.lockedMoveYaw(), owner.damageSources().playerAttack(owner));
        }
    }

    void onMove(BeastMoveDefinition move, int tick) {
        if (!possessed || !move.animation().equals("cleave")) return;
        int remaining = move.activeTicks().first() - tick;
        var rules = RULES.soul();
        if (remaining == rules.possessedLead()) {
            LivingEntity target = king.getTarget();
            bolt = target == null ? null : target.getBoundingBox().getCenter();
            king.playSound(SoundEvents.BELL_BLOCK, 1, 1.6F);
        }
        if (bolt == null || remaining < 0) return;
        Vec3 origin = king.getEyePosition();
        if (remaining > 0) {
            level().sendParticles(ParticleTypes.SOUL_FIRE_FLAME, origin.x, origin.y, origin.z, 4, .22, .22, .22, .01);
            if ((remaining & 1) == 0) trace(origin, bolt, ParticleTypes.SMALL_FLAME);
            return;
        }
        trace(origin, bolt, ParticleTypes.SOUL_FIRE_FLAME);
        for (var enemy : king.level().getEntitiesOfClass(LivingEntity.class, new AABB(origin, bolt).inflate(1))) {
            if (!king.isVictim(enemy, king.getTarget()) || enemy.getBoundingBox().inflate(.7).clip(origin, bolt).isEmpty()
                    || !CombatTargetLock.clear(king, origin, enemy.getBoundingBox().getCenter())) continue;
            king.hitVictim(move, enemy, rules.possessedPower(), move.knockback(), king.lockedMoveYaw(),
                    new CombatImpact.RangedMob(king, origin));
        }
        bolt = null;
    }

    private void trace(Vec3 from, Vec3 to, net.minecraft.core.particles.SimpleParticleType particle) {
        int steps = Mth.ceil(from.distanceTo(to));
        for (int i = 1; i <= steps; i++) {
            Vec3 p = from.lerp(to, (double) i / steps);
            level().sendParticles(particle, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
    }
}
