package com.example.yuanxian.logistics;

import com.example.yuanxian.logistics.array.SpaceArrayContent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

public final class LogisticsNetwork {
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

    /** The production bus only discovers endpoints; all inventory I/O still passes through real ports. */
    public static boolean lineStep(BlockState from, Direction direction, BlockState to) {
        boolean pipeA = from.getBlock() instanceof TransportPipeBlock;
        boolean pipeB = to.getBlock() instanceof TransportPipeBlock;
        if (pipeA && pipeB) return TransportPipeBlock.joins(from, direction, to);
        if (pipeA) return TransportPipeBlock.deviceSide(from) == direction;
        if (pipeB) return TransportPipeBlock.deviceSide(to) == direction.getOpposite();
        return from.getBlock() instanceof com.example.yuanxian.industry.MachineBlock
                || to.getBlock() instanceof com.example.yuanxian.industry.MachineBlock;
    }

    public static boolean pipe(BlockState state) { return state.getBlock() instanceof TransportPipeBlock; }
    public static boolean endpoint(BlockState state) { return state.getBlock() instanceof LogisticsInterfaceBlock; }
    public static Direction facing(BlockState state) { return TransportPipeBlock.deviceSide(state); }

    public static boolean extracting(BlockState state) { return state.getValue(LogisticsInterfaceBlock.EXTRACTING); }
    public static boolean samePort(BlockState a, BlockState b) {
        return endpoint(a) && endpoint(b) && facing(a) == facing(b) && extracting(a) == extracting(b);
    }

    public static net.minecraft.nbt.CompoundTag portProgram(ServerLevel level, BlockPos pos) {
        var tag = new net.minecraft.nbt.CompoundTag();
        if (level.getBlockEntity(pos) instanceof LogisticsInterfaceEntity port) {
            tag.putBoolean("Blacklist", port.blacklist);
            var templates = new net.minecraft.nbt.ListTag();
            for (int i = 0; i < LogisticsMenu.PORT_SLOTS; i++) {
                var item = port.settings.getItem(i);
                if (item.isEmpty()) continue;
                var row = new net.minecraft.nbt.CompoundTag();
                row.putInt("Slot", i);
                row.put("Sample", item.copyWithCount(1).save(level.registryAccess()));
                templates.add(row);
            }
            tag.put("Filters", templates);
        }
        return tag;
    }

    /** Filter samples are virtual. Only the two physical plugin slots incur an installation cost. */
    public static java.util.Map<net.minecraft.world.item.Item,Integer> portSettings(ServerLevel level, BlockPos pos,
                                                                     net.minecraft.nbt.CompoundTag tag, boolean install) {
        var cost = new java.util.HashMap<net.minecraft.world.item.Item,Integer>();
        var port = install && level.getBlockEntity(pos) instanceof LogisticsInterfaceEntity p ? p : null;
        var slots = new HashSet<Integer>();
        for (var entry : tag.getList("Filters", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            var row = (net.minecraft.nbt.CompoundTag)entry;
            int index = row.getInt("Slot");
            if (index < 0 || index >= LogisticsMenu.PORT_SLOTS || !slots.add(index)) continue;
            var sample = ItemStack.parseOptional(level.registryAccess(), row.getCompound("Sample"));
            if (sample.isEmpty()) continue;
            if (index < LogisticsMenu.FIRST_RULE) {
                if (!LogisticsMenu.validPlugin(index, sample)) continue;
                sample = sample.getItem().getDefaultInstance();
                cost.merge(sample.getItem(), 1, Integer::sum);
            }
            if (port != null) port.settings.setItem(index, sample.copyWithCount(1));
        }
        if (port != null) { port.blacklist = tag.getBoolean("Blacklist"); port.setChanged(); }
        return cost;
    }

    public static BlockState interfaceState(Direction facing, boolean extracting) {
        return LogisticsContent.INTERFACE.get().defaultBlockState().setValue(LogisticsInterfaceBlock.FACING, facing)
                .setValue(LogisticsInterfaceBlock.EXTRACTING, extracting);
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
