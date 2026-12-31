package com.example.yuanxian.entity.beast;

import com.example.yuanxian.combat.runtime.CombatDodgeService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static com.example.yuanxian.entity.beast.FoxArena.ease;

/** 真身的八种招式。每次施法锁定一次世界坐标，离体命中不随真身位置漂移。 */
final class FoxCombat {
    private static final FoxRules RULES = FoxRules.get();
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private final NineTailedFoxEntity fox;
    private final FoxArena space;
    private final FoxGrip grip;
    private final FoxOrbs orbs;
    private final FoxAvatar avatar;
    private final Set<Integer> hit = new HashSet<>();
    private final Set<Integer> extinguished = new HashSet<>();
    private final List<FoxFrame.Blade> blades = new ArrayList<>(5);
    private final List<FoxFrame.Impact> impacts = new ArrayList<>();
    private final List<FoxFrame.Link> links = new ArrayList<>();
    private LivingEntity primary;
    private Vec3 origin = Vec3.ZERO;
    private Vec3 focus = Vec3.ZERO;
    private Vec3 forward, landing, launch, airAim;
    private FoxPose body, air, flank;
    private FoxFrame.Beam breath;
    private double travelled;
    private boolean landed;

    FoxCombat(NineTailedFoxEntity fox) {
        this.fox = fox;
        space = new FoxArena(fox);
        grip = new FoxGrip(fox, space, this);
        orbs = new FoxOrbs(fox, this, space);
        avatar = new FoxAvatar(fox, this, space);
    }

    void beginTick() {
        body = null;
        air = null;
        flank = null;
        breath = null;
        blades.clear();
        for (int i = impacts.size() - 1; i >= 0; i--) {
            var old = impacts.get(i);
            if (old.age() >= 1.3) impacts.remove(i);
            else impacts.set(i, new FoxFrame.Impact(old.type(), old.at(), old.normal(), old.age() + .05));
        }
    }

    void finish() {
        primary = null;
        airAim = null;
        launch = null;
        landed = false;
        travelled = 0;
        hit.clear();
        extinguished.clear();
        grip.reset();
        links.clear();
        orbs.clear();
    }

    void interrupt() {
        finish();
        body = air = flank = null;
        breath = null;
        blades.clear();
    }

    void reset() {
        interrupt();
        impacts.clear();
        avatar.reset();
    }

    boolean manifested() { return avatar.active(); }
    boolean shatter(int index) { return orbs.shatter(index); }
    boolean cut(Vec3 at) { return grip.cut(at); }
    void advance() { avatar.tick(); }

    void impact(String type, Vec3 at) { impact(type, at, Vec3.ZERO); }

    void impact(String type, Vec3 at, Vec3 normal) {
        if (impacts.size() == FoxFrame.MAX_IMPACTS) impacts.removeFirst();
        impacts.add(new FoxFrame.Impact(type, at, normal, 0));
    }

    FoxFrame frame() {
        if (body == null && !avatar.active() && impacts.isEmpty()) return FoxFrame.EMPTY;
        return new FoxFrame(fox.runningMoveSequence(), body, air, flank, avatar.pose(), focus, avatar.palm(),
                grip.snapshot(), blades, orbs.state(), breath, avatar.beam(), links, impacts);
    }

    void cast(BeastMoveDefinition move, int tick) {
        if (tick == 0) {
            finish();
            primary = fox.getTarget();
            origin = fox.position();
            focus = origin.add(BeastGeometry.forward(fox.getYRot()).scale(move.useRange().middle())).add(0, 1, 0);
        }
        if (tick <= move.turnLockTick() && space.legal(primary) && fox.hasLineOfSight(primary))
            focus = primary.getBoundingBox().getCenter();
        if (tick == move.turnLockTick()) {
            Vec3 delta = focus.subtract(origin);
            if (delta.horizontalDistanceSqr() > .01) fox.redirectMove(BeastGeometry.yawToward(delta.x, delta.z));
            forward = BeastGeometry.forward(fox.lockedMoveYaw());
            if (move.animation().equals("lotus")) focus = lotusBase(focus);
        }
        String clip = move.animation();
        double time = tick / 20.0;
        body = FoxPose.body(clip.equals("descent") ? "avatarReal" : clip, time, fox.position(), fox.getYRot());
        switch (clip) {
            case "claw" -> claw(move, tick);
            case "chase" -> chase(move, tick);
            case "snare" -> body = grip.pose(move, tick, focus, primary);
            case "sparks" -> orbs.tick(body, tick, focus, false);
            case "breath" -> exhale(move, tick, time);
            case "lotus" -> lotus(move, tick);
            case "gaze" -> gaze(move, tick);
            case "copies" -> copies(move, tick, time);
            case "descent" -> {
                if (tick == move.activeTicks().first()) avatar.summon(focus);
            }
            default -> throw new IllegalStateException("未实现的狐族招式：" + clip);
        }
    }

    private void claw(BeastMoveDefinition move, int tick) {
        if (!move.activeAt(tick)) return;
        int age = tick - move.activeTicks().first();
        if (age == 0) {
            launch = body.near();
            fox.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2, .72F);
        }
        Vec3 center = focus.subtract(launch).normalize();
        if (center.lengthSqr() < .01) center = forward;
        Vec3 side = center.cross(UP);
        side = side.lengthSqr() < .0001 ? body.side() : side.normalize();
        Vec3 up = side.cross(center);
        double reach = move.hit().far();
        double distance = Math.min(reach, RULES.clawSpeed() * age);
        double radius = move.hit().halfWidth() * (.79 + .21 * Math.min(1, distance / 13));
        double power = ease(age, 0, 2) * (1 - ease(tick, move.activeTicks().last() - 6, move.activeTicks().last() + 1));
        for (int i = 0; i < 5; i++) {
            if (extinguished.contains(i)) continue;
            double fan = RULES.clawSpread() * (i - 2);
            Vec3 axis = center.scale(Math.cos(fan)).add(side.scale(Math.sin(fan))).add(up.scale(fan * .2)).normalize();
            Vec3 front = launch.add(axis.scale(Math.min(reach, distance + radius)));
            var stop = space.trace(launch, front);
            if (stop.blocked()) {
                extinguished.add(i);
                impact("claw", stop.at(), stop.normal());
                continue;
            }
            Vec3 at = front.subtract(axis.scale(radius));
            blades.add(new FoxFrame.Blade(i, at, axis, radius, power));
            // 月牙是竖向展开的弧刃，不能用五条同半径球形走廊覆盖刃间的安全区。
            var bounds = new AABB(at, front).inflate(radius);
            Vec3 basis = up;
            space.hit(move, hit, bounds, launch, box -> intersectsBlade(box, at, axis, basis, radius),
                    victim -> {
                        if (space.damage(move, victim, launch, true, false))
                            impact("claw", victim.getBoundingBox().getCenter());
                    });
        }
    }

    private static boolean intersectsBlade(AABB box, Vec3 at, Vec3 axis, Vec3 up, double radius) {
        Vec3 before = null;
        for (int i = 0; i <= 10; i++) {
            double angle = (i / 5.0 - 1) * 1.42;
            Vec3 point = at.add(axis.scale(Math.cos(angle) * radius)).add(up.scale(Math.sin(angle) * radius));
            if (before != null && FoxArena.sweep(box, before, point, .29)) return true;
            before = point;
        }
        return false;
    }

    private void planDash(BeastMoveDefinition move) {
        Vec3 flat = new Vec3(focus.x - origin.x, 0, focus.z - origin.z);
        double reach = move.hit().far();
        double distance = Math.min(reach, Math.max(5, flat.length() + 10));
        Vec3 beyond = origin.add(forward.scale(distance));
        Vec3 high = beyond.add(0, Math.max(3, focus.y - origin.y + 2), 0);
        var support = space.trace(high, beyond.add(0, -6, 0));
        landing = support.blocked() ? support.at() : beyond;
        fox.playSound(SoundEvents.FOX_SCREECH, 1.8F, 1.4F);
    }

    private void chase(BeastMoveDefinition move, int tick) {
        if (!move.activeAt(tick)) return;
        int first = move.activeTicks().first(), end = move.activeTicks().last();
        if (tick == first) planDash(move);
        double reach = move.hit().far();
        double u = (tick - first) / (double) (end - first);
        Vec3 contact = origin.add(FoxArena.bounded(focus.subtract(origin).add(0, -1.55, 0), reach));
        double approach = Math.clamp(origin.distanceTo(contact) / Math.max(.1, origin.distanceTo(landing)), .3, .83);
        Vec3 at;
        if (u < approach) {
            double phase = u / approach;
            at = origin.lerp(contact, phase * phase * (2 - phase)).add(0, Math.sin(Math.PI * phase) * 1.45, 0);
        } else {
            double phase = (u - approach) / (1 - approach);
            at = contact.lerp(landing, phase + phase * phase * (1 - phase)).add(0, Math.sin(Math.PI * phase) * .67, 0);
        }
        Vec3 previous = fox.position();
        Vec3 velocity = FoxArena.bounded(at.subtract(previous), Math.max(0, reach - travelled));
        fox.glide(previous.add(velocity));
        travelled += previous.distanceTo(fox.position());
        float pitch = (float) Math.clamp(Math.toDegrees(Math.atan2(velocity.y, .3 + velocity.horizontalDistance())), -32, 32);
        body = new FoxPose("chase", tick / 20.0, fox.position(), fox.lockedMoveYaw(), pitch, 1, Vec3.ZERO);
        Vec3 from = previous.add(0, 1.5, 0), to = body.chest();
        double radius = move.hit().halfWidth();
        space.hit(move, hit, new AABB(from, to).inflate(radius), from, box -> FoxArena.sweep(box, from, to, radius),
                actor -> {
                    if (space.damage(move, actor, from, false, false)) impact("chase", actor.getBoundingBox().getCenter());
                });
        if (!landed && u > approach && velocity.y <= 0) {
            var ground = space.trace(fox.position().add(0, .35, 0), fox.position().add(0, -.28, 0));
            if (ground.blocked() && ground.normal().y > .5) {
                landed = true;
                impact("landing", ground.at(), ground.normal());
                fox.playSound(SoundEvents.GENERIC_BIG_FALL, 1.4F, .88F);
            }
        }
    }

    private void exhale(BeastMoveDefinition move, int tick, double time) {
        double lift = ease(time, .45, 1.18) * (1 - ease(time, 4.62, 5.55));
        fox.glide(origin.add(0, 3.2 * lift, 0));
        Vec3 gap = focus.subtract(fox.position()).add(0, -2.82, 0);
        float pitch = (float) (Math.clamp(Math.toDegrees(Math.atan2(gap.y, gap.horizontalDistance())), -53, 49) * lift);
        body = new FoxPose("breath", time, fox.position(), fox.getYRot(), pitch, 1, Vec3.ZERO);
        if (move.activeAt(tick)) spray(move, body, focus, tick - move.activeTicks().first());
    }

    private void spray(BeastMoveDefinition move, FoxPose caster, Vec3 target, int age) {
        int length = move.activeTicks().last() - move.activeTicks().first() + 1;
        double swing = Math.sin((age / (double) length - .5) * 1.55) * RULES.breathSpread();
        Vec3 from = caster.mouth(), aim = target.subtract(from);
        Vec3 direction = (aim.lengthSqr() < .01 ? caster.forward() : aim.normalize()).yRot((float) swing);
        Vec3 end = from.add(direction.scale(move.hit().far() * ease(age, -1, 7)));
        double strength = ease(age, -1, 3) * (1 - ease(age, length - 4, length));
        breath = new FoxFrame.Beam(from, space.trace(from, end).at(), strength);
        if (age % RULES.pulseInterval() == 0) hit.clear();
        if (age % 16 == 0) fox.playSound(SoundEvents.BLAZE_SHOOT, 1.6F, .59F);
        space.beam(move, hit, breath, move.hit().halfWidth(), null);
    }

    private Vec3 lotusBase(Vec3 center) {
        var floor = space.trace(center, center.add(0, -3.8, 0));
        return floor.blocked() ? floor.at().add(0, .06, 0) : center.add(0, -3.8, 0);
    }

    private void lotus(BeastMoveDefinition move, int tick) {
        if (!move.activeAt(tick)) return;
        int age = tick - move.activeTicks().first();
        if (age == 0) fox.playSound(SoundEvents.FIRECHARGE_USE, 2.3F, .73F);
        if (age % RULES.pulseInterval() == 0) hit.clear();
        double bloom = ease(age, 0, 24);
        double radius = move.hit().halfWidth() * (.22 + .78 * bloom);
        double height = RULES.lotusHeight();
        var region = new AABB(focus.x - radius, focus.y, focus.z - radius,
                focus.x + radius, focus.y + height, focus.z + radius);
        Vec3 origin = focus.add(0, .45, 0);
        space.hit(move, hit, region, origin, box -> {
            double y = Math.clamp(box.getCenter().y, focus.y, focus.y + height);
            return box.distanceToSqr(new Vec3(focus.x, y, focus.z)) <= radius * radius;
        }, actor -> space.damage(move, actor, origin, true, true));
    }

    private void gaze(BeastMoveDefinition move, int tick) {
        var from = body.brow();
        if (tick == move.activeTicks().first()) {
            Vec3 direction = NineTailedFoxEntity.gazeAxis(body, focus);
            double radius = move.hit().far();
            for (var actor : space.targets(new AABB(from, from).inflate(radius))) {
                if (links.size() >= move.maximumTargets()) break;
                Vec3 head = actor.getEyePosition(), gap = head.subtract(from);
                if (gap.lengthSqr() > radius * radius || gap.normalize().dot(direction) < Math.cos(RULES.gazeHalfAngle())
                        || !space.clear(from, head) || CombatDodgeService.isDodging(actor)) continue;
                links.add(new FoxFrame.Link(actor.getId(), head, 0));
                space.damage(move, actor, from, true, false);
            }
            fox.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 2.2F, .78F);
        }
        for (int i = links.size() - 1; i >= 0; i--) {
            var link = links.get(i);
            if (!(fox.level().getEntity(link.id()) instanceof LivingEntity actor) || !space.legal(actor)) {
                links.remove(i);
                continue;
            }
            Vec3 head = actor.getEyePosition();
            boolean escape = !move.activeAt(tick) || CombatDodgeService.isDodging(actor)
                    || !space.clear(from, head) || head.distanceTo(from) > move.hit().far();
            if (link.broken() > 0 || escape) {
                if (link.broken() >= .99) links.remove(i);
                else links.set(i, new FoxFrame.Link(actor.getId(), head, link.broken() + .1));
                continue;
            }
            links.set(i, new FoxFrame.Link(actor.getId(), head, 0));
            Vec3 pull = body.chest().subtract(actor.getBoundingBox().getCenter());
            if (pull.lengthSqr() < 4 || actor.isPassenger()) continue;
            Vec3 velocity = pull.normalize().scale(RULES.pullSpeed());
            Vec3 delta = actor instanceof ServerPlayer
                    ? actor.getDeltaMovement().lerp(velocity, .59) : velocity;
            AABB path = actor.getBoundingBox().expandTowards(delta);
            if (fox.loaded(path) && fox.level().getWorldBorder().isWithinBounds(path)) space.pull(actor, delta);
        }
    }

    private void copies(BeastMoveDefinition move, int tick, double time) {
        if (tick < move.activeTicks().first()) return;
        var plan = RULES.mirage();
        if (tick == move.activeTicks().first()) {
            fox.playSound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 2.1F, 1.14F);
        }
        // 复用真身的技能槽，按实际释放时间起算；分身消散后仍要等对应法术冷却。
        if (tick == plan.breath()) fox.reserve("breath");
        if (tick == plan.orbs()) fox.reserve("sparks");
        if (tick == plan.dash()) fox.reserve("chase");
        if (tick == plan.pounce() || tick == plan.jab()) fox.reserve("claw");
        double split = ease(time, .65, 2.3);
        double alpha = ease(time, .65, 1.55) * (1 - ease(tick, plan.fade(), move.totalTicks()));
        Vec3 sky = SkyBattleRules.vector(plan.air()).add(.8 * Math.sin(time * .9), .3 * Math.sin(time * 1.7), 0);
        Vec3 side = SkyBattleRules.vector(plan.flank()).add(-1.1 * Math.sin((time - 2) * .65), 0, .8 * Math.sin(time * .8));
        var high = illusionAt(sky, split);
        var wing = illusionAt(side, split);
        if (tick == plan.breath()) airAim = secondTarget(high);
        var airFocus = airAim == null ? focus : airAim;
        air = new FoxPose("mindAir", time, high, look(high, airFocus), -9, alpha, Vec3.ZERO);
        flank = new FoxPose("mindSide", time, wing, look(wing, focus), 0, alpha, Vec3.ZERO);
        var fire = fox.art("breath");
        if (tick >= plan.breath() && tick - plan.breath() <= fire.activeTicks().last() - fire.activeTicks().first())
            spray(fire, air, airFocus, tick - plan.breath());
        orbs.tick(flank, tick, focus, true);
        double run = ease(tick, plan.dash(), plan.pounce() - 24);
        double leap = ease(tick, plan.pounce() - 24, plan.pounce());
        double retreat = ease(time, 7.65, 9.25);
        double distance = Math.max(0, focus.subtract(origin).horizontalDistance() - 2.8);
        double close = Math.min(2.8, distance);
        Vec3 approach = origin.add(forward.scale((distance - close) * run + close * leap - .64 * retreat));
        fox.glide(approach);
        body = FoxPose.body("copies", time, fox.position(), fox.getYRot());
        if (tick == plan.pounce() || tick == plan.jab()) {
            hit.clear();
            Vec3 from = body.near(), end = body.chest().add(forward.scale(2));
            double radius = move.hit().halfWidth();
            space.hit(move, hit, new AABB(from, end).inflate(radius), body.chest(),
                    box -> FoxArena.sweep(box, from, end, radius), actor -> {
                        if (space.damage(move, actor, body.chest(), false, false))
                            impact("pounce", actor.getBoundingBox().getCenter());
                    });
            fox.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, 1.14F);
        }
    }

    private Vec3 illusionAt(Vec3 offset, double amount) {
        Vec3 start = origin.add(0, 1, 0);
        var stop = space.trace(start, start.add(FoxArena.offset(forward, offset).scale(amount)));
        return stop.at().add(0, -1, 0);
    }

    private Vec3 secondTarget(Vec3 sky) {
        double r = fox.art("breath").hit().far();
        for (var actor : space.targets(new AABB(sky, sky).inflate(r))) {
            Vec3 p = actor.getBoundingBox().getCenter();
            if (actor != primary && p.distanceTo(sky) <= r && space.clear(sky, p)) return p;
        }
        return focus;
    }

    private static float look(Vec3 origin, Vec3 target) {
        return BeastGeometry.yawToward(target.x - origin.x, target.z - origin.z);
    }
}
