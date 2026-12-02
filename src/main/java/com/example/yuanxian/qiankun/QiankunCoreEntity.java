package com.example.yuanxian.qiankun;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

public final class QiankunCoreEntity extends BlockEntity {
    private final net.minecraft.world.SimpleContainer storage = new net.minecraft.world.SimpleContainer(54) {
        @Override public void setChanged() { super.setChanged(); QiankunCoreEntity.this.setChanged(); }
        @Override public boolean stillValid(net.minecraft.world.entity.player.Player player) {
            return available() && net.minecraft.world.Container.stillValidBlockEntity(QiankunCoreEntity.this, player);
        }
    };
    private UUID identity = UUID.randomUUID();

    QiankunCoreEntity(BlockPos pos, BlockState state) {
        super(QiankunContent.ENTITY.get(), pos, state);
    }

    public UUID identity() { return identity; }
    public net.minecraft.world.SimpleContainer storage() { return storage; }
    public boolean available() { return !isRemoved() && getBlockState().getValue(QiankunCoreBlock.FORMED); }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putUUID("identity", identity);
        net.minecraft.world.ContainerHelper.saveAllItems(tag, storage.getItems(), registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.hasUUID("identity")) identity = tag.getUUID("identity");
        storage.getItems().clear();
        net.minecraft.world.ContainerHelper.loadAllItems(tag, storage.getItems(), registries);
    }
}
