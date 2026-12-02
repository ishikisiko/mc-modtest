package com.example.yuanxian.logistics;

import com.example.yuanxian.logistics.array.SpaceArrayContent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

final class LogisticsNetwork {
    record Port(BlockPos pos, Direction deviceSide) {
        BlockPos device() { return pos.relative(deviceSide); }

        IItemHandler handler(ServerLevel level) {
            BlockPos target = device();
            if (!level.hasChunkAt(target) || level.getBlockState(target).getBlock() instanceof TransportPipeBlock) return null;
            return level.getCapability(Capabilities.ItemHandler.BLOCK, target, deviceSide.getOpposite());
        }

        boolean canReceive(ServerLevel level) {
            if (!level.hasChunkAt(pos)) return false;
            BlockState state = level.getBlockState(pos);
            return state.getBlock() instanceof LogisticsInterfaceBlock
                    && state.getValue(LogisticsInterfaceBlock.FACING) == deviceSide
                    && !state.getValue(LogisticsInterfaceBlock.EXTRACTING);
        }
    }

    private record Node(BlockPos pos, BlockState state) {}

    private LogisticsNetwork() {}

    static List<Port> storagePorts(ServerLevel level, BlockPos root, BlockState state, int limit) {
        List<Port> receivers = new ArrayList<>();
        var queue = new ArrayDeque<Node>();
        var visited = new HashSet<BlockPos>();
        queue.add(new Node(root, state));
        visited.add(root);
        while (!queue.isEmpty()) {
            Node node = queue.removeFirst();
            BlockState current = node.state();
            if (!node.pos().equals(root) && current.getBlock() instanceof LogisticsInterfaceBlock
                    && !current.getValue(LogisticsInterfaceBlock.EXTRACTING)) {
                receivers.add(new Port(node.pos(), current.getValue(LogisticsInterfaceBlock.FACING)));
            }
            if (visited.size() >= limit) continue;
            for (Direction side : TransportPipeBlock.DIRECTIONS) {
                if (TransportPipeBlock.deviceSide(current) == side) continue;
                BlockPos next = node.pos().relative(side);
                if (visited.contains(next) || !level.hasChunkAt(next)) continue;
                BlockState neighbor = level.getBlockState(next);
                if (!TransportPipeBlock.joins(current, side, neighbor)) continue;
                visited.add(next);
                queue.addLast(new Node(next, neighbor));
                if (visited.size() >= limit) break;
            }
        }
        return receivers;
    }

    static boolean sameInventory(ServerLevel level, BlockPos a, BlockPos b) {
        if (a.equals(b)) return true;
        if (!level.hasChunkAt(a) || !level.hasChunkAt(b)) return false;
        if (SpaceArrayContent.sharesCargo(level, a, b)) return true;
        if (a.distManhattan(b) != 1) return false;
        BlockState source = level.getBlockState(a);
        if (!(source.getBlock() instanceof ChestBlock) || source.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return false;
        BlockState target = level.getBlockState(b);
        return target.is(source.getBlock()) && target.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                && a.relative(ChestBlock.getConnectedDirection(source)).equals(b)
                && b.relative(ChestBlock.getConnectedDirection(target)).equals(a);
    }
}
