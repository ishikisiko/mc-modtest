package com.example.yuanxian.entity.undead;

import com.example.yuanxian.combat.runtime.CombatImpact;
import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatReactionService;
import com.example.yuanxian.entity.beast.*;
import com.example.yuanxian.entity.tactics.Footwork;
import com.example.yuanxian.entity.npc.CultivatorEntity;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

/** Timed attacks only: no vanilla melee/shooting goal runs alongside this executor. */
public final class UndeadEntity extends BeastEntity {
    private final List<Field> fields = new ArrayList<>();
    private final List<Wave> waves = new ArrayList<>();
    private final Set<UUID> projectiles = new HashSet<>();
    private final Set<UUID> volley = new HashSet<>();
    private final Set<UUID> struck = new HashSet<>();
    private final UndeadArts arts = new UndeadArts(this);
    private boolean volleyHit;
    private int volleySize;
    private Field screenedBy;
    public UndeadEntity(EntityType<? extends UndeadEntity> type, Level level) {
        super(type, level);
        xpReward = rules().ticks("experience");
    }
    private static UndeadRules rules() { return UndeadRules.get(); }
    @Override protected ResourceLocation beastId() { return EntityType.getKey(getType()); }
    public UndeadRules.Variant variant() { return rules().require(beastId().getPath()); }

    // ---- 供 UndeadArts 使用的动作接口 ------------------------------------------------------
    BeastMoveDefinition move(String animation) {
        return definition().moves().stream().filter(m -> m.animation().equals(animation)).findFirst().orElseThrow();
    }
    /** 当前境界平时用的放箭动作。 */
    BeastMoveDefinition shot() {
        return variant().actions().stream().filter(a -> a.mode().equals("arrow") && !a.chained() && a.suits(arts.grade()))
                .findFirst().map(a -> move(a.animation())).orElseGet(() -> definition().move(0));
    }
    boolean moveHit() { return attackHit(); }
    int moveClock() { return runningMoveTick(); }
    float facing() { return lockedMoveYaw(); }
    void face(float yaw) { redirectMove(yaw); }

    @Override public boolean assignWildernessBirth(com.example.yuanxian.wilderness.BeastBirth birth) {
        arts.refresh();
        return super.assignWildernessBirth(birth);
    }
    @Override protected boolean moveEligible(BeastMoveDefinition move, LivingEntity target) {
        return !arts.buried() && arts.allows(variant().action(move.animation()), target);
    }
    @Override protected boolean siegeEligible(BeastMoveDefinition move) {
        var action = variant().action(move.animation());
        return !action.mode().equals("bell") && action.when().isEmpty() && arts.allows(action, null);
    }
    @Override protected int moveGapTicks() {
        int gap = super.moveGapTicks();
        return arts.grade() >= 4 ? Math.round(gap * .75F) : gap;
    }
    @Override public boolean tryStartMove(LivingEntity target) { return !arts.buried() && super.tryStartMove(target); }
    @Override protected boolean chase(LivingEntity target) {
        return !arts.buried() && getNavigation().moveTo(target, definition().chase().speedModifier() * arts.chaseScale());
    }
    @Override protected void onMoveFinished(BeastMoveDefinition move) {
        arts.moveEnded(move, variant().action(move.animation()), runningMoveTick());
    }
    @Override public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide() || isDeadOrDying()) return super.hurt(source, amount);
        float rest = arts.incoming(source, amount);
        return rest >= 0 && super.hurt(source, rest);
    }
    @Override public void die(DamageSource source) {
        boolean fallen = dead;
        super.die(source);
        if (!level().isClientSide() && !fallen && dead) arts.died();
    }
    /** 铃声唤起的尸身不再给战利品和经验。 */
    @Override protected boolean shouldDropLoot() { return !arts.risen() && super.shouldDropLoot(); }
    @Override public boolean shouldDropExperience() { return !arts.risen() && super.shouldDropExperience(); }
    @Override public void remove(RemovalReason reason) {
        if (!level().isClientSide() && reason.shouldDestroy()) {
            fields.forEach(this::clearMushroom);
            fields.clear();
        }
        super.remove(reason);
    }

    @Override public boolean strikeNear(int ticks) {
        var move = shownMove().orElse(null);
        if (move == null) return false;
        var action = variant().action(move.animation());
        return !action.mode().equals("bell") && action.strikes().stream()
                .anyMatch(tick -> tick >= runningMoveTick() && tick <= runningMoveTick() + ticks);
    }
    @Override protected void registerGoals() {
        super.registerGoals();
        targetSelector.addGoal(rules().ticks("cultivator_target_priority"),
                new NearestAttackableTargetGoal<>(this, CultivatorEntity.class, true,
                        target -> CombatActors.mayHarm(this, target)));
        goalSelector.addGoal(1, new ArcherStance());
    }
    @Override protected void strike(BeastMoveDefinition move, LivingEntity target) { /* event ticks below own each individual hit */ }
    @Override protected boolean prefersMove(BeastMoveDefinition move, LivingEntity target) {
        return move.animation().equals("bow_sweep") || move.animation().equals("uplift");
    }

    @Override protected boolean maneuverAllowed(BeastManeuver v, LivingEntity target) {
        if (variant().archer() && v.kind().timing() != BeastManeuver.Timing.RECOVERY
                && position().subtract(target.position()).horizontalDistance() <= definition().move(1).useRange().maximum())
            return false;
        return switch (v.kind()) {
            case ARC_SIDE -> !arcClear(position(), target);
            case BURST_SIDE -> volleySize > 0 && volley.size() == volleySize && !volleyHit
                    && volley.stream().noneMatch(id -> ((ServerLevel)level()).getEntity(id) != null);
            case GU_SIDE -> screening(target) != null;
            default -> true;
        };
    }

    private boolean arcClear(Vec3 from, LivingEntity target) {
        Vec3 start = from.add(0, getEyeHeight() - rules().number("muzzle_drop"), 0);
        Vec3 aim = target.position().add(0, rules().number("ground_aim_height"), 0);
        double duration = Math.max(1, aim.subtract(start).horizontalDistance() / rules().number("arc_speed"));
        Vec3 velocity = aim.subtract(start).scale(1 / duration).add(0, rules().number("projectile_gravity") * duration / 2, 0);
        for (int tick = 0; tick < Math.min(duration, 4); tick++) {
            Vec3 next = start.add(velocity);
            if (!com.example.yuanxian.combat.runtime.CombatTargetLock.clear(this, start, next)) return false;
            start = next;
            velocity = velocity.add(0, -rules().number("projectile_gravity"), 0);
        }
        return true;
    }

    @Override protected boolean tacticalDestination(Vec3 point) {
        return !variant().archer() || getTarget() == null || !variant().action("shot").projectile().equals("arc")
                || arcClear(point, getTarget());
    }

    private Field screening(LivingEntity target) {
        double radius = rules().number("field_radius");
        return fields.stream().filter(f -> f != screenedBy && f.kind.equals("gu")
                && new AABB(f.point, f.point).inflate(radius).clip(position(), target.position()).isPresent())
                .findFirst().orElse(null);
    }

    @Override protected Vec3 maneuverAnchor(BeastManeuver v, LivingEntity target) {
        Vec3 side = Footwork.left(Footwork.direction(position(), target.position())).scale(v.distance());
        Vec3 best = null;
        double bestRange = 0;
        var field = screening(target);
        for (int sign : new int[]{1, -1}) {
            Vec3 candidate = position().add(side.scale(sign));
            if (!Footwork.clear(this, position(), candidate, Footwork.Medium.GROUND)) continue;
            if (field != null && candidate.distanceToSqr(field.point) <= position().distanceToSqr(field.point)) continue;
            Vec3 eye = candidate.add(0, getEyeHeight(), 0);
            Vec3 aim = target.getBoundingBox().getCenter();
            Vec3 cross = Footwork.left(Footwork.direction(eye, aim));
            double range = 0;
            for (int edge = -1; edge <= 1; edge++) {
                Vec3 end = aim.add(cross.scale(edge * target.getBbWidth()));
                if (com.example.yuanxian.combat.runtime.CombatTargetLock.clear(this, eye, end)) range++;
            }
            if (range > bestRange) { bestRange = range; best = candidate; }
        }
        return best;
    }

    @Override protected void onManeuver(BeastManeuver v, LivingEntity target, int side) {
        if (v.kind() == BeastManeuver.Kind.GU_SIDE) screenedBy = screening(target);
        if (v.kind() == BeastManeuver.Kind.BURST_SIDE) volley.clear();
    }
    @Override protected void onMoveTick(BeastMoveDefinition move, int tick) {
        var action = variant().action(move.animation());
        if (tick == 0) struck.clear();
        arts.moveTick(move, action, tick, getTarget());
        if (action.strikesAt(tick)) {
            switch (action.mode()) {
                case "arrow" -> shoot(action, move);
                case "bell" -> { }
                case "wave" -> {
                    if (waves.size() < rules().ticks("maximum_projectiles_per_shooter")) waves.add(new Wave(
                            position().add(0, rules().number("wave_height"), 0),
                            BeastGeometry.forward(lockedMoveYaw()).scale(rules().number("wave_speed")), move,
                            rules().number("wave_radius") * (arts.has("donghai_corpse", UndeadArts.FOUNDATION) && isInWaterOrRain() ? 2.2 : 1)));
                }
                default -> melee(action, move);
            }
        }
        if (action.mode().equals("arrow") && tick < move.windupTicks() && tick % rules().ticks("particle_interval") == 0) {
            ((ServerLevel)level()).sendParticles(ParticleTypes.CRIT, getX(), getEyeY(), getZ(), rules().ticks("telegraph_count"), rules().number("telegraph_spread"), rules().number("telegraph_spread"), rules().number("telegraph_spread"), 0);
        }
    }
    private void melee(UndeadRules.Action action, BeastMoveDefinition move) {
        var hit = move.hit(); int count = 0;
        CombatDodgeService.shadows(this, getEyePosition(), (actor, box) ->
                mayHit(actor) && !struck.contains(actor.getUUID()) && BeastGeometry.hitOverlaps(hit, getX(), getY(), getZ(), lockedMoveYaw(), box)
                        && inCone(action, box.getCenter()));
        var victims = level().getEntitiesOfClass(LivingEntity.class, BeastGeometry.hitBounds(hit, getX(), getY(), getZ(), lockedMoveYaw()), this::mayHit);
        victims.sort(Comparator.comparingDouble(this::distanceToSqr));
        for (var victim : victims) {
            if (!BeastGeometry.hitOverlaps(hit, getX(), getY(), getZ(), lockedMoveYaw(), victim.getBoundingBox()) || !hasLineOfSight(victim)) continue;
            if (!inCone(action, victim.position())) continue;
            if (action.once() && !struck.add(victim.getUUID())) continue;
            float before = victim.getHealth();
            super.hitVictim(move, victim);
            if (victim.getHealth() < before) {
                applyEffect(victim, action.effect(), before-victim.getHealth(), BeastGeometry.forward(lockedMoveYaw()));
                arts.hit(victim, action);
            }
            if (++count >= move.maximumTargets()) break;
        }
        if (action.mode().equals("cone")) particles(position().add(BeastGeometry.forward(lockedMoveYaw()).scale(hit.far()/2)), action.effect());
    }
    private boolean inCone(UndeadRules.Action action, Vec3 point) {
        if (!action.mode().equals("cone")) return true;
        Vec3 delta = point.subtract(position()).multiply(1,0,1).normalize();
        return delta.dot(BeastGeometry.forward(lockedMoveYaw())) >= rules().number("cone_min_dot");
    }
    public boolean mayHit(LivingEntity target) { return CombatActors.mayHarm(this, target) && isVictim(target, getTarget()); }
    private void shoot(UndeadRules.Action action, BeastMoveDefinition move) {
        ServerLevel level = (ServerLevel)level();
        if (getTarget() == null || !getTarget().isAlive()) return;
        projectiles.removeIf(id -> level.getEntity(id)==null);
        int live = projectiles.size();
        int count = action.projectile().equals("spread") ? rules().ticks("spread_count") : 1;
        if (live+count > rules().ticks("maximum_projectiles_per_shooter")) return;
        Vec3 forward=BeastGeometry.forward(lockedMoveYaw());
        Vec3 left=new Vec3(forward.z,0,-forward.x);
        Vec3 start = getEyePosition().subtract(0,rules().number("muzzle_drop"),0)
                .add(forward.scale(rules().number("muzzle_forward"))).add(left.scale(rules().number("muzzle_side")));
        Vec3 chest=getEyePosition().subtract(0,rules().number("muzzle_drop"),0);
        if (!level.hasChunkAt(net.minecraft.core.BlockPos.containing(start))
                || level.clip(new ClipContext(chest,start,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS) return;
        boolean ground = Set.of("arc","gu","tide","explosive").contains(action.projectile());
        int order = action.strikes().indexOf(runningMoveTick());
        boolean rising = action.strikes().size() > 2 && arts.has("zhongzhou_bone_archer", UndeadArts.FOUNDATION);
        Vec3 aim = lockedAimPoint().add(arts.lead()).add(0, rules().number(ground ? "ground_aim_height" : "body_aim_height")
                + (rising ? (order - 1) * .7 : 0), 0);
        double speed = rules().number(action.projectile().equals("arc") ? "arc_speed" : "projectile_speed");
        double duration = Math.max(1, aim.subtract(start).horizontalDistance()/speed);
        Vec3 velocity = aim.subtract(start).scale(1/duration).add(0, rules().number("projectile_gravity")*duration/2, 0);
        for (int i=0; i<count; i++) {
            double degrees = count==1 ? 0 : (i-(count-1)/2.)*rules().number("spread_degrees");
            var arrow = new UndeadArrowEntity(UndeadEntities.ARROW.get(), level);
            arrow.prepare(this, action, move.damageMultiplier());
            arrow.setPos(start); arrow.setDeltaMovement(velocity.yRot((float)Math.toRadians(degrees)));
            if (degrees != 0 && arts.has("ximo_bone_archer", UndeadArts.CORE)) arrow.converge(aim, (int)(duration/2));
            if (action.strikes().size() > 2 && order == action.strikes().size()-1
                    && arts.has("zhongzhou_bone_archer", UndeadArts.CORE)) arrow.pierce();
            if (level.addFreshEntity(arrow)) {
                projectiles.add(arrow.getUUID());
                if (action.projectile().equals("burst")) {
                    if (runningMoveTick() == action.strikes().getFirst()) {
                        volley.clear();
                        volleyHit = false;
                        volleySize = action.strikes().size();
                    }
                    if (volley.size() < volleySize) volley.add(arrow.getUUID());
                }
            }
        }
        recall(action, move, aim);
        playSound(SoundEvents.SKELETON_SHOOT, (float)rules().number("shoot_volume"), (float)rules().number("shoot_pitch"));
    }
    /** 留在地上的旧箭一起拔起，射向这一箭的落点。 */
    private void recall(UndeadRules.Action action, BeastMoveDefinition move, Vec3 aim) {
        if (!arts.has("bone_archer", UndeadArts.CORE)) return;
        for (var iterator = fields.iterator(); iterator.hasNext();) {
            var field = iterator.next();
            if (!field.kind.equals("snare") || field.age < 20) continue;
            iterator.remove();
            Vec3 start = field.point.add(0, .4, 0), delta = aim.subtract(start);
            double time = Math.max(1, delta.horizontalDistance() / rules().number("projectile_speed"));
            var arrow = new UndeadArrowEntity(UndeadEntities.ARROW.get(), level());
            arrow.prepare(this, action, move.damageMultiplier() * .6);
            arrow.setPos(start);
            arrow.setDeltaMovement(delta.scale(1 / time).add(0, rules().number("projectile_gravity") * time / 2, 0));
            arrow.recalled();
            if (level().addFreshEntity(arrow)) projectiles.add(arrow.getUUID());
        }
    }
    public boolean arrowHit(LivingEntity victim, UndeadArrowEntity arrow, double multiplier) {
        if (!mayHit(victim)) return false;
        boolean accepted = StatsRuntime.hurt(this, victim, damageSources().arrow(arrow,this),
                StatsRuntime.outgoing(this,getAttributeValue(Attributes.ATTACK_DAMAGE),multiplier));
        if (accepted && volley.contains(arrow.getUUID())) volleyHit = true;
        if (accepted) arts.arrowHit(victim);
        return accepted;
    }
    public void arrowImpact(UndeadRules.Action action, Vec3 point, Set<UUID> alreadyHit) {
        String kind = action.projectile();
        if (!Set.of("tide","gu","explosive").contains(kind)) return;
        // 乌骨弓手筑基起先把煞箭留在地上，留满后下一支箭落地时依次引爆。
        if (kind.equals("explosive") && arts.realm() >= UndeadArts.FOUNDATION) {
            var planted = fields.stream().filter(f -> f.kind.equals("fuse")).toList();
            if (planted.size() < (arts.realm() >= UndeadArts.CORE ? 2 : 1)) {
                fields.add(new Field(point,"fuse",Set.of()));
                return;
            }
            for (int i = 0; i < planted.size(); i++) planted.get(i).light(6 + i * 6);
        }
        if (fields.stream().filter(f -> f.kind.equals(kind)).count() >= rules().ticks("maximum_fields_per_shooter")) return;
        var field = new Field(point,kind,Set.copyOf(alreadyHit));
        if (kind.equals("gu") && arts.has("nanjiang_bone_archer", UndeadArts.FOUNDATION)) growMushroom(field);
        fields.add(field);
    }
    /** 普通箭矢落地后的痕迹：绊脚的旧箭和流沙。 */
    void arrowLanded(UndeadArrowEntity arrow, BlockHitResult result) {
        if (result.getDirection() != Direction.UP || arrow.wasRecalled()) return;
        if (arts.has("bone_archer", UndeadArts.FOUNDATION)) addField("snare", result.getLocation());
        else if (arts.has("ximo_bone_archer", UndeadArts.FOUNDATION)) addField("quicksand", result.getLocation());
    }
    /** 每种场地最多留三处，放满后去掉最早的一处。 */
    void addField(String kind, Vec3 point) {
        int limit = kind.equals("noose") || kind.equals("lotus") ? 1 : 3;
        var same = fields.stream().filter(f -> f.kind.equals(kind)).toList();
        if (same.size() >= limit) fields.remove(same.getFirst());
        fields.add(new Field(point, kind, Set.of()));
    }
    private void growMushroom(Field field) {
        BlockPos pos = BlockPos.containing(field.point.add(0, .05, 0));
        if (!level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING) || !level().getBlockState(pos).isAir()
                || !level().getBlockState(pos.below()).isFaceSturdy(level(), pos.below(), Direction.UP)) return;
        level().setBlock(pos, Blocks.BROWN_MUSHROOM.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        field.mushroom = pos;
    }
    private void clearMushroom(Field field) {
        if (field.mushroom != null && level().getBlockState(field.mushroom).is(Blocks.BROWN_MUSHROOM))
            level().removeBlock(field.mushroom, false);
        field.mushroom = null;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        arts.tick(getTarget());
        tickWaves(); tickFields();
    }
    private void tickWaves() {
        for (var iterator=waves.iterator(); iterator.hasNext();) {
            Wave wave=iterator.next(); Vec3 end=wave.point.add(wave.velocity);
            if (!level().hasChunkAt(net.minecraft.core.BlockPos.containing(end))) { iterator.remove(); continue; }
            var wall=level().clip(new ClipContext(wave.point,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
            if (wall.getType()!=HitResult.Type.MISS) end=wall.getLocation();
            double radius=wave.radius; int count=0;
            Vec3 limit = end;
            CombatDodgeService.shadows(this, wave.point, (actor, box) -> !wave.hit.contains(actor.getUUID())
                    && mayHit(actor) && (box.inflate(radius).contains(wave.point)
                            || box.inflate(radius).clip(wave.point, limit).isPresent()));
            for (var victim:level().getEntitiesOfClass(LivingEntity.class,new AABB(wave.point,end).inflate(radius),this::mayHit)) {
                if (wave.hit.contains(victim.getUUID()) || !hasLineOfSight(victim)) continue;
                if (victim.getBoundingBox().inflate(radius).clip(wave.point,end).isEmpty() && !victim.getBoundingBox().inflate(radius).contains(wave.point)) continue;
                wave.hit.add(victim.getUUID()); float before=victim.getHealth();
                var source = new CombatImpact.RangedMob(this, wave.point);
                StatsRuntime.hurt(this, victim, source, StatsRuntime.outgoing(this,
                        getAttributeValue(Attributes.ATTACK_DAMAGE), wave.move.damageMultiplier()));
                if (victim.getHealth()<before) applyEffect(victim,"push",before-victim.getHealth(),wave.velocity.normalize());
                if (++count>=rules().ticks("maximum_targets")) break;
            }
            particles(end,"tide");wave.point=end;wave.age++;
            if (wall.getType()!=HitResult.Type.MISS || wave.age>=rules().ticks("wave_lifetime") || wave.hit.size()>=rules().ticks("maximum_targets")) iterator.remove();
        }
    }
    private void tickFields() {
        // 反伤可能在结算途中增减场地，按快照逐个处理。
        for (var f:List.copyOf(fields)) {
            f.age++;
            if (TRACES.contains(f.kind)) { if (tickTrace(f)) fields.remove(f); continue; }
            if (f.mushroom!=null && !level().getBlockState(f.mushroom).is(Blocks.BROWN_MUSHROOM)) { fields.remove(f); continue; }
            boolean gu=f.kind.equals("gu"), explosive=f.kind.equals("explosive")||f.kind.equals("lotus");
            // 环浪散开后再往回收一次。
            boolean ebb=f.kind.equals("tide")&&arts.has("donghai_bone_archer",UndeadArts.CORE);
            int delay=explosive?rules().ticks("blast_delay"):1;
            Vec3 link=gu&&arts.has("nanjiang_bone_archer",UndeadArts.CORE)?linked(f):null;
            if (f.age%rules().ticks("particle_interval")==0 || f.age==1) {
                ring(f.point,f.kind);
                if (link!=null) for (int i=1;i<6;i++) particles(f.point.lerp(link,i/6.),"gu");
            }
            boolean back=ebb&&f.age==EBB_TICKS;
            boolean pulse=gu ? f.age%rules().ticks("field_interval")==0 : f.age==delay||back;
            if (pulse) {
                double radius=rules().number("field_radius");int count=0;
                if (!gu) CombatDodgeService.shadows(this, f.point.add(0, rules().number("field_floor_offset"), 0),
                        (actor, box) -> !f.skip.contains(actor.getUUID()) && mayHit(actor)
                                && box.getBottomCenter().distanceToSqr(f.point) <= radius * radius);
                var area=new AABB(f.point,link==null?f.point:link).inflate(radius);
                var victims=level().getEntitiesOfClass(LivingEntity.class,area,this::mayHit);
                victims.sort(Comparator.comparingDouble(e->e.position().distanceToSqr(f.point)));
                for (var victim:victims) {
                    Vec3 from=link==null?f.point:nearest(f.point,link,victim.position());
                    if (f.skip.contains(victim.getUUID()) || victim.position().distanceToSqr(from)>radius*radius
                            || from!=f.point&&victim.position().distanceToSqr(link)<=radius*radius) continue;
                    if (level().clip(new ClipContext(from.add(0,rules().number("field_floor_offset"),0),victim.getEyePosition(),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS) continue;
                    float before=victim.getHealth();
                    float damage = StatsRuntime.outgoing(this,getAttributeValue(Attributes.ATTACK_DAMAGE),
                            gu||back ? rules().number("field_damage_multiplier") : 1);
                    try (var scope = gu ? com.example.yuanxian.cultivation.fate.JingangRuntime.periodic() : null) {
                        var source = new CombatImpact.RangedMob(this, f.point);
                        StatsRuntime.hurt(this, victim, source, damage);
                    }
                    if (victim.getHealth()<before) {
                        applyEffect(victim,gu?"poison":"push",before-victim.getHealth(),victim.position().subtract(f.point).multiply(1,0,1).normalize().scale(back?-1:1));
                        if (f.kind.equals("tide")) arts.scent(victim);
                    }
                    if (++count>=rules().ticks("maximum_targets")) break;
                }
            }
            if (f.age>=(gu?rules().ticks("field_ticks"):ebb?EBB_TICKS:delay)) { clearMushroom(f); fields.remove(f); }
        }
    }
    private static final Set<String> TRACES = Set.of("snare", "noose", "quicksand", "ice", "fuse");
    private static final int EBB_TICKS = 16;
    private static final ResourceLocation SNARE = ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "undead_snare");
    /** 留在地上的痕迹，不直接造成伤害。返回是否已经用完。 */
    private boolean tickTrace(Field f) {
        if (f.kind.equals("fuse")) {
            if (f.fuse > 0 && --f.fuse == 0) { f.ignite(); return false; }
            if (f.age % 6 == 0) spray(ParticleTypes.SMOKE, f.point, 2, .1);
            return f.fuse == 0 && f.age >= 160;
        }
        double radius = f.kind.equals("snare") ? .9 : f.kind.equals("noose") ? 1.3 : 1.4;
        if (f.age % 6 == 1) switch (f.kind) {
            case "snare" -> spray(ParticleTypes.CRIT, f.point.add(0, .4, 0), 2, .12);
            case "noose" -> circle(ParticleTypes.CRIT, f.point, radius);
            case "ice" -> circle(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()), f.point, radius);
            default -> circle(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()), f.point, radius);
        }
        for (var victim : level().getEntitiesOfClass(LivingEntity.class, new AABB(f.point, f.point).inflate(radius, .8, radius), this::mayHit)) {
            if (!victim.onGround() || victim.position().subtract(f.point).horizontalDistanceSqr() > radius * radius
                    || CombatDodgeService.isDodging(victim)) continue;
            switch (f.kind) {
                case "snare" -> { if (ControlService.slow(this, victim, SNARE, 24, .55)) return true; }
                case "noose" -> { if (ControlService.root(this, victim, SNARE, 20)) return true; }
                case "quicksand" -> { if (f.age % 6 == 0) ControlService.slow(this, victim, SNARE, 10, .45); }
                default -> {
                    Vec3 step = victim.getKnownMovement().multiply(1, 0, 1);
                    if (f.age % 6 == 0 && step.lengthSqr() > .0025 && step.lengthSqr() < 1) {
                        Vec3 slide = step.normalize().scale(.34);
                        victim.setDeltaMovement(slide.x, victim.getDeltaMovement().y, slide.z);
                        victim.hurtMarked = true;
                    }
                }
            }
        }
        return f.age >= (f.kind.equals("snare") ? 160 : f.kind.equals("noose") ? 50 : 80);
    }
    /** 较早的一处蛊区与下一处之间也有瘴气，只由较早的一处结算。 */
    private Vec3 linked(Field f) {
        for (int i = fields.indexOf(f) + 1; i < fields.size(); i++) {
            var other = fields.get(i);
            if (other.kind.equals("gu") && other.point.distanceToSqr(f.point) < 64) return other.point;
        }
        return null;
    }
    private static Vec3 nearest(Vec3 from, Vec3 to, Vec3 point) {
        Vec3 line = to.subtract(from);
        double length = line.lengthSqr();
        double along = length < 1.0e-4 ? 0 : Mth.clamp(point.subtract(from).dot(line) / length, 0, 1);
        return along == 0 ? from : from.add(line.scale(along));
    }
    private void spray(ParticleOptions particle, Vec3 at, int count, double spread) {
        ((ServerLevel)level()).sendParticles(particle, at.x, at.y + .1, at.z, count, spread, spread, spread, 0);
    }
    private void circle(ParticleOptions particle, Vec3 at, double radius) {
        for (int i = 0; i < 10; i++) {
            double angle = Math.PI * i / 5;
            spray(particle, at.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius), 1, .05);
        }
    }
    private void applyEffect(LivingEntity victim,String effect,float lost,Vec3 direction) {
        switch(effect) {
            case "grasp" -> victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,rules().ticks("grasp_ticks"),0),this);
            case "poison" -> victim.addEffect(new MobEffectInstance(MobEffects.POISON,rules().ticks("poison_ticks")
                    *(arts.has("nanjiang_corpse",UndeadArts.FOUNDATION)?2:1),0),this);
            case "leech" -> {
                float healed=(float)Math.min(rules().number("leech_cap"),lost*rules().number("leech_fraction"));
                arts.leeched(healed);
                heal(healed);
            }
            case "drag" -> {
                if (victim.onGround() || CombatReactionService.steady(victim, null)) return;
                if (victim instanceof Player player && player.isFallFlying()) player.stopFallFlying();
                Vec3 motion=victim.getDeltaMovement();
                victim.setDeltaMovement(motion.x*.2,-.9,motion.z*.2);
                victim.hasImpulse=true;victim.hurtMarked=true;
            }
            case "push" -> {
                if (CombatReactionService.steady(victim, null)) return;
                double scale=1-Mth.clamp(victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE),0,1);
                victim.setDeltaMovement(victim.getDeltaMovement().add(direction.scale(rules().number("push_strength")*scale)).add(0,rules().number("push_lift")*scale,0));
                victim.hasImpulse=true;victim.hurtMarked=true;
            }
        }
    }
    private void particles(Vec3 at,String kind) { ((ServerLevel)level()).sendParticles(kind.equals("poison")||kind.equals("gu")?ParticleTypes.SPORE_BLOSSOM_AIR:kind.equals("tide")?ParticleTypes.SPLASH:ParticleTypes.CRIT,at.x,at.y,at.z,rules().ticks("particle_count"),rules().number("particle_spread_horizontal"),rules().number("particle_spread_vertical"),rules().number("particle_spread_horizontal"),0); }
    private void ring(Vec3 at,String kind) {
        int points=rules().ticks("particle_points");double radius=rules().number("field_radius");
        for (int i=0;i<points;i++) { double angle=2*Math.PI*i/points;particles(at.add(Math.cos(angle)*radius,rules().number("field_floor_offset"),Math.sin(angle)*radius),kind); }
    }
    @Override protected SoundEvent getAmbientSound() { return variant().archer()?SoundEvents.SKELETON_AMBIENT:SoundEvents.ZOMBIE_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return variant().archer()?SoundEvents.SKELETON_HURT:SoundEvents.ZOMBIE_HURT; }
    @Override protected SoundEvent getDeathSound() { return variant().archer()?SoundEvents.SKELETON_DEATH:SoundEvents.ZOMBIE_DEATH; }
    @Override protected void playWindupSound(BeastMoveDefinition move) { playSound(variant().archer()?SoundEvents.SKELETON_STEP:SoundEvents.ZOMBIE_AMBIENT,(float)rules().number("windup_volume"),(float)rules().number("windup_pitch")); }
    private final class ArcherStance extends Goal {
        private Vec3 spot;
        private int walking, retreats;
        private boolean shot;
        ArcherStance() { setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK)); }
        public boolean canUse() { return variant().archer()&&getTarget()!=null&&getTarget().isAlive()&&hasLineOfSight(getTarget())&&distanceToSqr(getTarget())<=Math.pow(rules().number("preferred_archer_range"),2); }
        public boolean requiresUpdateEveryTick() { return true; }
        public void stop() { spot = null; walking = 0; }
        /** 放完一箭换个位置，被贴近就退两次，之后站定还手。 */
        public void tick() {
            var target = getTarget();
            if (isMoveRunning() || target == null) {
                getNavigation().stop();
                spot = null;
                shot |= isMoveRunning();
                return;
            }
            getLookControl().setLookAt(target);
            double distance = position().subtract(target.position()).horizontalDistance();
            if (distance > 7) retreats = 0;
            if (distance <= move("bow_sweep").useRange().maximum() && tryStartMove(target)) return;
            boolean close = distance < 5 && retreats < 2;
            if (!Footwork.siege(UndeadEntity.this) && onGround() && spot == null && (shot || close)) {
                shot = false;
                if (close) {
                    retreats++;
                    if (arts.leapBack(target)) return;
                }
                spot = arts.stand(target, close);
                walking = 28;
                if (spot != null) getNavigation().moveTo(spot.x, spot.y, spot.z, definition().chase().speedModifier());
            }
            if (spot != null) {
                if (--walking > 0 && !getNavigation().isDone() && position().distanceToSqr(spot) > .5) return;
                spot = null;
            }
            getNavigation().stop();
            if (tickCount % rules().ticks("decision_ticks") == 0) tryStartMove(target);
        }
    }
    private static final class Field {
        final Vec3 point;String kind;final Set<UUID> skip;int age,fuse;BlockPos mushroom;
        void light(int ticks){if(fuse==0)fuse=ticks;}
        /** 煞箭点燃后按爆炸结算。 */
        void ignite(){kind="explosive";age=UndeadRules.get().ticks("blast_delay")-2;}
        Field(Vec3 point,String kind,Set<UUID> skip){this.point=point;this.kind=kind;this.skip=skip;}
    }
    private static final class Wave {
        Vec3 point;final Vec3 velocity;final BeastMoveDefinition move;final double radius;final Set<UUID> hit=new HashSet<>();int age;
        Wave(Vec3 point,Vec3 velocity,BeastMoveDefinition move,double radius){this.point=point;this.velocity=velocity;this.move=move;this.radius=radius;}
    }
}
