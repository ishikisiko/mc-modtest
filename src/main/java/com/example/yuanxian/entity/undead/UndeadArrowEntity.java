package com.example.yuanxian.entity.undead;

import java.util.*;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.cultivation.fate.FateDefenses;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

/** Real vanilla arrow flight/collision; only the owner resolves authored damage and bounded impacts. */
public final class UndeadArrowEntity extends AbstractArrow {
    private UndeadRules.Action action;
    private double multiplier;
    private boolean piercing,recalled;
    private Vec3 turnPoint;
    private int turnTick;
    private final Set<UUID> hit=new HashSet<>();
    public UndeadArrowEntity(EntityType<? extends UndeadArrowEntity> type,Level level){super(type,level);pickup=Pickup.DISALLOWED;}
    public void prepare(UndeadEntity owner,UndeadRules.Action action,double multiplier){setOwner(owner);this.action=action;this.multiplier=multiplier;piercing=action.projectile().equals("piercing");}
    public void pierce(){piercing=true;}
    /** 从地上拔起的旧箭，落地后不再留下。 */
    void recalled(){recalled=true;}
    boolean wasRecalled(){return recalled;}
    /** 飞到一半时朝指定位置收拢。 */
    public void converge(Vec3 point,int tick){turnPoint=point;turnTick=Math.max(2,tick);}
    private void turn(){
        Vec3 delta=turnPoint.subtract(position());double speed=getDeltaMovement().horizontalDistance();
        double time=Math.max(1,delta.horizontalDistance()/Math.max(.2,speed));
        setDeltaMovement(delta.x/time,delta.y/time+getDefaultGravity()*time/2,delta.z/time);hasImpulse=true;turnPoint=null;
    }
    @Override public byte getPierceLevel(){return (byte)(!FateDefenses.reflected(this)&&piercing?UndeadRules.get().ticks("piercing_targets"):0);}
    @Override protected double getDefaultGravity(){return UndeadRules.get().number("projectile_gravity");}
    @Override protected ItemStack getDefaultPickupItem(){return new ItemStack(Items.ARROW);}
    public boolean directShot() {
        return action != null && !Set.of("tide", "gu", "explosive").contains(action.projectile());
    }
    public float directDamage(LivingEntity attacker) {
        return StatsRuntime.outgoing(attacker, attacker.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE), multiplier);
    }
    @Override protected boolean canHitEntity(Entity entity) {
        if (!super.canHitEntity(entity) || hit.contains(entity.getUUID()) || !(entity instanceof LivingEntity living)) return false;
        if (FateDefenses.reflected(this)) return getOwner() instanceof LivingEntity reflector && CombatActors.mayHarm(reflector, living);
        return getOwner() instanceof UndeadEntity owner && owner.mayHit(living);
    }
    @Override protected void onHitEntity(EntityHitResult result){
        if (!level().isClientSide() && FateDefenses.reflected(this)
                && getOwner() instanceof LivingEntity reflector && result.getEntity() instanceof LivingEntity victim) {
            victim.hurt(damageSources().arrow(this, reflector), FateDefenses.reflectedDamage(this));
            discard();
            return;
        }
        if(level().isClientSide()||action==null||!(getOwner() instanceof UndeadEntity owner)||!(result.getEntity() instanceof LivingEntity victim))return;
        if(!hit.add(victim.getUUID()))return;
        boolean area=Set.of("tide","gu","explosive").contains(action.projectile());
        if(!area)owner.arrowHit(victim,this,multiplier);
        owner.arrowImpact(action,victim.position().add(0,UndeadRules.get().number("field_floor_offset"),0),area?Set.of():hit);
        if(!piercing||hit.size()>=UndeadRules.get().ticks("piercing_targets"))discard();
    }
    @Override protected void onHitBlock(BlockHitResult result){
        if(!level().isClientSide()&&action!=null&&getOwner() instanceof UndeadEntity owner){
            owner.arrowImpact(action,result.getLocation(),hit);
            if(!FateDefenses.reflected(this))owner.arrowLanded(this,result);
        }
        discard();
    }
    @Override public void tick(){
        if(!level().isClientSide()&&!level().hasChunkAt(net.minecraft.core.BlockPos.containing(position().add(getDeltaMovement())))){discard();return;}
        if(!level().isClientSide()&&turnPoint!=null&&tickCount>=turnTick&&!FateDefenses.reflected(this))turn();
        super.tick();
        if(!level().isClientSide()&&(tickCount>=UndeadRules.get().ticks("projectile_lifetime")||!(getOwner() instanceof LivingEntity owner)||!owner.isAlive()||!FateDefenses.reflected(this)&&!(owner instanceof UndeadEntity)))discard();
    }
}
