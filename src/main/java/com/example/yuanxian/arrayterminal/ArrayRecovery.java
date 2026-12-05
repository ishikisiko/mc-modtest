package com.example.yuanxian.arrayterminal;

import com.example.yuanxian.alchemy.array.AlchemyArrayBlockEntity;
import com.example.yuanxian.forging.array.ForgingArrayBlockEntity;
import com.example.yuanxian.machine.ChamberEntity;
import com.example.yuanxian.talisman.array.TalismanArrayEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Recovery contents are copied before editing. Only committed changes can release the copies. */
public final class ArrayRecovery {
    private static final ThreadLocal<BlockPos> STAGED_REMOVAL = new ThreadLocal<>();

    private ArrayRecovery() {}

    public static boolean staged(Level level, BlockPos pos) {
        return !level.isClientSide && pos.equals(STAGED_REMOVAL.get());
    }

    static boolean set(ServerLevel level, BlockPos pos, net.minecraft.world.level.block.state.BlockState next, int update) {
        STAGED_REMOVAL.set(pos);
        try { return level.setBlock(pos, next, update); }
        finally { STAGED_REMOVAL.remove(); }
    }

    static List<ItemStack> contents(ServerLevel level, BlockPos pos) {
        var drops = new ArrayList<ItemStack>();
        var state = level.getBlockState(pos);
        var component = state.getBlock().asItem().getDefaultInstance();
        if (!component.isEmpty()) drops.add(component);
        switch (level.getBlockEntity(pos)) {
            case ChamberEntity chamber -> drops.addAll(chamber.recoveryContents());
            case AlchemyArrayBlockEntity alchemy -> copy(alchemy.dropSnapshot(), drops);
            case ForgingArrayBlockEntity forging -> copy(forging.dropSnapshot(), drops);
            case TalismanArrayEntity talisman -> drops.addAll(talisman.recoveryContents());
            case null, default -> {}
        }
        return List.copyOf(drops);
    }

    private static void copy(Container contents, List<ItemStack> drops) {
        for (int i = 0; i < contents.getContainerSize(); i++) {
            var stack = contents.getItem(i);
            if (!stack.isEmpty()) drops.add(stack.copy());
        }
    }
}
