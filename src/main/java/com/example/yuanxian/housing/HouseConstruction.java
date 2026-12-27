package com.example.yuanxian.housing;

import com.example.yuanxian.courtyard.CourtyardAssemblyBlock;
import com.example.yuanxian.housing.HousingSavedData.Build;
import com.example.yuanxian.housing.HousingSavedData.Island;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;

final class HouseConstruction {
    final UUID owner;
    final Island island;
    final Build build;
    final int cost;
    final String currency;
    final long deadline;
    final ChunkLease lease;
    private final HousingTemplates.Template template;
    private final BlockPos corner;
    private final Rotation rotation;
    private final AABB bounds;

    HouseConstruction(ServerLevel level, UUID owner, Island island, Build build, int cost, String currency) {
        this.owner = owner;
        this.island = island;
        this.build = build;
        this.cost = cost;
        this.currency = currency;
        this.deadline = level.getGameTime() + 2400;
        template = HousingTemplates.get(build.house);
        var info = template.info();
        int width = build.turn % 2 == 0 ? info.width() : info.depth();
        int depth = build.turn % 2 == 0 ? info.depth() : info.width();
        corner = island.origin().offset(build.offsetX, 0, build.offsetZ);
        rotation = HousingTemplates.rotation(build.turn);
        bounds = new AABB(corner.getX(), corner.getY() - 2, corner.getZ(),
                corner.getX() + width, corner.getY() + info.height(), corner.getZ() + depth);
        var plan = IslandPlan.get();
        lease = new ChunkLease(level, island.origin(), island.origin().offset(plan.width() - 1, 0, plan.depth() - 1));
    }

    boolean contains(BlockPos pos) { return bounds.contains(pos.getX(), pos.getY(), pos.getZ()); }

    private BlockPos at(BlockPos local) {
        var info = template.info();
        return corner.offset(HousingTemplates.rotate(local, info.width(), info.depth(), build.turn));
    }

    private boolean natural(ServerLevel level, BlockPos p, BlockState old) {
        if (old.isAir()) return true;
        return p.getY() < corner.getY() && (old.is(Blocks.GRASS_BLOCK) || old.is(Blocks.DIRT))
                && !island.edits.contains(p.asLong()) && level.getBlockEntity(p) == null;
    }

    String preflight(ServerLevel level) {
        if (!level.getEntities((Entity) null, bounds, e -> e.isAlive() && !e.isSpectator()).isEmpty())
            return "施工范围内有玩家、生物或掉落物，请清空后重试。";
        for (var column : template.columns()) {
            for (int y = column.bottom(); y < Math.max(1, column.top()); y++) {
                BlockPos p = at(new BlockPos(column.x(), y, column.z()));
                if (!level.isInWorldBounds(p) || !level.getWorldBorder().isWithinBounds(p))
                    return "施工范围超出世界边界。";
                if (!natural(level, p, level.getBlockState(p)))
                    return "施工范围已有方块：" + p.toShortString() + "。请调整位置或自行清理。";
            }
        }
        return null;
    }

    /** 等待时返回 null；完工时返回空串，遇到障碍时返回原因并保留原施工单。 */
    String advance(ServerLevel level) {
        int budget = HousingConfig.BLOCKS_PER_TICK.get();
        while (build.cursor < template.units().size()) {
            var unit = template.units().get(build.cursor);
            if (unit.size() > budget) return null;
            for (var cell : unit) {
                BlockPos p = at(cell.pos());
                var target = cell.state().rotate(rotation);
                var old = level.getBlockState(p);
                if (old.equals(target)) continue;
                if (!natural(level, p, old)) return "施工受阻，请清理 " + p.toShortString() + " 后继续。";
                if (!level.isUnobstructed(target, p, CollisionContext.empty())) return null;
            }
            // 整扇门和同一张床必须在同一刻完成。异常重试可跳过该单元已写入的格子。
            CourtyardAssemblyBlock.beginEdit();
            try {
                for (var cell : unit) {
                    var p = at(cell.pos());
                    var target = cell.state().rotate(rotation);
                    if (!level.getBlockState(p).equals(target)
                            && !level.setBlock(p, target, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE))
                        throw new IllegalStateException("洞天住宅写入失败 " + p);
                }
            } finally {
                CourtyardAssemblyBlock.endEdit();
            }
            build.cursor++;
            budget -= unit.size();
        }
        for (var entry : template.blocks().entrySet()) {
            if (entry.getValue().getFluidState().isEmpty()) continue;
            BlockPos p = at(entry.getKey());
            var fluid = level.getFluidState(p);
            if (!fluid.isEmpty()) level.scheduleTick(p, fluid.getType(), fluid.getType().getTickDelay(level));
        }
        pave(level);
        return "";
    }

    private void pave(ServerLevel level) {
        var plan = IslandPlan.get();
        var gate = at(template.info().entry()).subtract(island.origin());
        int start = plan.landing().maxZ(), center = plan.arrival().getX();
        int bend = Math.min(start + 2, build.offsetZ - 1);
        int x = build.offsetX, z = build.offsetZ;
        int endX = (int) bounds.maxX - island.origin().getX(), endZ = (int) bounds.maxZ - island.origin().getZ();
        int side = switch (build.turn) {
            case 1 -> endX + 1;
            case 2 -> gate.getX() < center ? x - 2 : endX + 1;
            case 3 -> x - 2;
            default -> gate.getX();
        };
        // 北向大门与样稿一样，经四格宽的石坪出口折入三格宽的门前路。
        paveRect(level, center - 1, start, center + 2, bend - 1);
        paveRect(level, Math.min(center, side) - 1, bend - 1, Math.max(center + 1, side) + 1, bend + 1);
        if (build.turn == 0) {
            paveRect(level, side - 1, bend, side + 1, z - 1);
        } else {
            int cornerZ = build.turn == 2 ? endZ + 1 : gate.getZ();
            paveRect(level, side - 1, bend, side + 1, cornerZ + 1);
            paveRect(level, Math.min(side, gate.getX()) - 1, cornerZ - 1,
                    Math.max(side, gate.getX()) + 1, cornerZ + 1);
        }
    }

    private void paveRect(ServerLevel level, int x0, int z0, int x1, int z1) {
        var plan = IslandPlan.get();
        for (int z = Math.max(0, z0); z <= Math.min(plan.depth() - 1, z1); z++) {
            for (int x = Math.max(0, x0); x <= Math.min(plan.width() - 1, x1); x++) {
                var p = island.origin().offset(x, -1, z);
                if (contains(p) || plan.landing().contains(x, z) || island.edits.contains(p.asLong())
                        || !level.isEmptyBlock(p.above()) || !level.getBlockState(p).is(Blocks.GRASS_BLOCK)) continue;
                level.setBlock(p, Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }
}
