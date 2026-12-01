package com.example.yuanxian.sim.runtime.life;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Ground navigation for resident bodies, including the full collision sweep between floors. */
public final class NpcLifeNavigation extends GroundPathNavigation {
    private int streetSearchRange;

    public NpcLifeNavigation(Mob mob, Level level) { super(mob, level); }

    void setStreetSearchRange(int range) { streetSearchRange = range; }

    @Override public Path createPath(BlockPos target, int accuracy) {
        // Block changes may ask vanilla to recompute an active path. Keep that search local too.
        return streetSearchRange == 0 ? super.createPath(target, accuracy)
                : super.createPath(target, accuracy, streetSearchRange);
    }

    @Override protected PathFinder createPathFinder(int budget) {
        nodeEvaluator = new CollisionWalkNodeEvaluator();
        nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(nodeEvaluator, budget);
    }

    // Vanilla can skip a stair/corner node solely from direction, without checking the swept body.
    @Override public boolean canCutCorner(PathType type) { return false; }

    @Override protected double getGroundY(Vec3 next) {
        return Math.max(super.getGroundY(next),floor(level,BlockPos.containing(next),nodeEvaluator.canOpenDoors(),mob.getBbWidth()));
    }

    @Override public void tick() {
        if (!isDone() && !mob.onGround() && !mob.isInLiquid() && !mob.isPassenger()
                && mob.getY() > path.getNextNode().y) {
            // Vanilla skips a descending node as soon as X/Z enter its block, even while the body
            // is still above the landing. Hold that waypoint until the actual descent is finished.
            var next = path.getNextEntityPos(mob);
            mob.getMoveControl().setWantedPosition(next.x, getGroundY(next), next.z, speedModifier);
            return;
        }
        super.tick();
    }

    private static final class CollisionWalkNodeEvaluator extends WalkNodeEvaluator {
        @Override public int getNeighbors(Node[] neighbors, Node from) {
            int count = super.getNeighbors(neighbors, from), accepted = 0;
            for (int i = 0; i < count; i++) {
                Node to = neighbors[i];
                if (clearStep(currentContext.level(), from, to, mob.getBbWidth(), mob.getBbHeight(), canOpenDoors()))
                    neighbors[accepted++] = to;
            }
            return accepted;
        }
    }

    /**
     * Vanilla classifies most non-full blocks by path type, but does not sweep a normal WALKABLE
     * descent through the wall/ceiling above its landing. Check both endpoints, lift/drop and the
     * horizontal body corridor. Only hand-openable doors may be ignored; OpenDoorGoal handles them.
     * The getter is the already bounded navigation region, never a world chunk request.
     */
    static boolean clearStep(BlockGetter blocks, Node from, Node to, double width, double height, boolean doors) {
        double fy = floor(blocks,new BlockPos(from.x,from.y,from.z),doors,width);
        double ty = floor(blocks,new BlockPos(to.x,to.y,to.z),doors,width);
        double high = Math.max(fy, ty);
        AABB start = body(from.x, fy, from.z, width, height);
        AABB end = body(to.x, ty, to.z, width, height);
        AABB horizontal = body(from.x, high, from.z, width, height)
                .minmax(body(to.x, high, to.z, width, height));
        return clear(blocks, start.expandTowards(0, high - fy, 0), doors)
                && clear(blocks, end.expandTowards(0, high - ty, 0), doors)
                && clear(blocks, horizontal, doors);
    }

    private static AABB body(int x, double y, int z, double width, double height) {
        double half = width / 2;
        return new AABB(x + .5 - half, y + 1.0e-5, z + .5 - half,
                x + .5 + half, y + height - 1.0e-5, z + .5 + half);
    }

    private static double floor(BlockGetter blocks,BlockPos pos,boolean doors,double width){
        double y=WalkNodeEvaluator.getFloorLevel(blocks,pos);var state=blocks.getBlockState(pos);
        var shape=doors&&state.getBlock() instanceof com.example.yuanxian.courtyard.CourtyardDoorBlock door
                ?door.variant(state).part(door.part(state),true).shape(state.getValue(com.example.yuanxian.courtyard.CourtyardAssemblyBlock.FACING))
                :state.getCollisionShape(blocks,pos);
        double a=.5-width/2,b=.5+width/2;
        // 地毯、薄铺面和门槛可能与脚处于同一格；同时用于路径检查与实际移动高度。
        for(var box:shape.toAabbs())if(box.maxY<=.5&&box.maxX>a&&box.minX<b&&box.maxZ>a&&box.minZ<b)y=Math.max(y,pos.getY()+box.maxY);
        return y;
    }

    private static boolean clear(BlockGetter blocks, AABB body, boolean doors) {
        // A neighboring fence/wall can extend beyond the block above which the body stands.
        for (BlockPos at : BlockPos.betweenClosed(BlockPos.containing(body.minX, body.minY - 1, body.minZ),
                BlockPos.containing(body.maxX, body.maxY, body.maxZ))) {
            var state = blocks.getBlockState(at);
            if (doors && DoorBlock.isWoodenDoor(state)) continue;
            var collision=doors&&state.getBlock() instanceof com.example.yuanxian.courtyard.CourtyardDoorBlock door
                    ?door.variant(state).part(door.part(state),true).shape(state.getValue(com.example.yuanxian.courtyard.CourtyardAssemblyBlock.FACING))
                    :state.getCollisionShape(blocks,at);
            for (AABB shape : collision.toAabbs()) {
                if (body.intersects(shape.move(at))) return false;
            }
        }
        return true;
    }
}
