package com.example.yuanxian.entity.beast;

import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.entity.beast.BeastManeuver.Kind;
import com.example.yuanxian.entity.tactics.ApproachSlots;
import com.example.yuanxian.entity.tactics.CombatRoute;
import com.example.yuanxian.entity.tactics.Footwork;
import com.example.yuanxian.entity.tactics.Footwork.Medium;
import com.example.yuanxian.entity.tactics.MotionCue;
import com.example.yuanxian.entity.tactics.TacticalRules;
import com.example.yuanxian.entity.tactics.TargetTrail;
import com.example.yuanxian.wilderness.ExpeditionRules;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Geometric choices are separate from the attack clock. No damage or cost is applied here. */
final class BeastRoutes {
    private BeastRoutes() {}

    static boolean rush(Kind kind) {
        return switch (kind) {
            case PACK, BADGER_CHARGE, BANK_CHARGE, FROST_BOUND, REEF_SWIM, CORPSE_FLANK, FOX_FEINT,
                    TIGER_BOUND, SHOULDER, CUT_SIDE, STAR_RISE, MIST_RISE, UPPERCUT -> true;
            default -> false;
        };
    }

    static boolean groundEnd(Kind kind) {
        return switch (kind) {
            case VULTURE_ARC, CANOPY, REEF_SWIM, ICE_DIVE, STAR_RISE, MIST_RISE -> false;
            default -> true;
        };
    }

    static MotionCue cue(BeastManeuver v) {
        return switch (v.kind()) {
            case FROST_BOUND, EMBER_SIDE, TIGER_BOUND, BIRD_BACK -> MotionCue.BOUND;
            case FOX_FEINT, SAND_SLIDE -> MotionCue.FEINT;
            case ICE_DIVE, REEF_SWIM -> MotionCue.SWIM;
            case CLIFF_CLIMB, ROOT_DROP -> MotionCue.CLIMB;
            case TIDE_BACK, SCORPION_BACK, TALISMAN_BACK, MIASMA_BACK, HAMMER_BACK -> MotionCue.RETREAT;
            case MIST_RISE, STAR_RISE, UPPERCUT, APE_STEP -> MotionCue.BRACE;
            case CANOPY -> MotionCue.RISE;
            case VULTURE_ARC -> MotionCue.GLIDE;
            default -> MotionCue.STEP;
        };
    }

    static int preferred(Kind kind, TargetTrail trail, int rank, int last) {
        if (kind == Kind.FAN_SIDE || kind == Kind.SAND_SLIDE) return trail.lateral() > 0 ? -1 : 1;
        if (trail.circling() != 0 && (rank >= 3 || kind == Kind.SAND_FOLLOW || kind == Kind.CUT_SIDE
                || kind == Kind.BADGER_CHARGE || kind == Kind.BANK_CHARGE || kind == Kind.LANTERN_BLOCK))
            return trail.circling();
        return last;
    }

    static boolean trigger(BeastEntity b, BeastMoveDefinition move, LivingEntity target, TargetTrail trail,
                           ApproachSlots slots, boolean hit) {
        var v = move.maneuver();
        Vec3 delta = target.position().subtract(b.position());
        double gap = delta.horizontalDistance();
        if (!b.maneuverAllowed(v, target)) return false;
        return switch (v.kind()) {
            case PACK, CORPSE_FLANK -> companion(b, target, slots);
            case BADGER_CHARGE, CUT_SIDE, ANKLE_STEP -> trail.circling() != 0 && v.accepts(gap);
            case ARMOR_TURN -> gap <= move.useRange().maximum() && b.getLookAngle().dot(delta) < 0;
            case BIRD_BACK, TALISMAN_BACK -> v.accepts(gap);
            case SPORE_EDGE, ECHO_STEP, GU_SIDE, BURST_SIDE -> b.maneuverAnchor(v, target) != null;
            case CRAB_BANK -> gap > move.useRange().maximum() && v.accepts(gap) && shore(b, b.position());
            case SCORPION_BACK -> !hit && delta.dot(BeastGeometry.forward(b.lockedMoveYaw())) > 0;
            case LANTERN_BLOCK, LAVA_BANK -> sideways(trail);
            case BANK_CHARGE, FORD_BLOCK -> sideways(trail) && (shore(b, b.position()) || shore(b, target.position()));
            case EMBER_SIDE, TIDE_BACK, MIASMA_BACK -> v.accepts(gap);
            case CLIFF_CLIMB -> delta.y > b.maxUpStep() && Footwork.wall(b, b.position());
            case FALLS_SLIDE -> trail.circling() != 0 && shore(b, b.position());
            case FROST_BOUND, FOX_FEINT, SHOULDER -> trail.withdrawing() && v.accepts(gap);
            case GRASP_FOLLOW -> trail.withdrawing() && trail.recentlyClose();
            case CRYSTAL_EDGE -> trail.withdrawing() && b.getLookAngle().dot(delta) > 0;
            case ICE_DIVE -> target.isInWater() && iceAbove(b, target.blockPosition());
            case HAMMER_BACK -> !hit;
            case REEF_SWIM -> target.isInWater() && trail.approaching() && !sideways(trail)
                    && ProvincialAnimal.nearReef((net.minecraft.server.level.ServerLevel)b.level(), b.blockPosition());
            case SAND_SLIDE, FAN_SIDE -> sideways(trail);
            case ROOT_DROP -> trail.circling() != 0 && ProvincialAnimal.nearLog((net.minecraft.server.level.ServerLevel)b.level(), b.blockPosition());
            case REED_STEP -> shore(b, b.position()) && gap <= move.useRange().maximum();
            case PALM_SIDE, PIERCE_SIDE -> blockedLine(b, target);
            case ICE_SLIDE -> !hit && iceOrSnow(b);
            case SAND_FOLLOW -> sideways(trail) && gap >= move.useRange().middle();
            case TIGER_BOUND -> b instanceof ThunderTigerEntity tiger && tiger.isEnraged()
                    && !tiger.isHornBroken() && !tiger.isPresentationShown() && v.accepts(gap);
            case STAR_RISE, MIST_RISE, UPPERCUT -> v.accepts(delta.y);
            case APE_STEP -> b instanceof FieldEncounterBoss && b.maneuverAnchor(v, target) != null;
            case TIDE_SIDE, ARC_SIDE, CANOPY, VULTURE_ARC -> true;
            case SWALLOW_BACK, ELBOW, LOTUS_BACK -> false;
        };
    }

    private static boolean sideways(TargetTrail trail) {
        return Math.abs(trail.lateral()) >= TacticalRules.get().flank();
    }

    static boolean companion(BeastEntity b, LivingEntity target, ApproachSlots slots) {
        return slots.hasPartner(target) && !b.level().getEntitiesOfClass(BeastEntity.class,
                target.getBoundingBox().inflate(b.definition().attributes().followRange()),
                other -> other != b && other.isAlive() && other.getTarget() == target
                        && (b instanceof DemonWolfEntity ? other instanceof DemonWolfEntity
                        : other instanceof com.example.yuanxian.entity.undead.UndeadEntity corpse && !corpse.variant().archer())
                        && (other.distanceToSqr(target) < b.distanceToSqr(target)
                        || other.distanceToSqr(target) == b.distanceToSqr(target) && other.getId() < b.getId())).isEmpty();
    }

    private static boolean blockedLine(BeastEntity b, LivingEntity target) {
        return blockedLine(b, target, b.position());
    }

    private static boolean blockedLine(BeastEntity b, LivingEntity target, Vec3 feet) {
        Vec3 start = feet.add(0, b.getBbHeight() * .45, 0);
        Vec3 end = target.getBoundingBox().getCenter();
        if (!CombatTargetLock.clear(b, start, end)) return true;
        return !b.level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(start, end).inflate(.25),
                entity -> entity != b && entity != target && entity.isAlive()
                        && entity.getBoundingBox().clip(start, end).isPresent()).isEmpty();
    }

    private static boolean iceOrSnow(BeastEntity b) {
        var level = b.level();
        var floor = level.getBlockState(b.blockPosition().below());
        return floor.is(BlockTags.ICE) || floor.is(Blocks.SNOW_BLOCK) || floor.is(Blocks.SNOW)
                || level.getBlockState(b.blockPosition()).is(Blocks.SNOW);
    }

    private static boolean iceAbove(BeastEntity b, BlockPos block) {
        for (int i = 1; i <= 5; i++) {
            BlockPos above = block.above(i);
            if (!b.level().hasChunkAt(above)) return false;
            if (b.level().getBlockState(above).is(BlockTags.ICE)) return true;
        }
        return false;
    }

    private static boolean shore(BeastEntity b, Vec3 point) {
        if (Footwork.water(b, point)) return true;
        for (var direction : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            for (int d = 1; d <= 3; d++) {
                Vec3 near = point.add(direction.getStepX() * d, 0, direction.getStepZ() * d);
                if (Footwork.water(b, near) || Footwork.water(b, near.subtract(0, 1, 0))) return true;
            }
        }
        return false;
    }

    static CombatRoute plan(BeastEntity b, BeastMoveDefinition move, LivingEntity target, int side) {
        var v = move.maneuver();
        Vec3 start = b.position();
        Vec3 forward = Footwork.direction(start, target.position());
        Vec3 cross = Footwork.left(forward).scale(side);
        double d = v.distance();
        int ticks = v.ticks();
        var route = new CombatRoute(b);
        Vec3 end;
        switch (v.kind()) {
            case ARMOR_TURN, UPPERCUT -> {
                return route.line(start, v.prepareTicks() > 0 ? v.prepareTicks() : ticks, Medium.GROUND);
            }
            case SPORE_EDGE, ECHO_STEP, GU_SIDE, BURST_SIDE, LANTERN_BLOCK -> {
                Vec3 anchor = b.maneuverAnchor(v, target);
                if (anchor == null) return null;
                Vec3 delta = anchor.subtract(start).multiply(1, 0, 1);
                if (delta.lengthSqr() < .04) return null;
                end = start.add(delta.normalize().scale(Math.min(d, delta.length())));
            }
            case TALISMAN_BACK, BIRD_BACK -> {
                d = ExpeditionRules.get().number("retreat_distance");
                end = start.add(cross.subtract(forward).normalize().scale(d));
                if (!CombatTargetLock.clear(b, end.add(0, b.getEyeHeight(), 0), target.getBoundingBox().getCenter()))
                    return null;
                if (v.kind() == Kind.BIRD_BACK) return leap(route, end, ticks, v.height());
            }
            case ANKLE_STEP, GRASP_FOLLOW -> {
                double ahead = Math.min(d, Math.max(0, start.subtract(target.position()).horizontalDistance()
                        - (b.getBbWidth() + target.getBbWidth()) * .5));
                if (ahead <= .05) return null;
                end = start.add(forward.scale(ahead));
            }
            case HAMMER_BACK, SCORPION_BACK, ICE_SLIDE -> {
                double sign = v.kind() == Kind.ICE_SLIDE ? 1 : -1;
                end = start.add(BeastGeometry.forward(b.lockedMoveYaw()).scale(sign * d));
                return route.line(end, ticks, v.kind() == Kind.HAMMER_BACK ? Medium.SHORE : Medium.GROUND);
            }
            case TIDE_BACK, MIASMA_BACK -> {
                end = start.add(cross.subtract(forward).normalize().scale(d));
                if (v.kind() == Kind.TIDE_BACK) {
                    if (Footwork.water(b, end) || !shore(b, end)) return null;
                    return route.line(end, ticks, Medium.SHORE);
                }
            }
            case PACK, CORPSE_FLANK -> {
                Vec3 to = target.position();
                double gap = to.subtract(start).horizontalDistance();
                double turn = 2 * Math.asin(Math.min(1, d / (2 * Math.max(gap, d))));
                end = to.subtract(forward.scale(gap * Math.cos(turn))).add(cross.scale(gap * Math.sin(turn)));
                end = new Vec3(end.x, start.y, end.z);
            }
            case EMBER_SIDE, TIGER_BOUND -> {
                return leap(route, start.add(cross.scale(d)), ticks, v.height());
            }
            case FROST_BOUND -> {
                end = start.add(cross.scale(Math.sqrt(.75) * d)).add(forward.scale(d * .5));
                return leap(route, end, ticks, v.height());
            }
            case FOX_FEINT -> {
                int half = ticks / 2;
                Vec3 feint = start.add(cross.scale(v.width()));
                end = feint.add(forward.subtract(cross).normalize().scale(d));
                return route.line(feint, half, Medium.GROUND).line(end, ticks - half, Medium.GROUND);
            }
            case ICE_DIVE -> {
                end = start.add(forward.scale(d));
                return route.line(start.add(0, -v.height(), 0), ticks / 2, Medium.WATER)
                        .line(end.add(0, -v.height(), 0), ticks - ticks / 2, Medium.WATER)
                        .line(end, v.finishTicks(), Medium.WATER);
            }
            case REEF_SWIM -> {
                end = start.add(forward.add(cross).normalize().scale(d));
                return route.arc(end, ticks, -v.height(), Medium.WATER);
            }
            case CLIFF_CLIMB -> {
                double elevation = Math.min(d, target.getY() - start.y);
                var edge = start.add(0, elevation, 0);
                double over = b.getBbWidth() + .5;
                Vec3 ledge = Footwork.surface(b, edge.add(forward.scale(over)), .1, b.maxUpStep());
                if (ledge == null || !Footwork.fits(b, ledge, Medium.GROUND)) return null;
                int topTicks = Math.max(1, ticks / 4);
                double lip = Math.min(elevation, b.getBbHeight() * .5 + .05);
                return route.line(edge.subtract(0, lip, 0), ticks - 2 * topTicks, Medium.WALL)
                        .line(edge, topTicks, Medium.AIR).line(ledge, topTicks, Medium.AIR);
            }
            case ROOT_DROP -> {
                Vec3 top = start.add(cross.scale(d)).add(0, v.height(), 0);
                if (!Footwork.wall(b, top) || !Footwork.wall(b, start)) return null;
                return route.line(top, ticks, Medium.WALL).line(top.add(0, -v.height(), 0), v.finishTicks(), Medium.AIR)
                        .lands(Medium.GROUND) ? route : null;
            }
            case CANOPY -> { return canopy(b, v, side); }
            case VULTURE_ARC -> { return turnFlight(b, v, side); }
            case CRAB_BANK, TIDE_SIDE, REED_STEP, FORD_BLOCK, FALLS_SLIDE, BANK_CHARGE -> {
                if (v.kind() == Kind.TIDE_SIDE && !shore(b, target.position())) return null;
                Vec3 direction = switch (v.kind()) {
                    case BANK_CHARGE, FALLS_SLIDE, FORD_BLOCK -> forward.add(cross).normalize();
                    default -> cross;
                };
                end = start.add(direction.scale(d));
                if (!shore(b, end) && v.kind() != Kind.FORD_BLOCK) return null;
                if (v.kind() == Kind.BANK_CHARGE && Footwork.water(b, end)) return null;
                if ((v.kind() == Kind.REED_STEP || v.kind() == Kind.TIDE_SIDE) && blockedLine(b, target, end))
                    return null;
                return route.line(end, ticks, v.kind() == Kind.BANK_CHARGE ? Medium.GROUND : Medium.SHORE);
            }
            case STAR_RISE, MIST_RISE -> {
                Vec3 landing = start.add(cross.scale(d));
                if (!Footwork.fits(b, landing, Medium.GROUND)) return null;
                end = landing.add(0, v.height(), 0);
                if (!CombatTargetLock.clear(b, end.add(0, b.getEyeHeight(), 0), target.getBoundingBox().getCenter()))
                    return null;
                return route.line(start, v.prepareTicks(), Medium.GROUND).line(end, ticks, Medium.AIR);
            }
            case APE_STEP -> {
                Vec3 at = b.maneuverAnchor(v, target);
                if (at == null) return null;
                end = start.add(Footwork.direction(start, at).scale(Math.min(d, start.subtract(at).horizontalDistance())));
                return route.line(start, v.prepareTicks(), Medium.GROUND).line(end, ticks, Medium.GROUND)
                        .line(end, v.finishTicks(), Medium.GROUND);
            }
            case CUT_SIDE, SHOULDER -> end = start.add(cross.add(forward).normalize().scale(d));
            default -> end = start.add(cross.scale(d));
        }
        if ((v.kind() == Kind.PALM_SIDE || v.kind() == Kind.PIERCE_SIDE) && blockedLine(b, target, end))
            return null;
        if ((v.kind() == Kind.PALM_SIDE || v.kind() == Kind.PIERCE_SIDE || v.kind() == Kind.ARC_SIDE
                || v.kind() == Kind.CRYSTAL_EDGE)
                && !CombatTargetLock.clear(b, end.add(0, b.getEyeHeight(), 0), target.getBoundingBox().getCenter())) return null;
        return route.line(end, ticks, Medium.GROUND);
    }

    private static CombatRoute leap(CombatRoute route, Vec3 end, int ticks, double height) {
        route.arc(end, ticks, height, Medium.AIR);
        return route.lands(Medium.GROUND) ? route : null;
    }

    private static CombatRoute canopy(BeastEntity b, BeastManeuver v, int side) {
        Vec3 start = b.position();
        Vec3 ground = Footwork.surface(b, start, .1, v.far() + 1);
        if (ground == null) return null;
        int radius = (int) Math.ceil(v.distance());
        Vec3 best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        var base = BlockPos.containing(ground);
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-radius, (int)v.near(), -radius),
                base.offset(radius, (int)v.far(), radius))) {
            if (!b.level().hasChunkAt(pos) || !b.level().getBlockState(pos).is(BlockTags.LEAVES)) continue;
            Vec3 end = Vec3.atBottomCenterOf(pos).add(side * (b.getBbWidth() + 1) * .5, 0, 0);
            double delta = end.subtract(start).horizontalDistance();
            if (delta > v.distance() || delta >= bestDistance || !Footwork.clear(b, start, end, Medium.AIR)) continue;
            bestDistance = delta;
            best = end;
        }
        return best == null ? null : new CombatRoute(b).line(best, v.ticks(), Medium.AIR);
    }

    private static CombatRoute turnFlight(BeastEntity b, BeastManeuver v, int side) {
        Vec3 forward = BeastGeometry.forward(b.lockedMoveYaw());
        Vec3 across = Footwork.left(forward).scale(side);
        Vec3 anchor = b.lockedAimPoint();
        Vec3 past = anchor.add(forward.scale(v.distance() * .88)).add(across.scale(v.width() * .2));
        Vec3 floor = Footwork.surface(b, past, 2, v.far());
        if (floor == null) return null;
        Vec3 low = floor.add(0, v.height(), 0);
        var route = new CombatRoute(b).line(low, v.prepareTicks(), Medium.AIR);
        // Round the far end of the dive, losing forward speed as the inside wing folds.
        route.append(v.ticks(), Medium.AIR, tick -> {
            double f = (double) tick / v.ticks();
            double u = 1 - f;
            double along = .88 * u * u + 2 * 1.29 * f * u + .65 * f * f;
            Vec3 at = new Vec3(anchor.x, low.y, anchor.z).add(forward.scale(v.distance() * along))
                    .add(across.scale(v.width() * (1 - .8 * u * u)));
            var surface = Footwork.surface(b, at, .25, v.height() + .25);
            return surface == null ? null : surface.add(0, v.height(), 0);
        });
        if (!route.valid()) return null;
        Vec3 exit = route.end().subtract(forward.scale(1.4 * v.distance()))
                .subtract(across.scale(.8 * v.width())).add(0, (v.near() + v.far()) * .5 - v.height(), 0);
        return route.line(exit, v.finishTicks(), Medium.AIR);
    }

    static CombatRoute climbOut(BeastEntity b, BeastManeuver v) {
        Vec3 floor = Footwork.surface(b, b.position(), .05, v.far());
        if (floor == null || floor.y + v.near() <= b.getY()) return null;
        return new CombatRoute(b).line(floor.add(0, v.near(), 0), v.finishTicks(), Medium.AIR);
    }
}
