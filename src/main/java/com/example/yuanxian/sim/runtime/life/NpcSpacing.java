package com.example.yuanxian.sim.runtime.life;

import com.example.yuanxian.entity.npc.NpcEntity;
import it.unimi.dsi.fastutil.longs.Long2FloatMap;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 修士之间的站位和避让。碰撞箱只有 0.6 格宽，道袍和斗笠宽约 1.4 到 1.6 格，原版推挤分不开外观，
 * 所以落脚点和绕行都按外观宽度留距离。只读附近实体，不加载区块。
 */
public final class NpcSpacing {
    enum Traffic { CLEAR, FOLLOW, BLOCKED }

    /** 两个落脚点的最小中心距，隔一格站即可满足。 */
    private static final double GAP = 1.9;
    /** 歇着时比这更近就算挤在一起。 */
    private static final double CROWDED = 1.4;
    /** 从旁人身边经过的最小中心距，小于它就尝试绕开。 */
    private static final double PASSING = 1.2;
    /** 与同向的人保持的前后距离。 */
    private static final double FOLLOWING = 1.8;
    private static final int LOOK_STEPS = 4;
    private static final int STANDER_RANGE = 16, WALKER_RANGE = 5;
    private static final int CLAIM_RANGE = 9;
    private static final float BODY_COST = 8, SIDE_COST = 3;

    private NpcSpacing() { }

    /** 这一格附近没有别人站着，也没有别人正要过去站。 */
    public static boolean free(NpcEntity npc, BlockPos cell) {
        for (NpcEntity other : nearby(npc, new AABB(cell).inflate(CLAIM_RANGE, 2, CLAIM_RANGE))) {
            boolean standing = other.getNavigation().isDone();
            if (standing && within(other.position(), cell, GAP)) return false;
            BlockPos spot = other.headedFor() != null || standing ? other.headedFor() : other.getNavigation().getTargetPos();
            if (spot != null && within(Vec3.atBottomCenterOf(spot), cell, GAP)) return false;
        }
        return true;
    }

    /** 歇着的人和别人挤在一起，且应当由自己挪开。执事守岗位，正在交谈的人也不挪。 */
    public static boolean crowded(NpcEntity npc) {
        if (steward(npc)) return false;
        for (NpcEntity other : nearby(npc, npc.getBoundingBox().inflate(CROWDED, .5, CROWDED))) {
            if (other.getNavigation().isDone() && other.position().subtract(npc.position()).horizontalDistance() < CROWDED
                    && (npc.getId() > other.getId() || steward(other) || other.conversationPaused())) return true;
        }
        return false;
    }

    /** 接下来几步会不会撞上人。同向的人跟在后面；迎面相遇时只由编号较大的一方绕行，免得两边让到一处。 */
    static Traffic ahead(NpcEntity npc, Path path) {
        Vec3 course = course(npc, path);
        Traffic found = Traffic.CLEAR;
        for (NpcEntity other : nearby(npc, npc.getBoundingBox().inflate(LOOK_STEPS + 1, 1, LOOK_STEPS + 1))) {
            Path theirs = other.getNavigation().getPath();
            if (theirs == null || theirs.isDone()) {
                if (passes(path, other.position())) return Traffic.BLOCKED;
                continue;
            }
            Vec3 heading = course(other, theirs);
            if (course.dot(heading) > .5) {
                Vec3 to = other.position().subtract(npc.position());
                double forward = to.dot(course), side = Math.abs(to.x * course.z - to.z * course.x);
                if (forward > 0 && forward < FOLLOWING && side < 1) found = Traffic.FOLLOW;
                continue;
            }
            if (npc.getId() < other.getId()) continue;
            if (passes(path, other.position())) return Traffic.BLOCKED;
            for (int i = theirs.getNextNodeIndex(); i < end(theirs); i++) {
                if (passes(path, Vec3.atBottomCenterOf(theirs.getNodePos(i)))) return Traffic.BLOCKED;
            }
        }
        return found;
    }

    /** 寻路时，别人站着和即将经过的格子要加的代价，键为 {@link BlockPos#asLong}。代价有限，窄处仍可通过。 */
    static Long2FloatMap crowd(NpcEntity npc) {
        var cost = new Long2FloatOpenHashMap();
        if (fighting(npc)) return cost;
        for (NpcEntity other : nearby(npc, npc.getBoundingBox().inflate(STANDER_RANGE, 4, STANDER_RANGE))) {
            Path path = other.getNavigation().getPath();
            boolean standing = path == null || path.isDone();
            if (!standing && other.distanceToSqr(npc) > WALKER_RANGE * WALKER_RANGE) continue;
            occupy(cost, other.blockPosition());
            if (standing) continue;
            for (int i = path.getNextNodeIndex(); i < end(path); i++) occupy(cost, path.getNodePos(i));
        }
        return cost;
    }

    /** 战斗走位有自己的规则，不参与日常避让。 */
    static boolean fighting(NpcEntity npc) { return npc.combatEngaged() || npc.getTarget() != null; }

    private static void occupy(Long2FloatMap cost, BlockPos cell) {
        for (BlockPos at : BlockPos.betweenClosed(cell.offset(-1, -1, -1), cell.offset(1, 1, 1))) {
            float value = at.getX() == cell.getX() && at.getZ() == cell.getZ() ? BODY_COST : SIDE_COST;
            long key = at.asLong();
            if (cost.get(key) < value) cost.put(key, value);
        }
    }

    private static boolean passes(Path path, Vec3 body) {
        for (int i = path.getNextNodeIndex(); i < end(path); i++) {
            if (within(body, path.getNodePos(i), PASSING)) return true;
        }
        return false;
    }

    private static int end(Path path) { return Math.min(path.getNodeCount(), path.getNextNodeIndex() + LOOK_STEPS); }

    /** 水平行进方向。取再下一个节点，免得贴近当前节点时方向乱跳。 */
    private static Vec3 course(NpcEntity npc, Path path) {
        Vec3 to = Vec3.atBottomCenterOf(path.getNodePos(Math.min(path.getNextNodeIndex() + 1, path.getNodeCount() - 1)));
        return new Vec3(to.x - npc.getX(), 0, to.z - npc.getZ()).normalize();
    }

    private static boolean within(Vec3 body, BlockPos cell, double reach) {
        double dx = body.x - cell.getX() - .5, dz = body.z - cell.getZ() - .5;
        return Math.abs(body.y - cell.getY()) < 2 && dx * dx + dz * dz < reach * reach;
    }

    private static boolean steward(NpcEntity npc) { return NpcEntity.ROLE_STEWARD.equals(npc.ledgerRole()); }

    private static List<NpcEntity> nearby(NpcEntity npc, AABB box) {
        return npc.level().getEntitiesOfClass(NpcEntity.class, box, other -> other != npc && other.isAlive());
    }
}
