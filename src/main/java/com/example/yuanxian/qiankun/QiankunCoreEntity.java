package com.example.yuanxian.qiankun;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

public final class QiankunCoreEntity extends BlockEntity {
    private UUID identity = UUID.randomUUID();

    QiankunCoreEntity(BlockPos pos, BlockState state) {
        super(QiankunContent.ENTITY.get(), pos, state);
    }

    public UUID identity() { return identity; }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putUUID("identity", identity);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.hasUUID("identity")) identity = tag.getUUID("identity");
    }
}
