package com.example.yuanxian.entity.tactics;

import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.combat.runtime.CombatReactionService;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.sim.runtime.player.SectTournamentRuntime;
import com.example.yuanxian.tide.BeastTideRuntime;
import com.example.yuanxian.wilderness.dungeon.DungeonRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Collision checks shared by tactical previews and the actual incremental server moves. */
public final class Footwork {
    public enum Medium { GROUND, SHORE, WATER, AIR, WALL }
    private static final double EPSILON = 1.0e-5;
    private Footwork() {}

    public static Vec3 direction(Vec3 from, Vec3 to) {
        return new Vec3(to.x - from.x, 0, to.z - from.z).normalize();
    }

    public static Vec3 left(Vec3 forward) { return new Vec3(forward.z, 0, -forward.x); }
    public static float yaw(Vec3 direction) {
        return (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
    }

    public static void face(Mob actor, Vec3 point) {
        float rotation = yaw(point.subtract(actor.position()));
        actor.setYRot(rotation);
        actor.setYHeadRot(rotation);
        actor.setYBodyRot(rotation);
    }

    public static void halt(Mob actor) {
        actor.getNavigation().stop();
        actor.getMoveControl().setWantedPosition(actor.getX(), actor.getY(), actor.getZ(), 0);
        actor.setZza(0);
        actor.setXxa(0);
    }

    /** A room script or suspension takes control before moving a reused wild entity. */
    public static void takeOver(Mob actor) {
        if (actor instanceof BeastEntity beast) beast.stopForScript();
        if (actor instanceof NpcEntity npc) {
            npc.tactics().cancel();
            com.example.yuanxian.combat.runtime.CombatDodgeService.clear(npc.getUUID());
            com.example.yuanxian.combat.runtime.CombatGuardService.clear(npc.getUUID());
            com.example.yuanxian.combat.session.CombatSessionManager.interruptNpc(npc,
                    com.example.yuanxian.combat.session.CombatStopReason.DISALLOWED, true);
        }
        halt(actor);
        actor.setDeltaMovement(Vec3.ZERO);
    }

    public static boolean movable(Mob actor) {
        return actor.isAlive() && !actor.isRemoved() && !actor.isPassenger()
                && !ControlService.isRooted(actor) && !CombatReactionService.isStaggered(actor);
    }

    public static boolean siege(Mob actor) {
        return actor instanceof BeastEntity && BeastTideRuntime.isAttacker(actor)
                || actor instanceof NpcEntity npc && BeastTideRuntime.isGuard(npc);
    }

    public static boolean inBounds(Mob actor, Vec3 point) {
        BlockPos pos = BlockPos.containing(point);
        if (!actor.isWithinRestriction(pos) || !DungeonRuntime.roomAllows(actor, pos)
                || !com.example.yuanxian.quest.QuestRuntime.tacticalPoint(actor, pos)
                || !com.example.yuanxian.wilderness.habitat.HabitatRuntime.tacticalPoint(actor, pos)) return false;
        if (actor instanceof NpcEntity && !SectTournamentRuntime.insideCourt(actor, point)) return false;
        if (actor instanceof NpcEntity npc && !BeastTideRuntime.guardStep(npc, point)) return false;
        if (actor instanceof BeastEntity beast && BeastTideRuntime.isAttacker(beast)) {
            Vec3 delta = point.subtract(actor.position());
            if (BeastTideRuntime.limitAttackerMovement(beast, delta).distanceToSqr(delta) > EPSILON) return false;
        }
        return true;
    }

    public static boolean loaded(Mob actor, AABB box) {
        return actor.level().hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ)) && actor.level().getWorldBorder().isWithinBounds(box);
    }

    public static boolean water(Mob actor, Vec3 pos) {
        BlockPos block = BlockPos.containing(pos);
        return actor.level().isLoaded(block) && actor.level().getFluidState(block).is(FluidTags.WATER);
    }

    public static boolean wall(Mob actor, Vec3 point) {
        double radius = actor.getBbWidth() / 2.0 + .25;
        for (var d : Direction.Plane.HORIZONTAL) {
            var pos = BlockPos.containing(point.x + radius * d.getStepX(), point.y + actor.getBbHeight() * .5,
                    point.z + radius * d.getStepZ());
            if (actor.level().isLoaded(pos) && actor.level().getBlockState(pos).isFaceSturdy(actor.level(), pos, d.getOpposite()))
                return true;
        }
        return false;
    }

    /** Nearest solid surface in a loaded vertical column, including slabs. */
    public static Vec3 surface(Mob actor, Vec3 at, double up, double down) {
        Vec3 top = at.add(0, up, 0);
        Vec3 bottom = at.subtract(0, down, 0);
        if (!loaded(actor, new AABB(top, bottom))) return null;
        var hit = actor.level().clip(new ClipContext(top, bottom, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, actor));
        return hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == Direction.UP && !hit.isInside()
                ? hit.getLocation() : null;
    }

    public static boolean fits(Mob actor, Vec3 feet, Medium medium) {
        AABB body = actor.getBoundingBox().move(feet.subtract(actor.position())).deflate(EPSILON);
        if (!loaded(actor, body) || !inBounds(actor, feet) || !actor.level().noCollision(actor, body)) return false;
        var block = BlockPos.containing(feet.x, feet.y + EPSILON, feet.z);
        var fluid = actor.level().getFluidState(block);
        if (fluid.is(FluidTags.LAVA)) return false;
        if (medium == Medium.AIR) return true;
        if (medium == Medium.WATER) return fluid.is(FluidTags.WATER);
        if (medium == Medium.WALL) return wall(actor, feet);
        if (medium == Medium.GROUND && !fluid.isEmpty()) return false;
        return !actor.level().noCollision(actor, body.move(0, -TacticalRules.get().footingDepth(), 0));
    }

    /** Check narrow swept subsegments rather than the entire bounding rectangle of a diagonal. */
    public static boolean clear(Mob actor, Vec3 from, Vec3 to, Medium medium) {
        int count = Math.max(1, (int) Math.ceil(from.distanceTo(to) / .25));
        for (int i = 1; i <= count; i++) {
            Vec3 point = from.lerp(to, (double)i / count);
            if (!fits(actor, point, medium)) return false;
            if (medium == Medium.GROUND || medium == Medium.SHORE) {
                BlockPos under = BlockPos.containing(point.x, point.y - EPSILON, point.z);
                if (actor.level().getFluidState(under).is(FluidTags.LAVA)) return false;
            }
        }
        return true;
    }

    /** Run one checked segment through vanilla collision. Never snap to a planned end on obstruction. */
    public static boolean advance(Mob actor, Vec3 to, Medium medium) {
        if (!movable(actor) || !clear(actor, actor.position(), to, medium)) return false;
        halt(actor);
        actor.setDeltaMovement(Vec3.ZERO);
        actor.move(MoverType.SELF, to.subtract(actor.position()));
        actor.setDeltaMovement(Vec3.ZERO);
        actor.hasImpulse = true;
        if (medium == Medium.AIR || medium == Medium.WALL) actor.fallDistance = 0;
        return actor.position().distanceToSqr(to) < EPSILON;
    }
}
