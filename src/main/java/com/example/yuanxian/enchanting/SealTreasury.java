package com.example.yuanxian.enchanting;

import com.example.yuanxian.qiankun.QiankunCoreEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Item-bound routing to the same storage and access rules used by a formed array. */
public final class SealTreasury {
    private static final String KEY = "YuanxianSealTreasury";

    private SealTreasury() {}

    public static void bind(ServerPlayer player, ItemStack tool, QiankunCoreEntity core) {
        var level = player.serverLevel();
        var pos = core.getBlockPos();
        if (!core.available() || !level.mayInteract(player, pos)) return;
        RuneStorage.update(tool, tag -> {
            CompoundTag binding = new CompoundTag();
            binding.putLong("pos", pos.asLong());
            binding.putString("dimension", level.dimension().location().toString());
            binding.putUUID("core", core.identity());
            tag.put(KEY, binding);
        });
        player.getInventory().setChanged();
        player.displayClientMessage(Component.translatable("enchantment.yuanxian.guiku.bound",
                pos.getX(), pos.getY(), pos.getZ()), true);
    }

    public static QiankunCoreEntity destination(ServerPlayer player, BlockPos origin, ItemStack tool) {
        int range = SealRune.GUIKU.integer(tool);
        if (range == 0) return null;
        var binding = RuneStorage.read(tool).getCompound(KEY);
        var level = player.serverLevel();
        if (!binding.hasUUID("core") || !binding.getString("dimension").equals(level.dimension().location().toString())) return null;
        BlockPos pos = BlockPos.of(binding.getLong("pos"));
        if (origin.distSqr(pos) > (double) range * range || !level.hasChunkAt(pos) || !level.mayInteract(player, pos)) return null;
        return level.getBlockEntity(pos) instanceof QiankunCoreEntity core && core.available()
                && core.identity().equals(binding.getUUID("core")) ? core : null;
    }

    public static ItemStack insert(QiankunCoreEntity core, ItemStack stack) {
        return core == null || stack.isEmpty() ? stack : core.storage().addItem(stack);
    }
}
