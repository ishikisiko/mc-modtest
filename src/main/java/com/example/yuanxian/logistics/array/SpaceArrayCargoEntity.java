package com.example.yuanxian.logistics.array;

import com.example.yuanxian.logistics.LogisticsContent;
import com.example.yuanxian.logistics.LogisticsFilter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

final class SpaceArrayCargoEntity extends BlockEntity {
    static final int BOTH = 0, INPUT = 1, OUTPUT = 2;
    static final int RULES = 9, SETTINGS = RULES + 1;
    final SimpleContainer settings = new SimpleContainer(SETTINGS) {
        @Override public void setChanged() { SpaceArrayCargoEntity.this.setChanged(); }
    };
    private int mode = BOTH;
    private boolean blacklist;

    SpaceArrayCargoEntity(BlockPos pos, BlockState state) {
        super(SpaceArrayContent.CARGO.get(), pos, state);
    }

    int mode() { return mode; }
    boolean blacklist() { return blacklist; }
    boolean filtered() { return LogisticsContent.isFilterPlugin(settings.getItem(0)); }

    void mode(int value) {
        if (value < BOTH || value > OUTPUT || mode == value) return;
        mode = value;
        setChanged();
    }

    void blacklist(boolean value) {
        if (blacklist == value) return;
        blacklist = value;
        setChanged();
    }

    boolean accepts(ItemStack stack) {
        if (!filtered()) return true;
        for (int i = 1; i < SETTINGS; i++) {
            if (LogisticsFilter.matches(settings.getItem(i), stack)) return !blacklist;
        }
        return blacklist;
    }

    void dropPlugin() {
        if (level == null) return;
        ItemStack stack = settings.removeItemNoUpdate(0);
        if (!stack.isEmpty())
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int storedMode = tag.getInt("Mode");
        mode = storedMode >= BOTH && storedMode <= OUTPUT ? storedMode : BOTH;
        blacklist = tag.getBoolean("Blacklist");
        settings.setItem(0, ItemStack.parseOptional(registries, tag.getCompound("Filter")));
        var rules = tag.getCompound("Rules");
        for (int slot = 1; slot < SETTINGS; slot++) {
            settings.setItem(slot, ItemStack.parseOptional(registries, rules.getCompound(Integer.toString(slot))));
        }
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Mode", mode);
        tag.putBoolean("Blacklist", blacklist);
        var plugin = settings.getItem(0);
        if (!plugin.isEmpty()) tag.put("Filter", plugin.save(registries));
        var rules = new CompoundTag();
        for (int slot = 1; slot < SETTINGS; slot++) {
            var rule = settings.getItem(slot);
            if (!rule.isEmpty()) rules.put(Integer.toString(slot), rule.save(registries));
        }
        tag.put("Rules", rules);
    }
}
