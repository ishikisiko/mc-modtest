package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.art.MentorshipSwordArt;
import com.example.yuanxian.combat.art.MentorshipSwordArt.Kind;
import com.example.yuanxian.combat.foundation.ShieldRuntime;
import com.example.yuanxian.combat.network.CombatArtStatePayload;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatAim;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.combat.runtime.CombatWaveResolver;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime;
import com.example.yuanxian.wilderness.dungeon.DungeonRuntime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** 起手仍属于兵器会话。出剑后沿用本次施放的心法和耐久记录，后续普攻不会重置剑阵。 */
public final class MentorshipSwordFields {
    private record Key(UUID owner, ResourceLocation art, boolean spirit) {}
    record Aim(MentorshipSwordArt spec, Vec3 center, Vec3 direction) {}
    private static final Map<Key, Field> ACTIVE = new LinkedHashMap<>();

    private MentorshipSwordFields() {}

    static Aim prepare(LivingEntity actor, ArtDefinition art, MentorshipSwordArt spec) {
        Vec3 look = actor.getLookAngle();
        Vec3 forward = Vec3.directionFromRotation(0, actor.getYRot());
        Vec3 center = actor.position();
        if (spec.kind() == Kind.SANCTUARY) {
            double range = TechniqueCombatGrowth.of(actor, art.id()).reach(spec.range());
            var eye = actor.getEyePosition();
            var hit = GoldenCoreGeometry.clip(actor, eye, eye.add(look.scale(range)));
            if (hit == null || hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != Direction.UP)
                return null;
            center = hit.getLocation();
        } else if (spec.kind() == Kind.BARRAGE) {
            var path = GoldenCoreGeometry.groundPath(actor, center, forward, spec.range());
            if (path.size() < 2) return null;
            center = path.getLast();
        }
        return new Aim(spec, center, spec.kind() == Kind.SWEEP ? look : forward);
    }

    static void release(LivingEntity actor, ArtDefinition art, Aim aim, TechniqueCombatGrowth growth, CombatSession session) {
        var kind = aim.spec().kind();
        if ((kind == Kind.SANCTUARY || kind == Kind.BARRAGE)
                && !GoldenCoreGeometry.clear(actor, actor.getEyePosition(), aim.center().add(0, .35, 0))) return;
        var field = new Field(actor, art, aim, growth, session.waveLedger(), null);
        ACTIVE.put(field.key, field);
    }

    static void releaseSpirit(ServerPlayer owner, ArtDefinition art, Aim aim, TechniqueCombatGrowth growth,
                              CombatSession session, SwordSpell sword) {
        var field = new Field(owner, art, aim, growth, session.waveLedger(), sword);
        ACTIVE.put(field.key, field);
    }

    static void tick(MinecraftServer server) {
        // 伤害回调可能使施术者死亡、换界，或结束本场比试。
        for (var field : List.copyOf(ACTIVE.values())) {
            if (field.level.getServer() != server || !field.valid() || !field.advance())
                ACTIVE.remove(field.key, field);
        }
    }

    static void forget(UUID actor) { ACTIVE.keySet().removeIf(key -> key.owner().equals(actor)); }
    public static void forgetSpirit(UUID actor) {
        ACTIVE.keySet().removeIf(key -> key.spirit() && key.owner().equals(actor));
    }
    static void clear() { ACTIVE.clear(); }

    /** 按真实撞击对象扣一柄飞剑，擦过、射出、射中墙面及友军的箭都不扣。 */
    public static void intercept(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof AbstractArrow arrow) || arrow.level().isClientSide()
                || arrow.isRemoved() || arrow instanceof ThrownTrident || ACTIVE.isEmpty()
                || !(event.getRayTraceResult() instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity victim)
                || arrow.getOwner() instanceof LivingEntity shooter && !CombatActors.mayHarm(shooter, victim)) return;
        Field ward = null;
        for (var field : ACTIVE.values()) {
            if (field.remaining <= 0 || !field.covers(victim)) continue;
            ward = field;
            if (field.spec.kind() == Kind.ORBIT) break;
        }
        if (ward == null) return;
        ward.remaining--;
        event.setCanceled(true);
        arrow.discard();
        ward.defended(victim);
    }

    public static void protect(LivingDamageEvent.Pre event) {
        var victim = event.getEntity();
        if (victim.level().isClientSide() || ACTIVE.isEmpty() || event.getNewDamage() <= 0
                || ShieldRuntime.bypassesShields(event.getSource()) || event.getSource().is(DamageTypeTags.BYPASSES_SHIELD)
                || !(event.getSource().getEntity() instanceof LivingEntity enemy) || !CombatActors.mayHarm(enemy, victim)) return;
        for (var field : ACTIVE.values()) {
            if (field.spec.kind() != Kind.SANCTUARY || !field.covers(victim)) continue;
            event.setNewDamage((float) (event.getNewDamage() * (1 - field.spec.reduction())));
            field.defended(victim);
            return; // 同伴的护山阵重叠也只减伤一次。
        }
    }

    private static final class Field {
        final Key key;
        final LivingEntity actor;
        final ArtDefinition art;
        final MentorshipSwordArt spec;
        final TechniqueCombatGrowth growth;
        final CombatSession hits;
        final SwordSpell sword;
        final Vec3 direction;
        final ItemStack held;
        final int slot;
        final ServerLevel level;
        final long born;
        final double radius;
        Vec3 center;
        int remaining;
        boolean awarded;

        Field(LivingEntity actor, ArtDefinition art, Aim aim, TechniqueCombatGrowth growth, CombatSession hits, SwordSpell sword) {
            this.key = new Key(actor.getUUID(), art.id(), sword != null);
            this.sword = sword;
            this.actor = actor;
            this.art = art;
            this.spec = aim.spec();
            this.growth = growth;
            this.hits = hits;
            this.direction = aim.direction();
            this.held = actor.getMainHandItem();
            this.slot = CombatCaster.slot(actor);
            this.level = CombatCaster.level(actor);
            this.born = level.getGameTime();
            this.radius = spec.kind() == Kind.SWEEP ? growth.width(spec.radius()) : growth.radius(spec.radius());
            this.center = spec.kind() == Kind.SWEEP && sword == null ? actor.position().add(0, art.phases().getFirst().height(), 0) : aim.center();
            this.remaining = spec.arrows();
        }

        boolean valid() {
            if (ACTIVE.get(key) != this || level != actor.level() || level.getGameTime() - born >= spec.durationTicks()
                    || !level.hasChunkAt(BlockPos.containing(center))) return false;
            if (sword != null) return sword.valid();
            return CombatCaster.active(actor) && actor.getMainHandItem() == held && CombatCaster.slot(actor) == slot
                    && CombatArtActions.authorized(actor, art);
        }

        boolean covers(LivingEntity target) {
            if (target.level() != level) return false;
            if (spec.kind() == Kind.ORBIT) return actor == target && valid();
            return spec.kind() == Kind.SANCTUARY && GoldenCoreGeometry.withinRadius(center, target.getBoundingBox(), radius)
                    && AscendantArts.friend(actor, target) && valid()
                    && GoldenCoreGeometry.clear(actor, center.add(0, .8, 0), GoldenCoreGeometry.point(target));
        }

        void defended(LivingEntity target) {
            GoldenCoreGeometry.markTarget(actor, art, target, false);
            DungeonRuntime.supported(actor, target);
            award();
        }

        void award() {
            if (awarded || sword != null) return;
            awarded = true;
            TechniqueGrowthRuntime.hit(actor, art.id());
        }

        boolean advance() {
            int age = (int) (level.getGameTime() - born);
            if (spec.kind() == Kind.ORBIT) {
                if (remaining == 0) return false;
                center = actor.position();
            }
            if (spec.kind() == Kind.SWEEP) return sweep(age);
            if (age % spec.intervalTicks() == 0) {
                cue(age);
                if (spec.kind() == Kind.BARRAGE) {
                    var enemies = GoldenCoreGeometry.inArea(actor, hits, center, radius);
                    for (var target : CombatTargets.firstDistinct(enemies, CombatTargets::hitId, growth.targets(spec.targets())))
                        strike(target);
                }
            }
            return true;
        }

        boolean sweep(int age) {
            var extents = CombatWaveResolver.extents(direction, hits.facingYaw(), radius, spec.halfHeight());
            var next = center.add(direction.scale(growth.reach(spec.range()) / spec.durationTicks()));
            int maximum = growth.targets(spec.targets());
            var result = CombatWaveResolver.resolve(actor, hits, center, next, extents, maximum);
            center = result.position();
            cue(age);
            for (var contact : result.contacts()) {
                if (hits.markAttempted(CombatTargets.hitId(contact.target()))) strike(contact.target());
            }
            return !result.blocked() && hits.remainingTargetCapacity(maximum) > 0;
        }

        void strike(Entity target) {
            if (!valid()) return;
            if (sword != null) {
                if (sword.damage(target, spec.damage() * growth.damage()) > 0 && valid()) push(target);
                return;
            }
            TechniqueGrowthRuntime.withCombatAction(hits.heartContact(), () -> {
                float dealt = RealmArtCombat.hit(actor, target, art, hits, spec.damage() * growth.damage(), 0, !awarded);
                if (dealt <= 0 || !valid()) return;
                award();
                push(target);
            });
        }

        void push(Entity target) {
            if (spec.push() > 0 && target instanceof LivingEntity living && RealmArtCombat.canDisplace(actor, living))
                GoldenCoreGeometry.step(living, direction, spec.push() * RealmArtCombat.displacementFactor(actor, living));
        }

        void cue(int age) {
            var cue = new CombatArtStatePayload(
                    actor.getId(), art.id(), CombatArtStatePayload.PHASE_FRAME, 0, age, hits.revision(),
                    level.getGameTime(), center, hits.facingYaw(), 0, growth.stage(), growth.steps(), CombatAim.pitch(direction));
            if (sword == null) PacketDistributor.sendToPlayersTrackingEntityAndSelf(actor, cue);
            else sword.send(cue);
        }
    }
}
