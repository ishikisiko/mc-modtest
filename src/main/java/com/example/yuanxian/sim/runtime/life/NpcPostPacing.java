package com.example.yuanxian.sim.runtime.life;

import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.sim.commerce.CommerceRules;
import com.example.yuanxian.sim.life.LifeResidentView;
import com.example.yuanxian.sim.runtime.avatar.WorldSimAvatars;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;

/**
 * 当值的店家和向导在岗位旁走几步。始终不超出交易规则允许的岗位范围，因此不会关掉顾客的菜单；
 * 有人走近就回到原位站好。
 */
final class NpcPostPacing {
    private static final double CUSTOMER_RANGE = 4;
    private static final int REACH = 2, SEARCH = 8;

    private final NpcEntity npc;
    private boolean walking;
    private long restUntil, legDeadline;

    NpcPostPacing(NpcEntity npc) { this.npc = npc; }

    static boolean applies(LifeResidentView life) {
        return "working".equals(life.phase()) && life.targetId().equals(life.workId())
                && (life.role().equals("guide") ? life.activity().equals("social")
                    : CommerceRules.ROLES.contains(life.role()) && life.activity().equals("work"));
    }

    /** 人已离开岗位范围时返回 false，由起居流程按失去岗位处理。 */
    boolean tick(ServerLevel level, BlockPos post, double speed) {
        double away = npc.distanceToSqr(post.getX() + .5, post.getY(), post.getZ() + .5);
        if (away > 9) return false;
        long now = level.getGameTime();
        if (walking && !npc.getNavigation().isDone() && now < legDeadline) {
            if (level.getNearestPlayer(npc, CUSTOMER_RANGE) == null || npc.getNavigation().getPath().getTarget().equals(post)) return true;
        }
        if (walking) {
            reset();
            restUntil = now + npc.getRandom().nextIntBetweenInclusive(50, 150);
        }
        boolean customer = level.getNearestPlayer(npc, CUSTOMER_RANGE) != null;
        boolean home = npc.blockPosition().equals(post);
        if (!npc.onGround() || home && (customer || now < restUntil) || !home && !customer && now < restUntil) return true;
        if (!home && (customer || npc.getRandom().nextBoolean())) {
            if (!walk(level, post, post, speed, now)) restUntil = now + 40;
            return true;
        }
        for (int i = 0; i < 6; i++) {
            BlockPos to = post.offset(npc.getRandom().nextIntBetweenInclusive(-REACH, REACH), 0,
                    npc.getRandom().nextIntBetweenInclusive(-REACH, REACH));
            if (to.distSqr(post) > REACH * REACH + 1 || to.equals(npc.blockPosition()) || !standing(level, to)
                    || !NpcSpacing.free(npc, to)) continue;
            if (walk(level, to, post, speed, now)) return true;
        }
        restUntil = now + npc.getRandom().nextIntBetweenInclusive(50, 150);
        return true;
    }

    void reset() {
        if (!walking) return;
        walking = false;
        npc.getNavigation().stop();
        var navigation = (NpcLifeNavigation) npc.getNavigation();
        navigation.setStreetSearchRange(0);
        navigation.setGivesWay(true);
    }

    private boolean walk(ServerLevel level, BlockPos to, BlockPos post, double speed, long now) {
        if (!WorldSimAvatars.loadedArea(level, new AABB(npc.blockPosition()).inflate(SEARCH * 2))) return false;
        var navigation = (NpcLifeNavigation) npc.getNavigation();
        navigation.setStreetSearchRange(SEARCH);
        Path path = navigation.createPath(to, 0);
        boolean ok = path != null && path.canReach();
        for (int i = 0; ok && i < path.getNodeCount(); i++) {
            BlockPos node = path.getNode(i).asBlockPos();
            ok = node.getY() == post.getY() && node.distSqr(post) <= REACH * REACH + 2;
        }
        if (!ok || !navigation.moveTo(path, speed)) {
            navigation.setStreetSearchRange(0);
            return false;
        }
        navigation.setGivesWay(false);
        walking = true;
        legDeadline = now + 80;
        return true;
    }

    private static boolean standing(ServerLevel level, BlockPos feet) {
        return level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
                && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
    }
}
