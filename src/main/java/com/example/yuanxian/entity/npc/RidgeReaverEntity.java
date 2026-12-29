package com.example.yuanxian.entity.npc;

import com.example.yuanxian.wilderness.ExpeditionRules;
import com.example.yuanxian.wilderness.ExpeditionCombat;
import com.example.yuanxian.combat.session.CombatSessionManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.syncher.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.goal.target.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.Level;
import net.minecraft.sounds.*;
import java.util.List;

/** Ordinary hostile human. Intent, sword hits and equipment still belong to the shared executor. */
public final class RidgeReaverEntity extends NpcEntity implements net.minecraft.world.entity.monster.Enemy {
    public static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath("yuanxian", "ridge_reaver");
    public static final List<String> LOOKS=List.of("default");
    private static final EntityDataAccessor<Boolean> GUARD=SynchedEntityData.defineId(RidgeReaverEntity.class,EntityDataSerializers.BOOLEAN);
    private double guardRatio = 1;
    public RidgeReaverEntity(EntityType<? extends RidgeReaverEntity> type,Level level){super(type,level);xpReward=ExpeditionRules.get().mob(ID.getPath()).get("experience").getAsInt();}
    public static AttributeSupplier.Builder createAttributes(){var a=ExpeditionRules.get().mob(ID.getPath()).getAsJsonObject("attributes");return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,a.get("max_health").getAsDouble()).add(Attributes.ATTACK_DAMAGE,a.get("attack_damage").getAsDouble()).add(Attributes.ATTACK_KNOCKBACK,0).add(Attributes.MOVEMENT_SPEED,a.get("movement_speed").getAsDouble()).add(Attributes.FOLLOW_RANGE,a.get("follow_range").getAsDouble()).add(Attributes.ARMOR,a.get("armor").getAsDouble());}
    protected List<String> looks(){return LOOKS;}
    protected double strollSpeedModifier(){return .65;}
    protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(GUARD,false);}
    protected void registerGoals(){super.registerGoals();targetSelector.addGoal(1,new HurtByTargetGoal(this));targetSelector.addGoal(2,new NearestAttackableTargetGoal<>(this,Player.class,true));}
    @Override public void setTarget(LivingEntity target){if(target!=null&&target!=getTarget()){combatAnchor=position();lastThreatTick=level().getGameTime();nextCombatDecision=lastThreatTick+NpcCombatRules.get().reactionTicks();}super.setTarget(target);}
    @Override protected boolean seeksFoes(){return true;}
    public boolean guarding(){return entityData.get(GUARD);}

    /** 普通劫修和寨主共用格挡姿势，正面减伤只在 hurt 中结算一次。 */
    public void guard(boolean active, double ratio) {
        guardRatio = ratio;
        entityData.set(GUARD,active);
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        var rules = ExpeditionRules.get();
        var foe = getTarget();
        // 只在交手距离内格挡，追人途中不停步。
        boolean ready = foe != null && distanceToSqr(foe) <= Math.pow(rules.number("guard_range"), 2) && getSensing().hasLineOfSight(foe)
                && !CombatSessionManager.hasAction(this) && !tactics().committed()
                && !com.example.yuanxian.wilderness.dungeon.DungeonRuntime.scriptedBoss(this)
                && !com.example.yuanxian.combat.runtime.CombatDodgeService.isDodging(this)
                && !com.example.yuanxian.combat.runtime.CombatReactionService.isStaggered(this)
                && tickCount % rules.ticks("guard_cycle") < rules.ticks("guard_ticks");
        if (guarding() && !ready) tactics().guardEnded();
        guard(ready,1-rules.number("guard_fraction"));
    }
    @Override public boolean hurt(DamageSource source, float amount) {
        if (guarding() && source.getEntity() instanceof LivingEntity attacker && ExpeditionCombat.front(this,attacker)
                && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_SHIELD)
                && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            amount *= guardRatio;
            playSound(SoundEvents.SHIELD_BLOCK,.65F,1.2F);
        }
        return super.hurt(source,amount);
    }
    @Override protected boolean shouldDespawnInPeaceful(){return true;}
    @Override public boolean removeWhenFarAway(double distance){return getPersistentData().getBoolean("yuanxian_roster_natural");}
    @Override protected SoundEvent getHurtSound(DamageSource source){return SoundEvents.PLAYER_HURT;}
    @Override protected SoundEvent getDeathSound(){return SoundEvents.PLAYER_DEATH;}
}
