package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.art.ArtMath;
import com.example.yuanxian.combat.art.LockedSwordDefinition;
import com.example.yuanxian.combat.art.MentorshipSwordArt;
import com.example.yuanxian.combat.definition.CombatSkillDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.network.CombatArtStatePayload;
import com.example.yuanxian.combat.runtime.ArtHitResolver;
import com.example.yuanxian.combat.runtime.CombatAim;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatImpact;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.combat.runtime.CombatWaveResolver;
import com.example.yuanxian.combat.runtime.LockedSwordTargets;
import com.example.yuanxian.combat.runtime.SwordArmorBreak;
import com.example.yuanxian.cultivation.fate.SwordSpirit;
import com.example.yuanxian.cultivation.fate.SwordSpiritNetwork;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** 剑自己的出招记录。与主人的 CombatSession 分离，但沿用原招的动作、弹道、剑阵和逐目标命中上限。 */
public final class SwordSpell {
    private static final ResourceLocation WEAPON = ResourceLocation.parse("yuanxian:primordial_companion_sword");
    private final SwordSpirit spirit;
    private final ServerPlayer owner;
    private final SwordLesson lesson;
    private final TechniqueCombatGrowth growth;
    private final CombatSession.HeartContact contact;
    private final Entity target;
    private final Vec3 direction, anchor;
    private final float yaw, pitch;
    private final long born;
    private Vec3 focus, wavePosition;
    private CombatSession session;
    private RealmArtCast realm;
    private int phase, phaseAge, pulse;
    private boolean counter;

    public static SwordSpell prepare(SwordSpirit spirit, SwordLesson lesson, Vec3 focus, LivingEntity enemy) {
        if (lesson.role() == SwordLesson.Role.WARD || lesson.role() == SwordLesson.Role.SANCTUARY)
            return new SwordSpell(spirit, lesson, focus, null);
        if (enemy == null) return null;
        var target = spirit.aim(enemy, focus);
        if (target == null || !spirit.mayStrike(target, focus)) return null;
        return new SwordSpell(spirit, lesson, focus, target);
    }

    private SwordSpell(SwordSpirit spirit, SwordLesson lesson, Vec3 focus, Entity target) {
        this.spirit = spirit;
        this.owner = spirit.owner();
        this.lesson = lesson;
        this.focus = this.wavePosition = focus;
        this.target = target;
        this.anchor = target == null ? owner.position() : target.position();
        this.direction = target == null ? owner.getLookAngle() : CombatTargetLock.point(target).subtract(focus).normalize();
        this.yaw = CombatAim.yaw(direction, owner.getYRot());
        this.pitch = CombatAim.pitch(direction);
        this.born = owner.level().getGameTime();
        this.growth = TechniqueCombatGrowth.of(owner, lesson.id());
        this.contact = new CombatSession.HeartContact(lesson.id());
        beginPhase();
        if (lesson.art() != null && lesson.art().realmTimeline().isPresent())
            realm = new RealmArtCast(owner, lesson.art(), session, true, this);
    }

    private void beginPhase() {
        var styles = CombatStyles.bundled();
        session = new CombatSession(styles.styleForItem(WEAPON).orElseThrow());
        var move = lesson.wave() == null ? lesson.art().move(phase, growth) : lesson.wave().releaseMove(styles, 0);
        session.startExternal(move, owner.level().getGameTime(), WEAPON, owner.level().dimension().location(), yaw, true, contact);
        phaseAge = 0;
    }

    public ResourceLocation id() { return lesson.id(); }
    public Vec3 focus() { return focus; }
    public Vec3 direction() { return direction; }
    public boolean valid() { return spirit.hasLesson(id()); }
    float yaw() { return yaw; }
    Entity target() { return target; }
    RealmArtGeometry.Plane plane() { return new RealmArtGeometry.Plane(focus.add(0, -1.05, 0), yaw); }

    boolean visible(Entity entity, double range) {
        return entity != null && entity.getBoundingBox().distanceToSqr(focus) <= range * range && spirit.mayStrike(entity, focus);
    }

    boolean move(Vec3 delta) {
        var next = focus.add(delta);
        if (!CombatTargetLock.clear(owner, focus, next) || !owner.level().getWorldBorder().isWithinBounds(BlockPos.containing(next)))
            return false;
        focus = next;
        return true;
    }

    void send(CombatArtStatePayload cue) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(owner,
                new SwordSpiritNetwork.Spell(owner.getUUID(), owner.level().dimension().location(), cue));
    }

    private void cue(int kind, Vec3 point) {
        send(new CombatArtStatePayload(owner.getId(), id(), kind, phase, phaseAge, session.revision(),
                owner.level().getGameTime(), point, yaw, 0, growth.stage(), growth.steps(), pitch));
    }

    public void start() {
        if (lesson.art() == null) return;
        cue(CombatArtStatePayload.START, lesson.art().lock().isPresent() ? anchor : plane().origin());
        if (realm != null) realm.begin();
        MentorshipSwordArt.find(id()).ifPresent(spec -> {
            Vec3 at = switch (spec.kind()) {
                case SWEEP -> focus;
                case BARRAGE -> anchor;
                case ORBIT, SANCTUARY -> owner.position();
            };
            var aim = new MentorshipSwordFields.Aim(spec, at, direction);
            MentorshipSwordFields.releaseSpirit(owner, lesson.art(), aim, growth, session, this);
        });
    }

    public void stop() {
        if (lesson.art() != null) cue(CombatArtStatePayload.STOP, plane().origin());
    }

    float damage(Entity enemy, double scale) {
        if (!(CombatTargets.owner(enemy) instanceof LivingEntity living) || !valid()) return 0;
        float before = living.getHealth();
        if (!spirit.spellHit(enemy, focus, scale * RealmArtCombat.pvpDamage(owner, enemy), contact)) return 0;
        return Math.max(0, before - living.getHealth());
    }

    public boolean tick() {
        int age = (int) (owner.level().getGameTime() - born);
        if (lesson.wave() != null) return wave(lesson.wave(), age);
        if (realm != null) {
            realm.resolve(age);
            return age + 1 < realm.spec.length();
        }
        if (MentorshipSwordArt.find(id()).isPresent()) return false;
        var lock = lesson.art().lock().orElse(null);
        if (lock != null) return locked(lock, age);
        return combination();
    }

    private boolean combination() {
        var art = lesson.art();
        var move = session.currentMove();
        var shape = growth.phase(art.phases().get(phase));
        var feet = focus.add(0, -shape.height(), 0);
        if (move.isActiveTick(phaseAge)) {
            if (phaseAge == move.activeStartTick()) cue(CombatArtStatePayload.PULSE, feet);
            for (var hit : ArtHitResolver.resolve(owner, session, shape, feet, yaw, pitch)) {
                Entity enemy = hit.target();
                if (!session.markAttempted(CombatTargets.hitId(enemy))) continue;
                double scale = shape.damage() * growth.damage() * (counter ? art.counterMultiplier() : 1);
                if (damage(enemy, scale) > 0 && enemy instanceof LivingEntity body && RealmArtCombat.canDisplace(owner, body)) {
                    var push = shape.shape().equals("ring") ? body.position().subtract(feet) : direction;
                    GoldenCoreGeometry.step(body, GoldenCoreGeometry.horizontal(push),
                            move.reaction().slideDistance() * RealmArtCombat.displacementFactor(owner, body));
                }
            }
        }
        if (++phaseAge < move.totalTicks()) return true;
        if (phase + 1 >= art.phases().size()) return false;
        phase++;
        beginPhase();
        cue(CombatArtStatePayload.START, feet);
        return true;
    }

    private boolean locked(LockedSwordDefinition lock, int age) {
        boolean array = lock.mode().equals("array");
        double range = growth.reach(lock.range());
        if (array ? anchor.distanceToSqr(focus) > range * range : !visible(target, range)) return false;
        Vec3 point = array ? anchor : target.position();
        double radius = growth.radius(lock.radius());
        int maximum = growth.targets(lesson.art().phases().getFirst().targets());
        if (pulse < lock.strikes() && age % lock.telegraphInterval() == 0) {
            cue(CombatArtStatePayload.WARD, point);
            if (array && lock.slowTicks() > 0) {
                for (var part : LockedSwordTargets.inArray(owner, session, point, radius, maximum, e -> spirit.mayStrike(e, focus))) {
                    if (CombatTargets.owner(part) instanceof LivingEntity living && !CombatDodgeService.isDodging(living))
                        living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                                lock.slowTicks(), lock.slowAmplifier(), false, false, true), owner);
                }
            }
        }
        if (!lock.strikeDue(age, pulse)) return age + 1 < lock.totalTicks();
        var victims = array ? LockedSwordTargets.inArray(owner, session, point, radius, maximum, e -> spirit.mayStrike(e, focus))
                : lock.hasSplash() ? LockedSwordTargets.impact(owner, session, target, point, radius, maximum) : List.of(target);
        double scale = lesson.art().phases().getFirst().damage() * lock.pulseMultiplier(pulse++) * growth.damage();
        for (var part : victims) {
            if (!(CombatTargets.owner(part) instanceof LivingEntity living)) continue;
            double fraction = CombatDodgeService.lockedArtDamageFraction(living);
            double impact = lock.targetMultiplier(CombatTargets.hitId(part) == CombatTargets.hitId(target));
            if (damage(part, scale * impact * (fraction == 0 ? 1 : fraction)) > 0 && lock.armorBreakFraction() > 0)
                SwordArmorBreak.apply(living, lock.armorBreakFraction() * fraction, lock.armorBreakTicks());
        }
        cue(CombatArtStatePayload.PULSE, point);
        return age + 1 < lock.totalTicks();
    }

    private boolean wave(CombatSkillDefinition wave, int age) {
        int flight = age - wave.releaseDelay(0);
        if (flight < 0) return true;
        if (flight == 0) owner.serverLevel().playSound(null, BlockPos.containing(focus), SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, .6f, 1.2f);
        double distance = Math.min(wave.speed(), growth.reach(wave.range()) - flight * wave.speed());
        if (distance <= 0) return false;
        double width = growth.width(wave.halfWidth());
        var size = CombatWaveResolver.extents(direction, yaw, width, wave.halfHeight());
        int maximum = growth.targets(wave.maximumTargets());
        var path = CombatWaveResolver.resolve(owner, session, wavePosition, wavePosition.add(direction.scale(distance)), size, maximum);
        wavePosition = path.position();
        for (var hit : path.contacts()) {
            if (session.markAttempted(CombatTargets.hitId(hit.target())))
                damage(hit.target(), wave.damageMultiplier() * growth.damage());
        }
        owner.serverLevel().sendParticles(ParticleTypes.END_ROD, wavePosition.x, wavePosition.y, wavePosition.z, 6,
                width * Math.abs(direction.z) / 2, .08, width * Math.abs(direction.x) / 2, .01);
        return !path.blocked() && session.remainingTargetCapacity(maximum) > 0;
    }

    public boolean guard(LivingIncomingDamageEvent event) {
        if (!valid()) return false;
        if (realm != null) return realm.guard(event, (int) (owner.level().getGameTime() - born));
        var art = lesson.art();
        var source = event.getSource();
        if (art == null || event.getEntity() != owner || owner.distanceToSqr(focus) > lesson.range() * lesson.range()
                || !ArtMath.guarding(phase, phaseAge, session.currentMove().activeStartTick(), art.guardReduction())
                || source.is(DamageTypeTags.BYPASSES_SHIELD) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.getSourcePosition() == null || !(source.getEntity() instanceof LivingEntity enemy)
                || !CombatImpact.enemy(owner, enemy)) return false;
        var delta = source.getSourcePosition().subtract(owner.position());
        if (!ArtMath.inArc(delta.x, delta.z, yaw, art.guardArc())) return false;
        event.setAmount((float) (event.getAmount() * (1 - art.guardReduction())));
        counter = true;
        return true;
    }

    public boolean intercept(AbstractArrow arrow, LivingEntity attacker) {
        return realm != null && valid() && arrow.distanceToSqr(focus) <= Math.pow(realm.spec.range() + 4, 2)
                && realm.projectile(arrow, attacker, (int) (owner.level().getGameTime() - born));
    }
}
