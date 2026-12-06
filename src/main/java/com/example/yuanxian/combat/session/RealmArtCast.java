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
import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.combat.network.CombatArtStatePayload;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatCaster;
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
    private record Reflection(RealmArtGeometry.Plane plane, Footprint forward) {}
    final LivingEntity caster;
    final ArtDefinition art;
    final RealmArtTimeline spec;
    final CombatSession session;
    final RealmArtGeometry.Plane start;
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
    private Vec3 stillPosition;
    private Vec3 throwTo;
    private boolean movedIntoWall;
    private final boolean groundedAtStart;
    private int intercepted;
    private boolean attemptedCounter;
    private boolean anyDamage;
    private int currentFrame;

    RealmArtCast(LivingEntity caster, ArtDefinition art, CombatSession session, boolean paid) {
        this.caster = caster;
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
        start = new RealmArtGeometry.Plane(caster.position(), caster.getYRot());
        stillPosition = start.origin();
        elementalBase = art.elementType().map(element -> RealmArtCombat.base(caster, element, paid)).orElse(0.0);
        mirroredStep = named("cuobu_zhan") && caster.isShiftKeyDown();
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
            cue(CombatArtStatePayload.PHASE_FRAME, 1, reflection == null ? start.origin() : reflection.plane().origin(),
                    reflection == null ? caster.getYRot() : (float) reflection.plane().yaw(), reflection == null ? 0 : 1);
        }
    }

    boolean hasDamage() { return anyDamage; }

    boolean resolve(int frame) {
        currentFrame = frame;
        if (spec.ride() && frame > 0 && frame < spec.movement().size()) locomotion(frame);
        phasePositions(frame);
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
                strike(strike, phase);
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
        if (displacedPhases.containsKey(phase)) return displacedPhases.get(phase);
        if (named("rishi_jianlun")) return new RealmArtGeometry.Plane(caster.position(), start.yaw());
        if (reflection != null && spec.phases().indexOf(phase) == 1) return reflection.plane();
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
        Vec3 from = start.world(first.area().start()).add(0, .85, 0);
        Vec3 to = start.world(first.area().at(first.area().a(), 0)).add(0, .85, 0);
        var wall = GoldenCoreGeometry.clip(caster, from, to);
        if (wall == null || wall.getType() != HitResult.Type.BLOCK || wall.getDirection().getAxis().isVertical()) return null;
        Vec3 point = wall.getLocation().add(0, -.85, 0);
        Vec3 normal = Vec3.atLowerCornerOf(wall.getDirection().getNormal());
        Vec3 reflected = GoldenCoreGeometry.reflectedDirection(to.subtract(from).normalize(), normal);
        Phase second = spec.phases().get(1);
        double yaw = Math.toDegrees(Math.atan2(-reflected.x, reflected.z)) + second.area().turn();
        var origin = new RealmArtGeometry.Plane(point, yaw);
        Vec3 translation = origin.world(second.area().start()).subtract(point);
        return new Reflection(new RealmArtGeometry.Plane(point.subtract(translation).add(normal.scale(.06)), yaw),
                RealmArtGeometry.strip(first.area().start(), start.local(point), first.area().b()));
    }

    private RealmArtGeometry.Area area(Strike strike, Phase phase) {
        var plane = plane(phase);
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
            parts = List.of(reflection.forward());
        }
        var footprints = parts.isEmpty() ? List.of(phase.area()) : parts;
        return new RealmArtGeometry.Area(plane, footprints.stream().map(growth::footprint).toList(),
                strike.exclude().stream().map(growth::footprint).toList(), low, high);
    }

    private void strike(Strike strike, Phase phase) {
        if (named("zhelang_shu") && strike.phase() == 1 && reflection == null
                || named("guojian_shuai") && strike.group() == 1 && throwTo == null) return;
        if (strike.trigger() != Trigger.TIMED && hits.size() >= growth.targets(spec.targets())) return;
        var area = area(strike, phase);
        if (named("jiandu_wuguan") && movedIntoWall
                && area.plane().local(caster.position()).z + 1.5 < area.parts().getFirst().center().z) return;
        var contacts = contacts(area, strike, phase);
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
            float damage = RealmArtCombat.hit(caster, target, art, session, percent / 100.0 * growth.damage(), elementalBase, !anyDamage);
            if (!(damage > 0) || !session.hasActiveAction()) continue;
            hits.put(id, count + 1);
            perGroup.merge(id, 1, Integer::sum);
            accepted++;
            if (peak) peaks++;
            if (firstHit == null) firstHit = contact;
            if (peak && firstTip == null && art.family().equals("spear")) firstTip = target;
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
        if (!variantUsed && growth.mastered() && strike == spec.strikes().getLast() && session.hasActiveAction()) {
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

    private boolean reachable(Entity target, Phase phase, RealmArtGeometry.Area area, Footprint part) {
        Vec3 point = GoldenCoreGeometry.point(target);
        var anchored = area.plane();
        var footprint = phase.area();
        if (named("geshan_toujin")) return RealmArtGeometry.throughOrdinaryStone(caster, caster.getEyePosition(), point);
        if (phase.effect().equals("detour")) {
            if (!RealmArtGeometry.clear(caster, caster.getEyePosition(), anchored.world(footprint.start()).add(0, .8, 0)))
                return false;
            for (var segment : area.parts()) {
                if (!RealmArtGeometry.clear(caster, anchored.world(segment.start()).add(0, .8, 0),
                        anchored.world(segment.at(segment.a(), 0)).add(0, .8, 0))) return false;
                if (segment == part) break;
            }
            return RealmArtGeometry.clear(caster, anchored.world(part.center()).add(0, .8, 0), point);
        }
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
        return RealmArtGeometry.clear(caster, caster.getEyePosition(), point);
    }

    private void afterContact(LivingEntity target, Phase phase, RealmArtGeometry.Area area, boolean frontBreak) {
        var id = spec.id();
        Mode mode = phase.mode();
        if (mode == Mode.SLOW) {
            if (art.elementType().orElse(null) == DamageType.WATER)
                ElementalEffects.waterChill(caster, target, 26 + spec.realm() * 6, .25);
            else ControlService.slow(caster, target, id, 26 + spec.realm() * 6, .25);
        }
        if (mode == Mode.LEASH || phase.effect().equals("stakes")) ControlService.root(caster, target, id, 14 + spec.realm() * 4);
        if (mode == Mode.BREAK || frontBreak) SwordArmorBreak.apply(target, .14 + spec.realm() * .035, 30 + spec.realm() * 8);
        if (mode == Mode.SILENCE && ControlService.canControl(caster, target)) {
            target.stopUsingItem();
            CombatSessionManager.onSkillDamage(target);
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
        for (var ally : ordered) ally.heal(Math.min(8, ally.getMaxHealth() * (.05F + .012F * spec.realm())));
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
        for (int i = 0; i < spec.phases().size(); i++) {
            var phase = spec.phases().get(i);
            if (phase.startTick() != frame || !spec.ride() || named("rishi_jianlun")) continue;
            var adjusted = plane(phase);
            displacedPhases.put(phase, adjusted);
            if (!adjusted.origin().equals(start.origin()))
                cue(CombatArtStatePayload.PHASE_FRAME, i, adjusted.origin(), (float) start.yaw(), 1);
        }
    }

    private void cue(int kind, int phase, Vec3 at, float yaw, int age) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, new CombatArtStatePayload(
                caster.getId(), art.id(), kind, phase, age, session.revision(),
                CombatCaster.level(caster).getGameTime(), at, yaw, 0, growth.stage(), growth.steps()));
    }
}
