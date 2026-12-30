package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.art.RealmArtTimeline;
import com.example.yuanxian.combat.art.RealmArtTimeline.Footprint;
import com.example.yuanxian.combat.art.RealmArtTimeline.Form;
import com.example.yuanxian.combat.art.RealmArtTimeline.Mode;
import com.example.yuanxian.combat.art.RealmArtTimeline.Phase;
import com.example.yuanxian.combat.art.RealmArtTimeline.Strike;
import com.example.yuanxian.combat.art.RealmArtTimeline.Trigger;
import com.example.yuanxian.combat.elemental.ElementalEffects;
import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.combat.network.CombatArtStatePayload;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.combat.runtime.CombatAim;
import com.example.yuanxian.combat.runtime.CombatSeekingShot;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.combat.runtime.CombatTargetingRules;
import com.example.yuanxian.combat.runtime.CombatWaveResolver;
import net.minecraft.core.particles.DustParticleOptions;
import org.joml.Vector3f;

import static com.example.yuanxian.combat.runtime.CombatTargetingRules.Mode.*;
import com.example.yuanxian.combat.runtime.CombatHitResolver;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.combat.runtime.SwordArmorBreak;
import com.example.yuanxian.stats.DamageType;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueVariantData;
import com.example.yuanxian.wilderness.ExpeditionCombat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** One accepted cast in the existing combat session. Only server contacts can change combat state. */
final class RealmArtCast {
    private static final Set<String> TOP_DOWN = Set.of("rain", "cityRain", "splitMountain", "swords",
            "meteor", "pressure", "hangingRoof", "fireBeacons");
    private static final Set<String> GROUND_ATTACKS = Set.of("yinman_shu", "dileng_shu", "liushi_pujie",
            "tadi_huizhen", "dimai_fanzhe", "dimai_helong");
    private static final Set<String> ONE_GUARD_PER_FRIEND = Set.of("huiying_xiefeng", "fulong_zhenshen",
            "jincheng_zhujia", "xuangui_fuhai", "fuyue_hutai", "budong_shancheng");
    private static final Set<String> SCREENS = Set.of("shield", "dome", "mirror", "bell", "returnMirror",
            "swordwall", "hangingRoof", "ridgeDoor", "scabbard");
    private record Contact(Entity target, Footprint part, Vec3 point, boolean peak, double order) {}
    private record Reflection(RealmArtGeometry.Plane outgoing, RealmArtGeometry.Plane returning, Footprint forward) {}
    final LivingEntity caster;
    final ArtDefinition art;
    final RealmArtTimeline spec;
    final CombatSession session;
    private final SwordSpell sword;
    RealmArtGeometry.Plane start;
    private final Map<Integer,Integer> hits = new HashMap<>();
    private final Map<Integer,Map<Integer,Integer>> groupHits = new HashMap<>();
    private final Map<Integer,Vec3> before = new HashMap<>();
    private final Map<Phase, RealmArtGeometry.Plane> displacedPhases = new HashMap<>();
    private final Map<Phase, Set<UUID>> guarded = new HashMap<>();
    private final Set<Integer> dots = new HashSet<>();
    private final double elementalBase;
    private final boolean mirroredStep;
    final TechniqueCombatGrowth growth;
    private final TechniqueVariantData.Route variant;
    private final double moveFactor;
    private boolean variantUsed;
    private final Reflection reflection;
    private final RealmArtTargeting targeting;
    private final List<Flight> flights = new ArrayList<>();
    private final Map<Integer, Vec3> endpoints = new HashMap<>();
    private final Set<Integer> warnedPhases = new HashSet<>();
    private record Flight(Strike strike, Phase phase, RealmArtGeometry.Area area, CombatSeekingShot shot,
                          Set<Integer> attempted) {}
    private Vec3 stillPosition;
    private Vec3 throwTo;
    private boolean movedIntoWall;
    private final boolean groundedAtStart;
    private int intercepted;
    private boolean attemptedCounter;
    private boolean anyDamage;
    private int currentFrame;

    RealmArtCast(LivingEntity caster, ArtDefinition art, CombatSession session, boolean paid) {
        this(caster, art, session, paid, null);
    }

    RealmArtCast(LivingEntity caster, ArtDefinition art, CombatSession session, boolean paid, SwordSpell sword) {
        this.caster = caster;
        this.sword = sword;
        this.art = art;
        this.spec = art.realmTimeline().orElseThrow();
        this.session = session;
        this.growth = TechniqueCombatGrowth.of(caster, art.id());
        var terminal = spec.phases().get(spec.strikes().getLast().phase());
        variant = MasteryVariants.route(art, terminal.area().form() == Form.RING
                || terminal.area().form() == Form.DISC, spec.strikes().size() > 1);
        double total = 0;
        for (int i = 1; i < spec.movement().size(); i++)
            total += spec.movement().get(i).subtract(spec.movement().get(i - 1)).horizontalDistance();
        moveFactor = total > 1e-6 ? growth.step(total) / total : 1;
        start = sword == null ? new RealmArtGeometry.Plane(caster.position(), caster.getYRot()) : sword.plane();
        stillPosition = start.origin();
        targeting = new RealmArtTargeting(caster, spec, growth, sword);
        elementalBase = art.elementType().map(element -> RealmArtCombat.base(caster, element, paid)).orElse(0.0);
        mirroredStep = sword == null && named("cuobu_zhan") && com.example.yuanxian.combat.runtime.AirMovement.sneaking(caster);
        groundedAtStart = caster.onGround();
        if (spec.strikes().stream().anyMatch(s -> s.condition() == RealmArtTimeline.Peak.CHARGING)) {
            for (var actor : CombatCaster.level(caster).getEntities(caster, caster.getBoundingBox().inflate(15),
                    e -> CombatTargets.owner(e) instanceof LivingEntity && CombatActors.mayHarm(caster, CombatTargets.owner(e)))) {
                before.put(CombatTargets.hitId(actor), actor.position());
            }
        }
        reflection = named("zhelang_shu") ? planReflection() : null;
    }

    private boolean named(String id) { return spec.id().getPath().equals(id); }

    void begin() {
        if (named("zhelang_shu")) {
            // The return wave uses the actual wall and reflection normal.
            if (reflection == null) cue(CombatArtStatePayload.PHASE_FRAME, 1, start.origin(), caster.getYRot(), 0);
            else {
                phaseCue(0, reflection.outgoing());
                phaseCue(1, reflection.returning());
            }
        }
    }

    boolean hasDamage() { return anyDamage; }

    boolean moving() {
        if (targeting.air != null && targeting.air.path != null) return targeting.air.path.moving();
        return spec.ride() && currentFrame > 0 && currentFrame < spec.movement().size()
                && moveSample(currentFrame).distanceToSqr(moveSample(currentFrame - 1)) >= 1e-6;
    }

    boolean pending(int frame) {
        return !flights.isEmpty() || spec.phases().stream().anyMatch(p -> p.startTick() > currentFrame && p.startTick() >= frame)
                || spec.strikes().stream().anyMatch(s -> s.tick() >= frame
                        || s.tick() < 0 && spec.phases().get(s.phase()).endTick() >= frame);
    }

    /** 只移动尚未发力的起点。已落地的阵法、反射点与发出的招式保留原坐标。 */
    void resumeAfterDodge() {
        if (targeting.air != null || currentFrame >= spec.firstStrike() || reflection != null) return;
        start = new RealmArtGeometry.Plane(caster.position(), start.yaw());
        stillPosition = start.origin();
        displacedPhases.clear();
    }

    boolean resolve(int frame) {
        currentFrame = frame;
        if (targeting.air != null && targeting.air.path != null) {
            var path = targeting.air.path;
            path.advance(frame, targeting.visiblePrimary(), moveSample(frame).subtract(moveSample(frame - 1)));
            movedIntoWall = path.stopped();
        } else if (spec.ride() && frame > 0 && frame < spec.movement().size()) locomotion(frame);
        phasePositions(frame);
        prepareTargeting(frame);
        advanceFlights();
        for (int i = 0; i < spec.phases().size(); i++) {
            Phase phase = spec.phases().get(i);
            if (!phase.active(frame)) continue;
            if (frame == phase.startTick()) {
                if (phase.mode() == Mode.HEAL) heal(phase);
                if (!spec.strikes().stream().anyMatch(s -> spec.phases().get(s.phase()) == phase))
                    controlOnly(phase);
            } else if (phase.mode() == Mode.SLOW && frame % 5 == 0 && named("lianzhi_ban")) {
                controlOnly(phase);
            }
        }
        for (var strike : spec.strikes()) {
            if (!session.hasActiveAction()) break;
            Phase phase = spec.phases().get(strike.phase());
            if (strike.tick() == frame || (phase.active(frame) && (strike.trigger() == Trigger.AIR_NET
                    || strike.trigger() == Trigger.MOVING_WALL))) {
                if (targeting.rule(strike.phase()).has(GUIDE) && strike.trigger() == Trigger.TIMED) {
                    launch(strike, phase);
                } else {
                    strike(strike, phase);
                }
            }
        }
        return anyDamage;
    }

    private Vec3 moveSample(int frame) {
        Vec3 base = spec.movement().get(Math.clamp(frame, 0, spec.movement().size() - 1)).multiply(moveFactor, 1, moveFactor);
        return mirroredStep ? new Vec3(-base.x, base.y, base.z) : base;
    }

    private void locomotion(int frame) {
        Vec3 from = moveSample(frame - 1);
        Vec3 to = moveSample(frame);
        Vec3 requested = start.world(to).subtract(start.world(from));
        if (sword != null) {
            // 踏剑、错步等位移只推进剑身，不能带走正在打另一场战斗的主人。
            if (!movedIntoWall && !sword.move(requested)) movedIntoWall = true;
            stillPosition = sword.plane().origin();
            return;
        }
        if (requested.lengthSqr() < 1e-6 || caster.isPassenger() || caster.isVehicle()) return;
        if (movedIntoWall) requested = new Vec3(0, Math.min(0, requested.y), 0);
        if (!groundedAtStart) requested = requested.multiply(1, 0, 1);
        Vec3 begin = caster.position();
        var level = CombatCaster.level(caster);
        var dest = begin.add(requested);
        if (!level.hasChunkAt(BlockPos.containing(dest)) || !level.getWorldBorder().isWithinBounds(BlockPos.containing(dest))) {
            movedIntoWall = true;
            return;
        }
        // No block breaking or entity teleport through geometry. Ground launches also stop at drops.
        if (Math.abs(to.y) < .001 && Math.abs(from.y) < .001 && !named("jiandu_wuguan")
                && level.noCollision(caster, caster.getBoundingBox().move(requested).move(0, -.76, 0))) {
            movedIntoWall = true;
            return;
        }
        caster.move(MoverType.SELF, requested);
        var displacement = caster.position().subtract(begin);
        if (displacement.subtract(requested).horizontalDistanceSqr() > .012 || (requested.y > .04 && displacement.y < .001))
            movedIntoWall = true;
        if (displacement.lengthSqr() < 1e-5) return;
        stillPosition = caster.position();
        if (Math.abs(to.y) > .001 && displacement.y > 0) caster.fallDistance = 0;
        if (caster instanceof ServerPlayer player)
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
    }

    private RealmArtGeometry.Plane plane(Phase phase) {
        var basic = basePlane(phase);
        if (reflection != null && spec.phases().indexOf(phase) == 1) return basic;
        int ordinal = spec.phases().indexOf(phase);
        var aim = targeting.phase(ordinal);
        return aim == null ? basic : aim.apply(basic);
    }

    private RealmArtGeometry.Plane basePlane(Phase phase) {
        if (targeting.air != null && reflection == null) return start;
        if (displacedPhases.containsKey(phase)) return displacedPhases.get(phase);
        if (named("rishi_jianlun")) return sword == null
                ? new RealmArtGeometry.Plane(caster.position(), start.yaw()) : sword.plane();
        if (reflection != null && spec.phases().indexOf(phase) == 1) return reflection.returning();
        if (!spec.ride()) return start;
        if (named("yiqiang_pingguan") || named("cuobu_zhan") || named("tiejian_kao")
                || named("baoshi_huishen") && phase.mode() != Mode.GUARD
                || named("tayun_zhuiyue") && phase.mode() != Mode.MARK) {
            Vec3 planned = spec.movement().get(phase.startTick());
            Vec3 actual = stillPosition;
            // Horizontal attack footprint follows the actual stopped position. Landing strikes are based on the floor.
            return new RealmArtGeometry.Plane(new Vec3(actual.x, named("tayun_zhuiyue") ? start.origin().y : actual.y, actual.z)
                    .subtract(start.world(new Vec3(planned.x, 0, planned.z)).subtract(start.origin())), start.yaw());
        }
        return start;
    }

    private Reflection planReflection() {
        Phase first = spec.phases().getFirst();
        var out = new RealmArtGeometry.Plane(start.origin(), start.yaw(), Math.clamp(caster.getXRot(), -80, 80));
        if (targeting.air != null) {
            Entity enemy = targeting.visiblePrimary();
            var direction = enemy == null ? caster.getLookAngle() : CombatTargetLock.point(enemy).subtract(caster.getEyePosition());
            out = RealmArtGeometry.Plane.aimed(start.origin(), CombatAim.yaw(direction, caster.getYRot()), CombatAim.pitch(direction));
        }
        Vec3 from = out.world(first.area().start().add(0, .85, 0));
        Vec3 to = out.world(first.area().at(first.area().a(), 0).add(0, .85, 0));
        var wall = GoldenCoreGeometry.clip(caster, from, to);
        if (wall == null || wall.getType() != HitResult.Type.BLOCK) return null;
        Vec3 normal = Vec3.atLowerCornerOf(wall.getDirection().getNormal());
        Vec3 incoming = to.subtract(from).normalize();
        Vec3 reflected = targeting.air == null ? GoldenCoreGeometry.reflectedDirection(incoming, normal)
                : incoming.subtract(normal.scale(2 * incoming.dot(normal))).normalize();
        Phase second = spec.phases().get(1);
        double yaw = Math.toDegrees(Math.atan2(-reflected.x, reflected.z)) + second.area().turn();
        double pitch = CombatAim.pitch(reflected);
        var origin = new RealmArtGeometry.Plane(wall.getLocation(), yaw, pitch);
        Vec3 translation = origin.world(second.area().start().add(0, .85, 0)).subtract(wall.getLocation());
        return new Reflection(out, new RealmArtGeometry.Plane(wall.getLocation().subtract(translation).add(normal.scale(.06)), yaw, pitch),
                RealmArtGeometry.strip(first.area().start(), out.local(wall.getLocation()), first.area().b()));
    }

    private RealmArtGeometry.Area area(Strike strike, Phase phase) {
        var plane = plane(phase);
        var aim = targeting.get(strike);
        if (aim != null && !(reflection != null && strike.phase() == 1)) plane = aim.apply(basePlane(phase));
        var rule = targeting.rule(strike.phase());
        var end = endpoints.get(strike.phase() - 1);
        if (end != null && rule.geometry() == CombatTargetingRules.Geometry.ENDPOINT) {
            Vec3 delta = end.subtract(plane.world(phase.area().center()));
            plane = new RealmArtGeometry.Plane(plane.origin().add(delta), plane.yaw());
        }
        var parts = strike.parts();
        double low = -.65;
        double high = TOP_DOWN.contains(phase.effect()) ? phase.height() : Math.min(phase.height(), 4.5);
        if (strike.trigger() == Trigger.AIR_NET) {
            low = 2.5;
            high = 9;
        } else if (strike.trigger() == Trigger.MOVING_WALL) {
            double distance = phase.area().a() * RealmArtGeometry.smooth(phase.progress(currentFrame) * 1.24);
            var center = phase.area().at(distance, 0);
            parts = List.of(new Footprint(Form.DISC, center.x, center.z, phase.area().b() * .69, 0, 0));
            high = phase.height() * .72;
        } else if (strike.trigger() == Trigger.PROJECTILE) {
            parts = List.of(new Footprint(Form.FAN, 0, 0, phase.area().a() + 2.5, phase.area().b(), 0));
        } else if (named("guanchen_longji")) {
            high = Math.min(32, phase.height());
        } else if (named("guojian_shuai") && strike.group() == 1 && throwTo != null) {
            plane = new RealmArtGeometry.Plane(throwTo.subtract(start.world(phase.area().center()).subtract(start.origin())), start.yaw());
        } else if (reflection != null && strike.phase() == 0) {
            plane = reflection.outgoing();
            parts = List.of(reflection.forward());
        }
        if (rule.height() > 0) high = rule.height();
        var footprints = parts.isEmpty() ? List.of(phase.area()) : parts;
        return new RealmArtGeometry.Area(plane, footprints.stream().map(growth::footprint).toList(),
                strike.exclude().stream().map(growth::footprint).toList(), low, high);
    }

    private void strike(Strike strike, Phase phase) {
        if (named("zhelang_shu") && strike.phase() == 1 && reflection == null
                || named("guojian_shuai") && strike.group() == 1 && throwTo == null) return;
        if (strike.trigger() != Trigger.TIMED && hits.size() >= growth.targets(spec.targets())) return;
        var area = area(strike, phase);
        if (named("fuyan_xian") || named("yanhui_dengzhen") && phase.effect().equals("lantern")) {
            ElementalFields.wall(caster,art,area,growth.footprint(phase.area()),
                    named("fuyan_xian") ? "ember_wall_ticks" : "lantern_wall_ticks");
        }
        if (named("yinman_shu") || named("pangen_suo") || named("bigu_changlin")) {
            ElementalFields.vine(caster,area.plane().world(area.parts().getFirst().center()));
        }
        if (named("jiandu_wuguan") && movedIntoWall
                && area.plane().local(sword == null ? caster.position() : stillPosition).z + 1.5 < area.parts().getFirst().center().z) return;
        if (strike.trigger() == Trigger.TIMED) {
            var ledger = groupHits.getOrDefault(strike.group(), Map.of());
            com.example.yuanxian.combat.runtime.CombatDodgeService.shadows(caster, eye(), (actor, box) ->
                    hits.getOrDefault(actor.getId(), 0) < spec.perEnemy()
                            && (hits.containsKey(actor.getId()) || hits.size() < growth.targets(spec.targets()))
                            && ledger.getOrDefault(actor.getId(), 0) < strike.perEnemy() && area.contact(box) != null);
        }
        damage(strike, phase, area, contacts(area, strike, phase), true);
    }

    private void damage(Strike strike, Phase phase, RealmArtGeometry.Area area, List<Contact> contacts, boolean terminal) {
        int accepted = 0, peaks = 0;
        Contact firstHit = null;
        Entity firstTip = null;
        Set<Integer> attempted = new HashSet<>();
        var perGroup = groupHits.computeIfAbsent(strike.group(), ignored -> new HashMap<>());
        for (var contact : contacts) {
            if (accepted >= growth.targets(strike.targets()) || !session.hasActiveAction()) break;
            var target = contact.target();
            int id = CombatTargets.hitId(target);
            int count = hits.getOrDefault(id, 0);
            if (count >= spec.perEnemy() || perGroup.getOrDefault(id, 0) >= strike.perEnemy()
                    || count == 0 && hits.size() >= growth.targets(spec.targets()) || !attempted.add(id)) continue;
            boolean peak = contact.peak() && peaks < strike.peakTargets();
            int percent = peak ? strike.peak() : strike.base();
            double multiplier = percent / 100.0 * growth.damage();
            float damage = sword == null ? RealmArtCombat.hit(caster, target, art, session, multiplier, elementalBase, !anyDamage)
                    : sword.damage(target, multiplier);
            if (!(damage > 0) || !session.hasActiveAction()) continue;
            hits.put(id, count + 1);
            perGroup.merge(id, 1, Integer::sum);
            accepted++;
            if (peak) peaks++;
            if (firstHit == null) {
                firstHit = contact;
                if (targeting.rule(strike.phase()).geometry() == CombatTargetingRules.Geometry.ENDPOINT
                        || named("yuanshen_zhaiyue")) endpoints.put(strike.phase(), contact.point());
            }
            targeting.contact(target);
            if (peak && art.family().equals("spear")) {
                com.example.yuanxian.cultivation.fate.SpearFates.tip(caster, target);
                if (firstTip == null) firstTip = target;
            }
            anyDamage = true;
            if (spec.dot() && (!named("lihuo_weichang") || strike.group() == 0) && dots.add(id)) {
                ElementalEffects.seed(caster, target, DamageType.FIRE,
                        elementalBase * RealmArtCombat.pvpDamage(caster, target));
            }
            if (CombatTargets.owner(target) instanceof LivingEntity victim) {
                boolean frontBreak = named("chuanjia_jinxian") && accepted == 1
                        || named("jiejia_jinsuo") && accepted <= 3
                        || named("kaibei_cunjin") && peak;
                afterContact(victim, phase, area, frontBreak);
                if ((named("guojian_shuai") || named("jinao_fanshen")) && strike.group() == 0) throwTarget(victim);
            }
            cue(CombatArtStatePayload.HIT, strike.phase(), contact.point(), caster.getYRot(), currentFrame);
        }
        if (sword == null && terminal && !variantUsed && growth.mastered() && strike == spec.strikes().getLast() && session.hasActiveAction()) {
            var footprint = area.parts().getFirst();
            boolean field = variant != null && variant.form().equals("field");
            Vec3 center = area.plane().world(field ? footprint.center() : footprint.start());
            Vec3 direction = area.plane().world(footprint.start().add(footprint.forward()))
                    .subtract(area.plane().world(footprint.start()));
            Vec3 impact = firstHit == null ? (caster.onGround() && (field || phase.effect().equals("shock")) ? center : null)
                    : firstHit.point();
            variantUsed = MasteryVariants.fire(caster, art, session, growth, variant, center, direction, footprint.a(),
                    footprint.form() == Form.FAN ? footprint.b() : 0, Math.min(4.5, phase.height()),
                    spec.targets() == 1, firstHit == null ? null : firstHit.target(), impact, firstTip,
                    strike.base() / 100.0 * growth.damage(), elementalBase);
        }
    }

    private List<Contact> contacts(RealmArtGeometry.Area area, Strike strike, Phase phase) {
        var results = new ArrayList<Contact>();
        for (Entity target : CombatCaster.level(caster).getEntities(caster, area.bounds(),
                entity -> CombatHitResolver.legalTarget(caster, entity, session))) {
            Footprint part = area.contact(target);
            if (part == null || !reachable(target, phase, area, part)) continue;
            var point = GoldenCoreGeometry.point(target);
            if (strike.trigger() == Trigger.AIR_NET && (target.onGround() || target.getDeltaMovement().y > .06)) continue;
            if (phase.effect().equals("rootCrown") && target.getBoundingBox().minY > area.plane().origin().y + 1.35) continue;
            boolean peak = qualifies(strike, part, area, target, point);
            Vec3 orderOrigin = area.plane().world(part.form() == Form.LINE ? part.start() : part.center());
            results.add(new Contact(target, part, point, peak, orderOrigin.distanceToSqr(point)));
        }
        var aim = targeting.get(strike);
        if (targeting.rule(strike.phase()).has(LOCK) && aim != null
                && CombatTargetLock.visible(caster, aim.enemy(), targeting.range())) {
            var main = aim.enemy();
            var part = area.contact(main);
            boolean bounded = targeting.air != null || named("xuanzhong_duanliu") || named("tiandeng_huajiao") || named("jiuyuan_daohai");
            if ((part != null || !bounded) && CombatHitResolver.legalTarget(caster, main, session)
                    && (targeting.air == null || reachable(main, phase, area, part))) {
                results.removeIf(contact -> CombatTargets.hitId(contact.target()) == CombatTargets.hitId(main));
                results.add(new Contact(main, part == null ? area.parts().getFirst() : part,
                        GoldenCoreGeometry.point(main), true, -1));
            }
        }
        results.sort(Comparator.comparing(Contact::peak).reversed().thenComparingDouble(Contact::order)
                .thenComparingInt(c -> c.target().getId()));
        return results;
    }

    private boolean qualifies(Strike strike, Footprint part, RealmArtGeometry.Area area, Entity target, Vec3 point) {
        Vec3 local = area.plane().local(point);
        double chord = Math.abs(part.side(local));
        double axis = Math.max(.65, part.b() * .135);
        double along = part.along(local);
        double r = part.radius();
        return switch (strike.condition()) {
            case NONE -> false;
            case AXIS -> chord <= axis;
            case TIP -> along >= part.a() - 2 && chord <= axis;
            case HEAD -> along >= part.a() * .7 && chord <= Math.max(axis, part.b() * .24);
            case RIM -> part.form() == Form.FAN ? local.subtract(part.start()).horizontalDistance() >= r * .67
                    : chord >= part.b() * .27;
            case CENTER -> local.subtract(part.center()).horizontalDistance() <= Math.max(1, r * .34);
            case NEAR_LINE -> part.form() == Form.LINE ? chord <= 2 : local.subtract(part.center()).horizontalDistance() <= 2;
            case NEAR_PILLAR -> local.subtract(part.center()).horizontalDistance() <= 8;
            case FLANKS -> Math.abs(local.x - part.x()) >= r * .21;
            case CROSSING -> local.subtract(new Vec3(0, 0, 20.2)).horizontalDistance() <= 2;
            case CHARGING -> {
                Vec3 old = before.get(CombatTargets.hitId(target));
                yield old != null && old.subtract(start.origin()).horizontalDistance()
                        - target.position().subtract(start.origin()).horizontalDistance() >= 1 && chord <= axis;
            }
            case HIGH_TIP -> {
                double bottom = Math.max(0, spec.phases().get(strike.phase()).height() * .7 * (1 - along / part.a()));
                yield Math.abs(local.y - bottom) <= 3 && chord <= axis;
            }
        };
    }

    private Vec3 eye() { return sword == null ? caster.getEyePosition() : sword.focus(); }

    private boolean reachable(Entity target, Phase phase, RealmArtGeometry.Area area, Footprint part) {
        Vec3 point = GoldenCoreGeometry.point(target);
        var anchored = area.plane();
        var footprint = phase.area();
        if (named("geshan_toujin")) return RealmArtGeometry.throughOrdinaryStone(caster, caster.getEyePosition(), point);
        if (phase.effect().equals("detour")) {
            if (!RealmArtGeometry.clear(caster, eye(), anchored.world(footprint.start()).add(0, .8, 0)))
                return false;
            for (var segment : area.parts()) {
                if (!RealmArtGeometry.clear(caster, anchored.world(segment.start()).add(0, .8, 0),
                        anchored.world(segment.at(segment.a(), 0)).add(0, .8, 0))) return false;
                if (segment == part) break;
            }
            return RealmArtGeometry.clear(caster, anchored.world(part.center()).add(0, .8, 0), point);
        }
        if (targeting.air != null && !phase.effect().equals("returnMirror") && !(named("zhelang_shu") && reflection != null)
                && !RealmArtGeometry.clear(caster, caster.getEyePosition(), point)) return false;
        if (phase.effect().equals("sunSweep")) {
            double progress = Math.clamp(phase.progress(currentFrame), 0, 1);
            return RealmArtGeometry.clear(caster, anchored.world(footprint.at(footprint.a() * (.18 + .65 * progress),
                    footprint.b() * (.45 - progress * .9))).add(0, 1.4, 0), point);
        }
        if (phase.effect().equals("incense")) {
            return RealmArtGeometry.clear(caster, anchored.world(footprint.center()).add(0, 1, 0), point);
        }
        if (TOP_DOWN.contains(phase.effect())) {
            return RealmArtGeometry.clear(caster, new Vec3(point.x, anchored.origin().y + phase.height(), point.z), point);
        }
        if (phase.effect().equals("movingMountain")) {
            return RealmArtGeometry.clear(caster, anchored.world(part.center()).add(0, 1.25, 0), point);
        }
        if (GROUND_ATTACKS.contains(spec.id().getPath())) {
            if (!GoldenCoreGeometry.isGrounded(target)) return false;
            if (named("liushi_pujie") || named("dimai_fanzhe") || named("dimai_helong")) {
                Vec3 launch = anchored.world(footprint.start());
                if (!GoldenCoreGeometry.followsGround(caster, launch, target)) return false;
            } else if (!GoldenCoreGeometry.followsGround(caster, anchored.origin(), target)) {
                return false;
            }
        }
        Vec3 ray = anchored.world(part.form() == Form.LINE ? part.start() : part.center()).add(0, .92, 0);
        if (phase.effect().equals("returnMirror") || named("zhelang_shu") && reflection != null)
            return RealmArtGeometry.clear(caster, ray, point);
        return RealmArtGeometry.clear(caster, eye(), point);
    }

    private void afterContact(LivingEntity target, Phase phase, RealmArtGeometry.Area area, boolean frontBreak) {
        var id = spec.id();
        Mode mode = phase.mode();
        if (mode == Mode.SLOW) {
            if (art.elementType().orElse(null) == DamageType.WATER) {
                if (ElementalEffects.waterChill(caster, target, 26 + spec.realm() * 6, .25) && named("suishuang_ci"))
                    ElementalEffects.freezeChill(caster,target,id);
            } else ControlService.slow(caster, target, id, 26 + spec.realm() * 6, .25);
        }
        if (mode == Mode.LEASH || phase.effect().equals("stakes")) ControlService.root(caster, target, id, 14 + spec.realm() * 4);
        if (frontBreak && named("chuanjia_jinxian"))
            ControlService.root(caster,target,id,ElementalRules.integer("metal_pin_ticks",1,100));
        if (frontBreak || mode == Mode.BREAK && !named("chuanjia_jinxian"))
            SwordArmorBreak.apply(target, .14 + spec.realm() * .035, 30 + spec.realm() * 8);
        if (mode == Mode.SILENCE && ControlService.canControl(caster, target)) {
            target.stopUsingItem();
        }
        if (!RealmArtCombat.canDisplace(caster, target)) return;
        Vec3 front = area.plane().world(phase.area().at(1, 0)).subtract(area.plane().world(phase.area().start()));
        Vec3 center = area.plane().world(phase.area().center());
        Vec3 away = GoldenCoreGeometry.horizontal(target.position().subtract(center));
        Vec3 push = mode == Mode.PULL ? away.scale(-.52) : mode == Mode.PUSH
                ? (phase.area().form() == Form.LINE ? front : away).scale(.55) : Vec3.ZERO;
        if (named("tingfeng_zhang") && target.distanceToSqr(caster) <= 4) push = push.scale(1.55);
        if (phase.effect().equals("longFault")) push = GoldenCoreGeometry.lateral(front).scale(.66);
        double vertical = mode == Mode.LIFT ? .39 + spec.realm() * .063 : mode == Mode.AIR ? -.55 : push.lengthSqr() > 0 ? .09 : 0;
        if (phase.effect().equals("movingMountain")) push = front.scale(1.05);
        double factor = RealmArtCombat.displacementFactor(caster, target);
        if (factor > 0 && (push.lengthSqr() > 0 || vertical != 0)) {
            target.setDeltaMovement(target.getDeltaMovement().add(push.x * factor, vertical * factor, push.z * factor));
            target.hurtMarked = true;
        }
    }

    private void throwTarget(LivingEntity target) {
        if (!RealmArtCombat.canDisplace(caster, target)) return;
        Vec3 behind = start.world(new Vec3(0, 0, -4));
        Vec3 ground = GoldenCoreGeometry.ground(caster, behind);
        if (ground == null || !GoldenCoreGeometry.clear(caster, target.getEyePosition(), ground.add(0, 1, 0))
                || !caster.level().noCollision(target, target.getBoundingBox().move(ground.subtract(target.position())))) return;
        // The controlled grapple ends on checked ground, with a real landing receipt for the second hit.
        if (target instanceof ServerPlayer player) {
            // PvP retains its existing displacement limits.
            target.push((ground.x - target.getX()) * .12, .12, (ground.z - target.getZ()) * .12);
            player.hurtMarked = true;
            return;
        }
        target.move(MoverType.SELF, ground.subtract(target.position()));
        if (target.position().distanceToSqr(ground) < .5) throwTo = ground;
    }

    private void heal(Phase phase) {
        var area = RealmArtGeometry.at(plane(phase), phase, List.of(), List.of(), -1.25, 4);
        var allies = CombatCaster.level(caster).getEntitiesOfClass(LivingEntity.class, area.bounds(),
                ally -> ally.isAlive() && !ally.isSpectator() && CombatActors.allied(caster, ally)
                        && area.contact(ally) != null && RealmArtGeometry.clear(caster, caster.getEyePosition(), ally.getEyePosition()));
        var ordered = allies.stream().sorted(Comparator.comparingDouble(ally -> ally.distanceToSqr(caster))).limit(6).toList();
        for (var ally : ordered) {
            float before = ally.getHealth();
            ally.heal(Math.min(8, ally.getMaxHealth() * (.05F + .012F * spec.realm())));
            if (ally.getHealth() > before)
                com.example.yuanxian.wilderness.dungeon.DungeonRuntime.supported(caster,ally);
        }
    }

    private void controlOnly(Phase phase) {
        if (phase.mode() != Mode.SLOW && phase.mode() != Mode.PULL && phase.mode() != Mode.PUSH
                && phase.mode() != Mode.LEASH && phase.mode() != Mode.AIR) return;
        var area = RealmArtGeometry.at(plane(phase), phase, List.of(), List.of(), -1, Math.min(phase.height(), 4.5));
        var targets = CombatCaster.level(caster).getEntitiesOfClass(LivingEntity.class, area.bounds(),
                target -> CombatHitResolver.legalTarget(caster, target, session) && area.contact(target) != null
                        && RealmArtGeometry.clear(caster, caster.getEyePosition(), target.getEyePosition()));
        targets.stream().sorted(Comparator.comparingDouble(caster::distanceToSqr)).limit(spec.targets())
                .forEach(target -> afterContact(target, phase, area, false));
    }

    boolean guard(LivingIncomingDamageEvent event, int age) {
        var source = event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_SHIELD) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || !(source.getEntity() instanceof LivingEntity attacker) || !CombatActors.mayHarm(attacker, event.getEntity())) return false;
        for (var phase : spec.phases()) {
            if (phase.mode() != Mode.GUARD || !phase.active(age)) continue;
            Vec3 at = event.getEntity().position().add(0, .55, 0);
            var area = guardedArea(phase);
            if (event.getEntity() != caster && !area.includes(at)) continue;
            if (phase.area().form() == Form.FAN && !phase.area().contains(plane(phase).local(attacker.position()), 0)
                    && GoldenCoreGeometry.horizontal(attacker.position().subtract(caster.position()))
                    .dot(start.world(phase.area().forward()).subtract(start.origin())) < Math.cos(Math.toRadians(phase.area().b() / 2))) continue;
            if (event.getEntity() == caster && phase.area().center().horizontalDistance() > phase.area().radius() + 3
                    && !area.includes(at)) continue;
            if (ONE_GUARD_PER_FRIEND.contains(spec.id().getPath())) {
                var recipients = guarded.computeIfAbsent(phase, ignored -> new HashSet<>());
                int maximum = named("huiying_xiefeng") ? 4 : 6;
                if (recipients.size() >= maximum || !recipients.add(event.getEntity().getUUID())) continue;
            }
            event.setAmount(event.getAmount() * (.76F - spec.realm() * .064F));
            com.example.yuanxian.wilderness.dungeon.DungeonRuntime.participated(caster,attacker);
            if (event.getEntity() instanceof ServerPlayer player && player == caster) ExpeditionCombat.guarded(player);
            return true;
        }
        return false;
    }

    private RealmArtGeometry.Area guardedArea(Phase phase) {
        return RealmArtGeometry.at(plane(phase), phase, List.of(), List.of(), -.8, phase.height());
    }

    boolean projectile(AbstractArrow shot, LivingEntity attacker, int age) {
        int maximum = switch (spec.id().getPath()) {
            case "jingjin_zheguang" -> 1;
            case "qishi_ping" -> 4;
            case "yiyan_diebi", "fengshan_jianguan" -> 6;
            default -> 2;
        };
        if (intercepted >= maximum || !CombatActors.mayHarm(attacker, caster)) return false;
        Vec3 from = shot.position();
        Vec3 to = from.add(shot.getDeltaMovement());
        if (!RealmArtGeometry.clear(caster, from, to)) return false;
        for (int i = 0; i < spec.phases().size(); i++) {
            var phase = spec.phases().get(i);
            if (!phase.active(age) || !SCREENS.contains(phase.effect()) && phase.mode() != Mode.GUARD) continue;
            var area = guardedArea(phase);
            if (!area.includes(from) && !area.includes(from.lerp(to, .5)) && !area.includes(to)) continue;
            intercepted++;
            shot.discard();
            cue(CombatArtStatePayload.HIT, i, from, caster.getYRot(), age);
            if (named("jieshi_huan") && !attemptedCounter) {
                attemptedCounter = true;
                strike(spec.strikes().getFirst(), phase);
            }
            return true;
        }
        return false;
    }

    void phasePositions(int frame) {
        if (targeting.air != null) return;
        for (int i = 0; i < spec.phases().size(); i++) {
            var phase = spec.phases().get(i);
            if (phase.startTick() != frame || !spec.ride() || named("rishi_jianlun")) continue;
            var adjusted = basePlane(phase);
            displacedPhases.put(phase, adjusted);
            adjusted = plane(phase);
            if (!adjusted.origin().equals(start.origin()))
                phaseCue(i, adjusted);
        }
    }

    private void prepareTargeting(int frame) {
        for (int i = 0; i < spec.phases().size(); i++) {
            var phase = spec.phases().get(i);
            var rule = targeting.rule(i);
            final int index = i;
            if ((targeting.air == null && !rule.findsEnemy() && !rule.tilted() && !rule.has(INHERIT) && !rule.has(ALLY))
                    || phase.startTick() > frame || targeting.phase(i) != null
                    || spec.strikes().stream().anyMatch(strike -> strike.phase() == index)) continue;
            var aim = targeting.prepare(null, i, basePlane(phase));
            phaseCue(i, aim.apply(basePlane(phase)));
        }
        for (var strike : spec.strikes()) {
            int i = strike.phase();
            var phase = spec.phases().get(i);
            var rule = targeting.rule(i);
            if (targeting.air == null && !rule.findsEnemy() && !rule.tilted() && !rule.has(INHERIT)) continue;
            var basic = basePlane(phase);
            if (!targeting.due(strike, frame)) {
                if (targeting.air != null) followBeforeStrike(frame, strike, phase, basic);
                continue;
            }
            var aim = targeting.prepare(strike, i, basic);
            var actual = aim.apply(basic);
            if (targeting.air != null && spec.splitFx(i)) partCue(strike, actual);
            else if ((warnedPhases.add(i) || targeting.air != null) && reflection == null) phaseCue(i, actual);
            if (rule.has(SPLIT) || rule.has(REAIM) || rule.has(LOCK)) {
                warnStrike(strike, phase, actual, aim);
            }
        }
    }

    /** 未出手时只更新演出，不提前写入本段的命中快照。只有被墙截停的位移会修正已公告的起点。 */
    private void followBeforeStrike(int frame, Strike strike, Phase phase, RealmArtGeometry.Plane basic) {
        int index = strike.phase();
        var path = targeting.air.path;
        if (path != null && !path.stationary() && frame <= strike.tick()
                && (path.moving() || path.stopped()) && (path.slam() || named("yiqiang_pingguan")
                || named("pocheng_yiqiang") || named("cuobu_zhan") || named("tiejian_kao") || named("rishi_jianlun"))) {
            if (targeting.get(strike) != null) {
                var aim = targeting.prepare(strike, index, basic);
                phaseCue(index, aim.apply(basic));
                if (path.slam()) phaseCue(0, aim.apply(basic));
                return;
            }
        }
        boolean thrust = index == 0 && named("yiqiang_pingguan");
        if (targeting.get(strike) != null || frame < phase.startTick() && !thrust || frame > phase.endTick()
                || reflection != null || frame % 2 != 0 && frame != phase.startTick()) return;
        if (spec.splitFx(index)) {
            if (!named("jiuyao_zhuitian") || frame >= strike.tick() - 24)
                partCue(strike, targeting.locate(strike, index, basic).apply(basic));
        } else if (!warnedPhases.contains(index)) {
            var first = spec.strikes().stream().filter(s -> s.phase() == index).findFirst().orElseThrow();
            if (first == strike) phaseCue(index, targeting.locate(strike, index, basic).apply(basic));
        }
    }

    private void partCue(Strike strike, RealmArtGeometry.Plane transform) {
        send(new CombatArtStatePayload(
                caster.getId(), art.id(), CombatArtStatePayload.PART_FRAME, strike.phase(), strike.wave(), session.revision(),
                CombatCaster.level(caster).getGameTime(), transform.origin(), (float) transform.yaw(), 0,
                growth.stage(), growth.steps(), (float) transform.pitch()));
    }

    private void warnStrike(Strike strike, Phase phase, RealmArtGeometry.Plane plane, RealmArtTargeting.Frame frame) {
        var particles = dust(.8F);
        if (targeting.rule(strike.phase()).has(LOCK) && frame.point() != null) {
            Vec3 at = frame.point();
            CombatCaster.level(caster).sendParticles(particles, at.x, at.y, at.z, 8, .25, .3, .25, 0);
        }
        var geometry = area(strike, phase);
        int remaining = 48;
        for (var border : geometry.parts()) {
            for (int k = 0; k < 8 && remaining-- > 0; k++) {
                double ratio = k / 8.0;
                Vec3 local = switch (border.form()) {
                    case LINE -> border.at(border.a() * (k % 4) / 3, border.b() * (k < 4 ? .5 : -.5));
                    case FAN -> border.at(Math.cos((ratio - .5) * Math.toRadians(border.b())) * border.a(),
                            Math.sin((ratio - .5) * Math.toRadians(border.b())) * border.a());
                    default -> border.start().add(Math.cos(ratio * 2 * Math.PI) * border.a(), 0,
                            Math.sin(ratio * 2 * Math.PI) * border.a());
                };
                Vec3 at = plane.world(local.add(0, .2, 0));
                if (caster.level().hasChunkAt(BlockPos.containing(at)))
                    CombatCaster.level(caster).sendParticles(particles, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            }
        }
    }

    private DustParticleOptions dust(float size) {
        return new DustParticleOptions(new Vector3f(art.red(), art.green(), art.blue()), size);
    }

    private void launch(Strike strike, Phase phase) {
        if (flights.size() >= 12) return;
        var aim = targeting.get(strike);
        var area = area(strike, phase);
        var part = area.parts().getFirst();
        var rule = targeting.rule(strike.phase());
        boolean flock = named("muya_huilin") || named("fusang_kaijing") || named("lihuo_weichang");
        boolean leader = named("wanjian_guifeng") || named("chiyu_xuncheng") || named("yanhui_dengzhen");
        var attempted = new HashSet<Integer>();
        var from = area.plane().world(part.start().add(0, 1.05, 0));
        List<Entity> enemies = flock ? targeting.splitCandidates(strike, strike.phase(), basePlane(phase)).stream()
                .filter(enemy -> CombatTargetLock.visible(caster, enemy, targeting.range()) && area.contact(enemy) != null)
                .limit(Math.min(4, growth.targets(strike.targets()))).toList()
                : aim != null && aim.enemy() != null ? List.of(aim.enemy()) : List.of();
        if (leader) {
            // The rest of the wave keeps its announced footprint. One slot is reserved for its pursuing projectile.
            var lead = enemies.isEmpty() ? null : enemies.getFirst();
            var fixed = contacts(area, strike, phase).stream().filter(contact -> lead == null
                    || CombatTargets.hitId(contact.target()) != CombatTargets.hitId(lead))
                    .limit(Math.max(0, growth.targets(strike.targets()) - 1)).toList();
            for (var contact : fixed) attempted.add(CombatTargets.hitId(contact.target()));
            damage(strike, phase, area, fixed, false);
        }
        if (!session.hasActiveAction()) return;
        double distance = Math.min(targeting.range(), part.a());
        for (int i = 0, count = Math.max(1, enemies.size()); i < count && flights.size() < 12; i++) {
            Entity enemy = enemies.isEmpty() ? null : enemies.get(i);
            Vec3 direction = enemy != null ? CombatTargetLock.point(enemy).subtract(from).normalize()
                    : area.plane().world(part.forward()).subtract(area.plane().origin()).normalize();
            double width = Math.clamp(part.form() == Form.LINE ? part.b() * .16 : .35, .2, 1.8);
            var shot = new CombatSeekingShot(from, direction, enemy, distance, width,
                    Math.min(targeting.tuning().guideTicks(), Math.max(1, spec.length() - currentFrame - 2)),
                    targeting.range(), targeting.tuning(), dust(1.2F));
            flights.add(new Flight(strike, phase, area, shot, attempted));
        }
        advanceFlights(currentFrame, strike);
    }

    private void advanceFlights() { advanceFlights(currentFrame, null); }

    private void advanceFlights(int frame, Strike justLaunched) {
        for (var flight : List.copyOf(flights)) {
            if (justLaunched != null && flight.strike() != justLaunched) continue;
            var result = flight.shot().advance(caster, session, growth.targets(flight.strike().targets()));
            var part = flight.area().parts().getFirst();
            List<Contact> contacts = new ArrayList<>();
            for (var contact : result.contacts()) {
                if (flight.attempted().size() >= growth.targets(flight.strike().targets())) break;
                int target = CombatTargets.hitId(contact.target());
                if (!flight.attempted().add(target)) continue;
                if ((targeting.rule(flight.strike().phase()).has(SPLIT)
                        || named("tiandeng_huajiao") || named("qinglong_juanhe") || named("xingqiao_duanjie"))
                        && flight.area().contact(contact.target()) == null) continue;
                contacts.add(new Contact(contact.target(), part, contact.position(), false, contact.fraction()));
            }
            boolean end = flight.shot().finished() || flight.attempted().size() >= growth.targets(flight.strike().targets())
                    || frame >= spec.length() - 2;
            if (end) {
                endpoints.put(flight.strike().phase(), flight.shot().position());
                flights.remove(flight);
            }
            if (session.hasActiveAction()) damage(flight.strike(), flight.phase(), flight.area(), contacts,
                    end || !contacts.isEmpty() && flight.strike() == spec.strikes().getLast());
        }
    }

    private void phaseCue(int phase, RealmArtGeometry.Plane transform) {
        send(new CombatArtStatePayload(
                caster.getId(), art.id(), CombatArtStatePayload.PHASE_FRAME, phase, 1, session.revision(),
                CombatCaster.level(caster).getGameTime(), transform.origin(), (float) transform.yaw(), 0,
                growth.stage(), growth.steps(), (float) transform.pitch()));
    }

    private void send(CombatArtStatePayload payload) {
        if (sword == null) PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, payload);
        else sword.send(payload);
    }

    private void cue(int kind, int phase, Vec3 at, float yaw, int age) {
        send(new CombatArtStatePayload(
                caster.getId(), art.id(), kind, phase, age, session.revision(),
                CombatCaster.level(caster).getGameTime(), at, yaw, 0, growth.stage(), growth.steps()));
    }
}
