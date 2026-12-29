package com.example.yuanxian.entity.beast;

import com.example.yuanxian.wilderness.ExpeditionRules;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatReactionService;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.entity.tactics.Footwork;
import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.stats.DamageType;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import java.util.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

/** Bounded ordinary attacks. All damage still enters StatsRuntime and vanilla hurt once. */
public abstract class RosterBeastEntity extends BeastEntity {
    private Vec3 anchor;
    private long lastSeen;
    private boolean turned;
    private boolean retreated;
    private LivingEntity watched;
    private Vec3 seen=Vec3.ZERO,drift=Vec3.ZERO,lead=Vec3.ZERO;
    private final List<Bolt> bolts=new ArrayList<>();
    private final List<Field> fields=new ArrayList<>();
    protected RosterBeastEntity(EntityType<? extends BeastEntity> type,Level level){super(type,level);xpReward=ExpeditionRules.get().mob(beastId().getPath()).get("experience").getAsInt();refreshDimensions();}
    /** Base registration remains compatible; current authored size also applies to loaded creatures. */
    @Override protected EntityDimensions getDefaultDimensions(Pose pose){return super.getDefaultDimensions(pose).scale(ExpeditionRules.get().bodyScale(EntityType.getKey(getType()).getPath()));}
    private ExpeditionRules rules(){return ExpeditionRules.get();}
    private boolean caster(){return beastId().getPath().equals("ash_talismanist");}
    private boolean bird(){return beastId().getPath().equals("frostplume_pheasant");}
    private boolean fungus(){return beastId().getPath().equals("lantern_sporeling");}
    private boolean lizard(){return beastId().getPath().equals("redplate_lizard");}
    @Override protected void registerGoals(){super.registerGoals();goalSelector.addGoal(1,new SpacingGoal());}
    @Override protected boolean maneuverAllowed(BeastManeuver v, LivingEntity target) {
        if (v.kind() == BeastManeuver.Kind.ARMOR_TURN) return !turned;
        if (caster() || bird()) return !retreated;
        return true;
    }
    @Override protected int maneuverInterval(BeastManeuver v, int interval) {
        return caster() || bird() ? rules().ticks("retreat_interval") : interval;
    }
    @Override protected void onManeuver(BeastManeuver v, LivingEntity target, int side) {
        if (lizard()) turned = true;
        if (caster() || bird()) retreated = true;
    }
    @Override protected boolean prefersMove(BeastMoveDefinition move, LivingEntity target) {
        if (lizard() && turned) return move.animation().equals("tail_sweep");
        if (bird() && retreated) return move.animation().equals(distanceToSqr(target) <
                Math.pow(definition().move(0).useRange().maximum(), 2) ? "peck" : "feathers");
        return false;
    }
    @Override protected void onMoveFinished(BeastMoveDefinition move) {
        turned = false;
        retreated = false;
    }
    @Override protected Vec3 maneuverAnchor(BeastManeuver v, LivingEntity target) {
        if (!fungus() || fields.isEmpty()) return null;
        var field = fields.stream().min(Comparator.comparingDouble(f -> f.pos.distanceToSqr(position()))).orElseThrow();
        double radius = rules().number("field_radius");
        if (position().distanceToSqr(field.pos) > Math.pow(radius + v.distance(), 2)) return null;
        Vec3 direction = com.example.yuanxian.entity.tactics.Footwork.direction(field.pos, target.position());
        return field.pos.add(direction.scale(radius));
    }
    @Override protected boolean chase(LivingEntity target) {
        if (fungus() && !fields.isEmpty()) {
            var move = definition().moves().stream().filter(m -> m.maneuver() != null).findFirst().orElse(null);
            if (move != null && maneuverAnchor(move.maneuver(), target) != null) {
                getNavigation().stop();
                return true;
            }
        }
        return super.chase(target);
    }
    @Override protected boolean isVictim(LivingEntity e,LivingEntity target){return super.isVictim(e,target)&&CombatActors.mayHarm(this,e)&&hasLineOfSight(e);}
    @Override protected void customServerAiStep(){
        long now=level().getGameTime();var t=getTarget();
        if(t!=null){if(anchor==null){anchor=position();lastSeen=now;}if(hasLineOfSight(t))lastSeen=now;
            if(!t.isAlive()||!CombatActors.mayHarm(this,t)||position().distanceToSqr(anchor)>Math.pow(rules().number("pursuit_radius"),2)||now-lastSeen>rules().ticks("lost_target_ticks")){setTarget(null);getNavigation().stop();cancelCurrentMove(definition().chase().cancelledCooldownTicks());anchor=null;}}
        else anchor=null;
        watch(getTarget());
        super.customServerAiStep();
        tickBolts();tickFields();
    }
    /** 记下目标近来每刻的平均水平位移，瞬移和换人时从头算。 */
    private void watch(LivingEntity target) {
        if (target != null) {
            Vec3 step = target.position().subtract(seen).multiply(1, 0, 1);
            drift = target != watched || step.lengthSqr() > 1 ? Vec3.ZERO : drift.lerp(step, .25);
            seen = target.position();
        }
        watched = target;
    }
    /** 从锁向到飞抵的时间里目标还会走多远。照着走向提前一段，锁向后变向就能躲开。 */
    private Vec3 lead(BeastMoveDefinition move) {
        double flight = lockedAimPoint().distanceTo(position()) / rules().number("projectile_speed");
        Vec3 ahead = drift.scale((move.activeTicks().first() - move.turnLockTick() + flight) * rules().number("projectile_lead"));
        double limit = rules().number("projectile_lead_limit");
        return ahead.lengthSqr() > limit * limit ? ahead.normalize().scale(limit) : ahead;
    }
    @Override protected void onMoveTick(BeastMoveDefinition move,int tick){
        String mode=rules().mode(beastId().getPath(),move.animation());
        int active=move.activeTicks().first();
        if(tick==move.turnLockTick())lead=mode.equals("bolt")?lead(move):Vec3.ZERO;
        if(mode.equals("field")&&tick>=move.turnLockTick()&&tick<active&&tick%4==0)ring(lockedAimPoint(),rules().number("field_radius"),false);
        if(tick!=active)return;
        if(mode.equals("bolt")&&bolts.size()<3){
            Vec3 start=getEyePosition();Vec3 aim=lockedAimPoint().add(lead).add(0,.8,0);
            bolts.add(new Bolt(start,aim.subtract(start).normalize().scale(rules().number("projectile_speed")),move.damageMultiplier(),runningMoveSequence()));
            playSound(bird()?SoundEvents.SNOWBALL_THROW:SoundEvents.EVOKER_CAST_SPELL,.7F,1.1F);
        }else if(mode.equals("field")&&fields.size()<2){fields.add(new Field(lockedAimPoint(),move.damageMultiplier()));}
    }
    @Override protected void strike(BeastMoveDefinition move,LivingEntity target){if(rules().mode(beastId().getPath(),move.animation()).equals("melee"))super.strike(move,target);}
    private void tickBolts(){
        if(!(level() instanceof ServerLevel level))return;
        for(var it=bolts.iterator();it.hasNext();){var b=it.next();Vec3 end=b.pos.add(b.velocity);
            var wall=level.clip(new ClipContext(b.pos,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));if(wall.getType()!=HitResult.Type.MISS)end=wall.getLocation();
            final Vec3 to=end;double radius=rules().number("projectile_radius");
            LivingEntity hit=null;double nearest=Double.MAX_VALUE;
            for(var e:level.getEntitiesOfClass(LivingEntity.class,new AABB(b.pos,end).inflate(radius),e->e!=this&&CombatActors.mayHarm(this,e)&&isVictim(e,getTarget()))){
                var cross=e.getBoundingBox().inflate(radius).clip(b.pos,end);double distance=cross.map(p->p.distanceToSqr(b.pos)).orElse(e.getBoundingBox().contains(b.pos)?0.:Double.MAX_VALUE);
                if(distance<nearest){nearest=distance;hit=e;}}
            for(int i=0;i<3;i++){var p=b.pos.lerp(to,i/2.);level.sendParticles(bird()?ParticleTypes.SNOWFLAKE:ParticleTypes.ENCHANT,p.x,p.y,p.z,2,.025,.025,.025,0);}
            double limit = nearest;
            com.example.yuanxian.combat.runtime.CombatDodgeService.shadows(this, b.pos, (actor, box) ->
                    box.inflate(radius).clip(b.pos, to).map(p -> p.distanceToSqr(b.pos) <= limit).orElse(false));
            if(hit!=null)try(var scope=com.example.yuanxian.cultivation.fate.JingangRuntime.attack(this,b.action)){hurtSpell(hit,b.damage,false);}
            b.pos=end;b.age++;
            if(hit!=null||wall.getType()!=HitResult.Type.MISS||b.age>=rules().ticks("projectile_lifetime"))it.remove();
        }
    }
    private void tickFields(){
        if(!(level() instanceof ServerLevel level))return;
        for(var it=fields.iterator();it.hasNext();){var f=it.next();f.age++;if(f.age%4==0)ring(f.pos,rules().number("field_radius"),true);
            if(f.age%rules().ticks("field_interval")==0){double r=rules().number("field_radius");int n=0;
                for(var e:level.getEntitiesOfClass(LivingEntity.class,new AABB(f.pos.x-r,f.pos.y-.4,f.pos.z-r,f.pos.x+r,f.pos.y+2.2,f.pos.z+r),e->e!=this&&isVictim(e,getTarget()))){
                    if(e.position().multiply(1,0,1).distanceToSqr(f.pos.multiply(1,0,1))>r*r)continue;
                    if(level.clip(new ClipContext(f.pos.add(0,.2,0),e.getEyePosition(),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS)continue;
                    hurtSpell(e,f.damage,true);if(++n>=rules().ticks("maximum_targets"))break;
                }}
            if(f.age>=rules().ticks("field_ticks"))it.remove();
        }
    }
    private void ring(Vec3 at,double radius,boolean active){if(!(level() instanceof ServerLevel level))return;for(int i=0;i<16;i++){double a=i*Math.PI/8;level.sendParticles(active?(fungus()?ParticleTypes.SPORE_BLOSSOM_AIR:ParticleTypes.FLAME):ParticleTypes.END_ROD,at.x+Math.cos(a)*radius,at.y+.12,at.z+Math.sin(a)*radius,1,0,0,0,0);}}
    private void hurtSpell(LivingEntity target,double multiplier,boolean field){
        try(var scope=field?com.example.yuanxian.cultivation.fate.JingangRuntime.periodic():null){
        DamageType type=fungus()?DamageType.WOOD:bird()?DamageType.WATER:DamageType.FIRE;
        float before=target.getHealth();
        boolean hit=StatsRuntime.hurt(this,target,ElementalRules.source(this,type),StatsRuntime.outgoing(this,getAttributeValue(Attributes.ATTACK_DAMAGE),multiplier));
        if(hit&&target.getHealth()<before){
            if(bird())target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,rules().ticks("slow_ticks"),0),this);
            if(fungus())target.addEffect(new MobEffectInstance(MobEffects.POISON,rules().ticks("spore_ticks"),0),this);
        }
        }
    }
    @Override public boolean hurt(DamageSource source,float amount){
        if(lizard()&&syncedMoveValue()>0&&runningMoveTick()<=definition().move(syncedMoveValue()-1).activeTicks().last()&&source.getEntity() instanceof LivingEntity attacker&&com.example.yuanxian.wilderness.ExpeditionCombat.front(this,attacker)&&!source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR))amount*=1-rules().number("guard_fraction");
        return super.hurt(source,amount);
    }
    @Override protected SoundEvent getHurtSound(DamageSource source){return fungus()?SoundEvents.WOOD_BREAK:bird()?SoundEvents.PARROT_HURT:caster()?SoundEvents.EVOKER_HURT:SoundEvents.FOX_HURT;}
    @Override protected SoundEvent getDeathSound(){return fungus()?SoundEvents.WOOD_BREAK:bird()?SoundEvents.PARROT_DEATH:caster()?SoundEvents.EVOKER_DEATH:SoundEvents.FOX_DEATH;}
    @Override protected SoundEvent getAmbientSound(){return fungus()?SoundEvents.AZALEA_LEAVES_STEP:bird()?SoundEvents.PARROT_AMBIENT:caster()?SoundEvents.EVOKER_AMBIENT:SoundEvents.FOX_AMBIENT;}
    @Override protected void playWindupSound(BeastMoveDefinition move){playSound(caster()?SoundEvents.EVOKER_PREPARE_ATTACK:fungus()?SoundEvents.SPORE_BLOSSOM_BREAK:bird()?SoundEvents.PARROT_FLY:SoundEvents.FOX_AGGRO,.65F,.85F);}
    /** 术士和寒翎雉保持距离作战，等招时左右换位，不站在原地。 */
    private final class SpacingGoal extends Goal {
        private int walking;
        private int side = 1;
        SpacingGoal(){setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        public boolean canUse(){return (caster()||bird())&&getTarget()!=null&&!isMoveRunning();}
        public boolean requiresUpdateEveryTick(){return true;}
        public void start() { walking = 0; }
        public void tick() {
            var target = getTarget();
            if (target == null || CombatReactionService.isStaggered(RosterBeastEntity.this)) return;
            getLookControl().setLookAt(target, 30, 30);
            walking--;
            if (level().getGameTime() % rules().ticks("decision_ticks") != 0 || tryStartMove(target)) return;
            double gap = position().subtract(target.position()).horizontalDistance();
            if (gap > rules().number("spacing_far") || !hasLineOfSight(target)) {
                walking = 0;
                if (tactics().mayChase(target)) chase(target);
                return;
            }
            if (walking > 0 && !getNavigation().isDone()) return;
            Vec3 spot = stand(target);
            if (spot == null) { getNavigation().stop(); return; }
            walking = rules().ticks("spacing_ticks");
            getNavigation().moveTo(spot.x, spot.y, spot.z, definition().chase().speedModifier());
        }
        /** 在施法距离的圆弧上换一处看得见目标的位置。离得近时，这一步同时把距离拉开。 */
        private Vec3 stand(LivingEntity target) {
            if (random.nextInt(3) == 0) side = -side;
            Vec3 out = Footwork.direction(target.position(), position());
            for (int turn : new int[]{side, -side}) {
                Vec3 spoke = out.yRot((float) Math.toRadians(turn * rules().number("spacing_turn")));
                Vec3 at = Footwork.surface(RosterBeastEntity.this, target.position().add(spoke.scale(rules().number("spacing_hold"))), 2, 3);
                if (at == null || !Footwork.fits(RosterBeastEntity.this, at, Footwork.Medium.GROUND)
                        || !CombatTargetLock.clear(RosterBeastEntity.this, at.add(0, getEyeHeight(), 0), target.getEyePosition())) continue;
                side = turn;
                return at;
            }
            return null;
        }
    }
    private static final class Bolt{Vec3 pos;final Vec3 velocity;final double damage;final long action;int age;Bolt(Vec3 p,Vec3 v,double d,long action){pos=p;velocity=v;damage=d;this.action=action;}}
    private static final class Field{final Vec3 pos;final double damage;int age;Field(Vec3 p,double d){pos=p;damage=d;}}
}
