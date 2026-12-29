package com.example.yuanxian.entity.undead;

import com.example.yuanxian.combat.runtime.CombatImpact;
import com.example.yuanxian.combat.runtime.CombatReactionService;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.entity.beast.BeastGeometry;
import com.example.yuanxian.entity.beast.BeastMoveDefinition;
import com.example.yuanxian.entity.tactics.Footwork;
import com.example.yuanxian.entity.tactics.MotionCue;
import com.example.yuanxian.stats.StatsRules;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import com.example.yuanxian.wilderness.BeastBirth;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 境界带来的共用身手和各款的特色变化。招式的时点与距离写在 undead.json，这里处理招式以外的部分：
 * 接招、走位、护身和场上的联动。这些状态不存档，重新加载后从头计算。
 */
final class UndeadArts {
    static final int FOUNDATION = 1, CORE = 2, NASCENT = 3;
    private static final String RISEN = "yuanxian_risen";
    private static final double ALLY_RANGE = 16, BURST_RANGE = 5.5;
    private static final int FALLEN_TICKS = 200;

    private record Fallen(Vec3 point, EntityType<?> type, BeastBirth birth, long time) {}
    /** 刚倒下的亡灵，供引魂铃唤起。每个维度最多记 16 具。 */
    private static final Map<ResourceKey<Level>, ArrayDeque<Fallen>> FALLEN = new HashMap<>();

    private final UndeadEntity self;
    private final Map<UUID, Long> implants = new HashMap<>();
    private final Map<UUID, Long> chilled = new HashMap<>();
    private Vec3 lead = Vec3.ZERO, targetVelocity = Vec3.ZERO, lastTarget;
    private UUID lastTargetId;
    private String chain = "";
    private int grade = 1, gradeAge;
    private long dodgeAt, leapAt, parryAt, umbrellaAt, commandAt, nooseAt, coatHit;
    private int coat = 3, quiet, drift;
    private float clay = -1, shield;
    private boolean buried;

    UndeadArts(UndeadEntity self) { this.self = self; }

    private ServerLevel level() { return (ServerLevel) self.level(); }
    private long now() { return self.level().getGameTime(); }

    /** 炼气按层数记 1 到 9，筑基起依次为 10 到 13。 */
    int grade() {
        if (--gradeAge < 0) {
            gradeAge = 20;
            grade = StatsRuntime.assignedRealm(self).map(key -> {
                int order = StatsRules.bundled().definition(key).order();
                return order <= 0 ? Math.clamp(key.stage(), 1, 9) : Math.min(9 + order, 13);
            }).orElse(1);
        }
        return grade;
    }
    void refresh() { gradeAge = 0; }
    int realm() { return Math.max(0, grade() - 9); }
    boolean has(String id, int realm) { return realm() >= realm && self.variant().id().equals(id); }
    private boolean archer() { return self.variant().archer(); }
    Vec3 lead() { return lead; }
    boolean buried() { return buried; }
    boolean armored() { return clay != 0; }

    // ---- 每刻 ------------------------------------------------------------------------------

    void tick(LivingEntity target) {
        observe(target);
        if (has("ximo_corpse", FOUNDATION)) bury(target);
        if (coat < 3 && target == null && now() - coatHit > 240) coat = 3;
        if (!implants.isEmpty()) hatch();
        if (!chain.isEmpty() && !self.isMoveRunning()) follow(target);
        if (!archer() && realm() >= NASCENT && target != null) dodge(target);
        if (archer() && realm() >= NASCENT && now() >= parryAt && self.tickCount % 20 == 0)
            puff(ParticleTypes.ENCHANTED_HIT, self.getEyePosition(), 3, .3);
        if (shield > 0 && self.tickCount % 10 == 0) puff(ParticleTypes.CRIMSON_SPORE, self.getEyePosition(), 6, .5);
    }

    private void observe(LivingEntity target) {
        if (target == null || !target.getUUID().equals(lastTargetId)) {
            targetVelocity = Vec3.ZERO;
            lastTargetId = target == null ? null : target.getUUID();
        } else {
            Vec3 moved = target.position().subtract(lastTarget);
            // 传送和换乘不当成走位。
            targetVelocity = moved.lengthSqr() > 4 ? Vec3.ZERO : targetVelocity.lerp(moved, .4);
        }
        lastTarget = target == null ? null : target.position();
    }

    private void follow(LivingEntity target) {
        String next = chain;
        chain = "";
        if (target == null || !target.isAlive() || !self.onGround() || CombatReactionService.isStaggered(self)
                || !self.hasLineOfSight(target)) return;
        var move = self.move(next);
        if (move.useRange().contains(self.position().subtract(target.position()).horizontalDistance()))
            self.forceMove(move.id());
    }

    private void dodge(LivingEntity target) {
        if (now() < dodgeAt || self.isMoveRunning() || !self.onGround() || self.distanceToSqr(target) > 25
                || !Footwork.movable(self) || !CombatSessionManager.strikeNear(target, self, 6)) return;
        Vec3 side = Footwork.left(Footwork.direction(target.position(), self.position()));
        int first = self.getRandom().nextBoolean() ? 1 : -1;
        for (int sign : new int[]{first, -first}) {
            if (!Footwork.clear(self, self.position(), self.position().add(side.scale(2.4 * sign)), Footwork.Medium.GROUND)) continue;
            dodgeAt = now() + 120;
            push(side.scale(.7 * sign), .2);
            self.showMotion(MotionCue.STEP, 8, sign);
            return;
        }
    }

    // ---- 招式 ------------------------------------------------------------------------------

    boolean allows(UndeadRules.Action action, LivingEntity target) {
        if (action.chained() || !action.suits(grade())) return false;
        return switch (action.when()) {
            case "airborne" -> target != null && !target.onGround()
                    && target.getY() - self.getY() > 1.2 && target.getY() - self.getY() < 5.5;
            case "night" -> self.level().isNight();
            default -> true;
        };
    }

    void moveTick(BeastMoveDefinition move, UndeadRules.Action action, int tick, LivingEntity target) {
        if (tick == 0) opening(action, target);
        if (action.mode().equals("arrow")) {
            if (tick < move.turnLockTick() && realm() >= FOUNDATION && move.lunge().up() == 0) stroll();
            if (tick == move.turnLockTick()) aim(action, target);
        }
        double step = action.step(tick);
        if (step > 0 && self.onGround()) push(BeastGeometry.forward(self.facing()).scale(step / 2.2), 0);
        double dash = action.dash(tick);
        if (dash > 0) {
            boolean spent = self.moveHit();
            Vec3 ahead = BeastGeometry.forward(self.facing()).scale(spent ? 0 : dash);
            self.setDeltaMovement(ahead.x, self.getDeltaMovement().y, ahead.z);
            self.hasImpulse = true;
            puff(ParticleTypes.LARGE_SMOKE, self.position().add(0, .3, 0), 4, .25);
        } else if (action.dash(tick + 8) > 0) puff(ParticleTypes.SMOKE, self.position().add(0, .1, 0), 4, .35);
        switch (action.animation()) {
            case "bell" -> {
                if (action.strikesAt(tick)) ring(target, tick == action.strikes().getLast());
                if (has("wandering_corpse", NASCENT) && target != null && self.onGround()) {
                    Vec3 ahead = Footwork.direction(self.position(), target.position()).scale(.1);
                    self.setDeltaMovement(ahead.x, self.getDeltaMovement().y, ahead.z);
                }
            }
            case "ice_pounce" -> {
                if (has("beiyuan_corpse", FOUNDATION) && tick > move.lunge().tick() && tick <= move.lunge().tick() + 12
                        && tick % 4 == 0) self.addField("ice", self.position());
            }
            case "tide_palm" -> {
                if (has("donghai_corpse", CORE) && tick >= 4 && tick < move.windupTicks()) lament(tick);
            }
            default -> { }
        }
    }

    /** 起手时的准备：骸弓布套索、号令同伴。 */
    private void opening(UndeadRules.Action action, LivingEntity target) {
        if (!action.mode().equals("arrow")) return;
        if (has("bone_archer", NASCENT) && now() >= nooseAt) {
            nooseAt = now() + 160;
            self.addField("noose", self.position());
        }
        if (has("zhongzhou_bone_archer", NASCENT) && now() >= commandAt && target != null) {
            commandAt = now() + 160;
            sound(SoundEvents.RAID_HORN.value(), 4, 1.3F);
            for (var ally : allies(ALLY_RANGE)) if (ally.variant().archer() && !ally.isMoveRunning() && ally.mayHit(target)) {
                ally.setTarget(target);
                if (ally.onGround() && ally.hasLineOfSight(target)) ally.forceMove(ally.shot().id());
            }
        }
    }

    void moveEnded(BeastMoveDefinition move, UndeadRules.Action action, int tick) {
        chain = "";
        drift = 0;
        if (tick + 1 < move.totalTicks() || action.next().isEmpty() || action.nextOnMiss() && self.moveHit()) return;
        if (self.variant().action(action.next()).suits(grade())) chain = action.next();
    }

    /** 边走边拉弓，走到障碍前停下。 */
    private void stroll() {
        if (!self.onGround()) return;
        if (drift == 0) drift = self.getRandom().nextBoolean() ? 1 : -1;
        Vec3 side = Footwork.left(BeastGeometry.forward(self.getYRot())).scale(.12 * drift);
        if (!Footwork.clear(self, self.position(), self.position().add(side.scale(6)), Footwork.Medium.GROUND)) {
            drift = -drift;
            return;
        }
        self.setDeltaMovement(side.x, self.getDeltaMovement().y, side.z);
    }

    /** 锁向时按目标这一刻的走向算好落点，之后变向就能躲开。 */
    private void aim(UndeadRules.Action action, LivingEntity target) {
        lead = Vec3.ZERO;
        if (target == null) return;
        double speed = UndeadRules.get().number(action.projectile().equals("arc") ? "arc_speed" : "projectile_speed");
        double time = target.position().subtract(self.position()).horizontalDistance() / speed
                + action.strikes().getFirst() - self.moveClock();
        Vec3 ahead = targetVelocity.scale(time);
        double limit = 5 / Math.max(5, ahead.length());
        lead = new Vec3(ahead.x * limit, realm() >= NASCENT && !target.onGround() ? ahead.y * limit : 0, ahead.z * limit);
        Vec3 point = target.position().add(lead).subtract(self.position());
        if (point.horizontalDistanceSqr() > .25) self.face(BeastGeometry.yawToward(point.x, point.z));
    }

    // ---- 走位 ------------------------------------------------------------------------------

    double chaseScale() {
        if (has("donghai_corpse", FOUNDATION) && self.isInWaterOrRain()) return 1.3;
        return has("zhongzhou_corpse", CORE) && !armored() ? 1.2 : 1;
    }

    /** 被贴近时跳开。返回是否已经起跳。 */
    boolean leapBack(LivingEntity target) {
        if (realm() < FOUNDATION || now() < leapAt || !self.onGround()) return false;
        Vec3 away = Footwork.direction(target.position(), self.position());
        if (!Footwork.clear(self, self.position(), self.position().add(away.scale(3.5)), Footwork.Medium.GROUND)) return false;
        leapAt = now() + 70;
        push(away.scale(.85), .42);
        self.showMotion(MotionCue.RETREAT, 12, 1);
        return true;
    }

    /** 下一处放箭的位置，没有合适的就返回空。 */
    Vec3 stand(LivingEntity target, boolean retreat) {
        Vec3 away = Footwork.direction(target.position(), self.position());
        if (has("zhongzhou_bone_archer", NASCENT)) {
            var guard = partner("zhongzhou_corpse");
            if (guard != null) {
                Vec3 behind = ground(guard.position().add(Footwork.direction(target.position(), guard.position()).scale(4)), 2);
                if (usable(behind, target)) return behind;
            }
        }
        if (!retreat && realm() >= CORE && self.getRandom().nextInt(3) > 0) {
            Vec3 best = null;
            for (int i = 0; i < 8; i++) {
                double angle = Math.PI * 2 * (i + self.getRandom().nextDouble()) / 8, reach = 3 + self.getRandom().nextDouble() * 4;
                Vec3 spot = ground(self.position().add(Math.cos(angle) * reach, 0, Math.sin(angle) * reach), 4);
                if (spot != null && spot.y > self.getY() + .9 && (best == null || spot.y > best.y) && usable(spot, target)) best = spot;
            }
            if (best != null) return best;
        }
        Vec3 side = Footwork.left(away);
        int first = self.getRandom().nextBoolean() ? 1 : -1;
        for (int sign : new int[]{first, -first}) {
            double reach = 2 + self.getRandom().nextDouble();
            Vec3 spot = ground(self.position().add(retreat ? away.scale(3.5).add(side.scale(sign)) : side.scale(sign * reach)), 1.5);
            if (usable(spot, target)) return spot;
        }
        return null;
    }

    private Vec3 ground(Vec3 at, double span) { return Footwork.surface(self, at, span, span); }
    private boolean usable(Vec3 spot, LivingEntity target) {
        return spot != null && Footwork.fits(self, spot.add(0, .01, 0), Footwork.Medium.GROUND)
                && com.example.yuanxian.combat.runtime.CombatTargetLock.clear(self,
                        spot.add(0, self.getEyeHeight(), 0), target.getEyePosition());
    }

    // ---- 护身 ------------------------------------------------------------------------------

    /** 返回护身之后还剩的伤害，负数表示这一下完全挡住。 */
    float incoming(DamageSource source, float amount) {
        if (amount <= 0 || self.invulnerableTime > 10 || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || !(source.getEntity() instanceof LivingEntity attacker) || attacker == self) return amount;
        if (buried) emerge();
        Vec3 from = source.getSourcePosition();
        boolean ranged = source.is(DamageTypeTags.IS_PROJECTILE) || source.getDirectEntity() instanceof Projectile
                || source instanceof CombatImpact.RangedMob;
        boolean front = from != null && Footwork.direction(self.position(), from)
                .dot(BeastGeometry.forward(self.yBodyRot)) > .4;
        if (ranged && front && has("lingyue_bone_archer", FOUNDATION)) {
            sound(SoundEvents.SHIELD_BLOCK, 1, .7F);
            puff(ParticleTypes.CRIT, self.getEyePosition(), 6, .3);
            return -1;
        }
        if (!ranged && front && archer() && realm() >= NASCENT && now() >= parryAt && self.distanceToSqr(attacker) < 25
                && !CombatReactionService.isStaggered(self)) {
            parryAt = now() + 160;
            sound(SoundEvents.SHIELD_BLOCK, 1, 1.2F);
            puff(ParticleTypes.ENCHANTED_HIT, self.getEyePosition(), 10, .4);
            leapAt = 0;
            if (!self.isMoveRunning()) leapBack(attacker);
            return -1;
        }
        if (has("nanjiang_bone_archer", NASCENT) && now() >= umbrellaAt && amount >= self.getMaxHealth() * .15F) {
            umbrellaAt = now() + 400;
            sound(SoundEvents.FUNGUS_BREAK, 1.2F, .8F);
            puff(ParticleTypes.SPORE_BLOSSOM_AIR, self.getEyePosition(), 20, .5);
            amount *= .2F;
        }
        if (has("zhongzhou_corpse", NASCENT) && front && partner("zhongzhou_bone_archer") != null) amount *= .75F;
        if (has("ximo_corpse", CORE) && coat > 0) {
            coat--;
            coatHit = now();
            sound(SoundEvents.SAND_BREAK, 1, .8F);
            puff(sand(), self.getEyePosition(), coat == 0 ? 40 : 12, .4);
            amount *= .5F;
        }
        if (has("zhongzhou_corpse", CORE)) {
            if (clay < 0) clay = self.getMaxHealth() * .35F;
            if (clay > 0) {
                clay = Math.max(0, clay - amount);
                sound(clay == 0 ? SoundEvents.DECORATED_POT_SHATTER : SoundEvents.DECORATED_POT_HIT, 1.2F, .8F);
                puff(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.TERRACOTTA.defaultBlockState()),
                        self.getEyePosition(), clay == 0 ? 50 : 8, .4);
                amount *= .45F;
            } else amount *= 1.2F;
        }
        if (shield > 0) {
            float kept = Math.min(shield, amount);
            shield -= kept;
            amount -= kept;
            if (shield <= 0) {
                sound(SoundEvents.GLASS_BREAK, 1, .7F);
                if (has("moyu_corpse", NASCENT)) self.addField("lotus", self.position());
            }
            if (amount <= 0) return -1;
        }
        return amount;
    }

    /** 吸血超出气血上限的部分结成护盾。 */
    void leeched(float healed) {
        float extra = healed - (self.getMaxHealth() - self.getHealth());
        if (extra > 0 && has("moyu_corpse", CORE)) shield = Math.min(self.getMaxHealth() * .2F, shield + extra * 2);
    }

    // ---- 命中 ------------------------------------------------------------------------------

    void hit(LivingEntity victim, UndeadRules.Action action) {
        if (action.animation().equals("claw") && has("nanjiang_corpse", NASCENT)) {
            victim.addEffect(new MobEffectInstance(MobEffects.POISON, 110, 0), self);
            implants.putIfAbsent(victim.getUUID(), now() + 100);
        }
    }

    void arrowHit(LivingEntity victim) {
        if (has("beiyuan_bone_archer", FOUNDATION)) {
            Long last = chilled.put(victim.getUUID(), now());
            if (last != null && now() - last <= 40) {
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1), self);
                level().sendParticles(ParticleTypes.SNOWFLAKE, victim.getX(), victim.getY() + 1, victim.getZ(), 16, .3, .5, .3, .02);
            }
            if (chilled.size() > 8) chilled.values().removeIf(time -> now() - time > 40);
        }
        scent(victim);
    }

    /** 血腥味把附近的溺潮尸引过来。 */
    void scent(LivingEntity victim) {
        if (!has("donghai_bone_archer", FOUNDATION)) return;
        level().sendParticles(ParticleTypes.CRIMSON_SPORE, victim.getX(), victim.getY() + 1, victim.getZ(), 20, .4, .6, .4, 0);
        for (var ally : allies(24)) if (ally.variant().id().equals("donghai_corpse") && ally.mayHit(victim)) ally.setTarget(victim);
    }

    /** 寄下的蛊虫到时发作。清瘴丹清掉中毒，蛊虫也就死了。 */
    private void hatch() {
        for (var iterator = implants.entrySet().iterator(); iterator.hasNext();) {
            var entry = iterator.next();
            if (now() < entry.getValue()) continue;
            iterator.remove();
            if (!(level().getEntity(entry.getKey()) instanceof LivingEntity victim) || !victim.isAlive()
                    || !victim.hasEffect(MobEffects.POISON) || !self.mayHit(victim)) continue;
            level().sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, victim.getX(), victim.getY() + 1, victim.getZ(), 24, .3, .5, .3, .05);
            StatsRuntime.hurt(self, victim, new CombatImpact.RangedMob(self, victim.position()),
                    StatsRuntime.outgoing(self, self.getAttributeValue(Attributes.ATTACK_DAMAGE), 1.2));
        }
    }

    private void lament(int tick) {
        if (tick == 4) sound(SoundEvents.DROWNED_AMBIENT_WATER, 1.4F, .6F);
        Vec3 pull = self.position();
        double nearest = Double.MAX_VALUE;
        var origin = self.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-6, -2, -6), origin.offset(6, 1, 6))) {
            if (!level().getFluidState(pos).is(FluidTags.WATER)) continue;
            double distance = pos.distSqr(origin);
            if (distance < nearest) { nearest = distance; pull = pos.getCenter(); }
        }
        for (var victim : level().getEntitiesOfClass(LivingEntity.class, self.getBoundingBox().inflate(8), self::mayHit)) {
            if (CombatReactionService.steady(victim, null) || victim.position().distanceToSqr(pull) < 1.5) continue;
            Vec3 drag = Footwork.direction(victim.position(), pull).scale(.035);
            victim.push(drag.x, 0, drag.z);
            victim.hurtMarked = true;
        }
        if (tick % 4 == 0) puff(ParticleTypes.SPLASH, self.position().add(0, .4, 0), 12, .8);
    }

    // ---- 联动 ------------------------------------------------------------------------------

    private List<UndeadEntity> allies(double range) {
        return level().getEntitiesOfClass(UndeadEntity.class, self.getBoundingBox().inflate(range),
                other -> other != self && other.isAlive());
    }

    private UndeadEntity partner(String id) {
        return allies(14).stream().filter(other -> other.variant().id().equals(id))
                .min(Comparator.comparingDouble(self::distanceToSqr)).orElse(null);
    }

    private void ring(LivingEntity target, boolean last) {
        sound(SoundEvents.BELL_BLOCK, 1.6F, 1.7F);
        puff(ParticleTypes.SOUL, self.getEyePosition(), 4, .5);
        if (target == null) return;
        for (var ally : allies(ALLY_RANGE)) if (ally.mayHit(target)) {
            ally.setTarget(target);
            if (realm() >= NASCENT) ally.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100, 0), self);
        }
        if (last && realm() >= CORE) raise(target);
    }

    private void raise(LivingEntity target) {
        var records = FALLEN.get(self.level().dimension());
        if (records == null) return;
        records.removeIf(record -> now() - record.time() > FALLEN_TICKS || record.time() > now());
        var record = records.stream().filter(r -> r.point().distanceToSqr(self.position()) < 196)
                .min(Comparator.comparingDouble(r -> r.point().distanceToSqr(self.position()))).orElse(null);
        if (record == null || !(record.type().create(level()) instanceof UndeadEntity body)) return;
        records.remove(record);
        body.moveTo(record.point().x, record.point().y, record.point().z, self.getYRot(), 0);
        if (record.birth() != null) body.assignWildernessBirth(record.birth());
        body.setHealth(body.getMaxHealth() / 2);
        body.getPersistentData().putBoolean(RISEN, true);
        if (!level().addFreshEntity(body)) return;
        body.setTarget(target);
        level().sendParticles(ParticleTypes.SOUL, body.getX(), body.getY() + .8, body.getZ(), 24, .3, .6, .3, .02);
    }

    boolean risen() { return self.getPersistentData().getBoolean(RISEN); }

    void died() {
        if (!risen()) {
            var records = FALLEN.computeIfAbsent(self.level().dimension(), key -> new ArrayDeque<>());
            if (records.size() >= 16) records.removeFirst();
            records.addLast(new Fallen(self.position(), self.getType(), self.wildernessBirth().orElse(null), now()));
        }
        if (has("nanjiang_corpse", CORE)) allies(10).stream().filter(other -> other.getHealth() < other.getMaxHealth())
                .sorted(Comparator.comparingDouble(self::distanceToSqr)).limit(3).forEach(other -> {
            for (int i = 1; i <= 8; i++) {
                Vec3 at = self.position().lerp(other.position(), i / 8.0);
                level().sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, at.x, at.y + .4, at.z, 3, .1, .1, .1, 0);
            }
            other.heal(other.getMaxHealth() * .25F);
        });
    }

    // ---- 埋沙 ------------------------------------------------------------------------------

    private void bury(LivingEntity target) {
        if (buried) {
            self.getNavigation().stop();
            self.setDeltaMovement(0, self.getDeltaMovement().y, 0);
            if (self.tickCount % 8 == 0) puff(sand(), self.position().add(0, .1, 0), 5, .35);
            if (!onSand() || target != null && self.distanceToSqr(target) <= BURST_RANGE * BURST_RANGE) {
                emerge();
                if (target != null) chain = "spring";
            }
            return;
        }
        quiet = target == null && self.onGround() && onSand() && !Footwork.siege(self) ? quiet + 1 : 0;
        if (quiet > 80) {
            buried = true;
            quiet = 0;
            self.setInvisible(true);
            puff(sand(), self.position().add(0, .3, 0), 30, .4);
            sound(SoundEvents.SAND_PLACE, 1, .7F);
        }
    }

    private void emerge() {
        buried = false;
        self.setInvisible(false);
        puff(sand(), self.position().add(0, .8, 0), 60, .5);
        sound(SoundEvents.SAND_BREAK, 1.6F, .6F);
    }

    private boolean onSand() { return self.level().getBlockState(self.getOnPos()).is(BlockTags.SAND); }
    private static ParticleOptions sand() { return new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()); }

    // ---- 小工具 ----------------------------------------------------------------------------

    private void push(Vec3 horizontal, double up) {
        self.setDeltaMovement(horizontal.x, up > 0 ? up : self.getDeltaMovement().y, horizontal.z);
        self.hasImpulse = true;
    }
    private void puff(ParticleOptions particle, Vec3 at, int count, double spread) {
        level().sendParticles(particle, at.x, at.y, at.z, count, spread, spread * .6, spread, .01);
    }
    private void sound(SoundEvent event, float volume, float pitch) { self.playSound(event, volume, pitch); }
}
