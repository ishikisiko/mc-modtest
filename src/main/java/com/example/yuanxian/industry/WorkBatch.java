package com.example.yuanxian.industry;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** The roll is frozen once. The last production tick changes the escrow from inputs to outputs. */
final class WorkBatch {
    final long serial;
    final IndustrialRecipe step;
    final boolean finishedProduct;
    final int duration, watts;
    final List<ItemStack> output;
    private List<ItemStack> inputs;
    private int elapsed;

    WorkBatch(long serial, IndustrialRecipe step, boolean finishedProduct, int duration, int watts,
              List<ItemStack> inputs, List<ItemStack> output) {
        this.serial = serial;
        this.step = step;
        this.finishedProduct = finishedProduct;
        this.duration = duration;
        this.watts = watts;
        this.inputs = inputs;
        this.output = output;
    }

    int progress() { return elapsed * 100 / duration; }
    boolean ready() { return elapsed == duration; }
    boolean runSecond() {
        if (ready()) return false;
        if (++elapsed < duration) return false;
        inputs = List.of();
        return true;
    }

    CompoundTag save(HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        tag.putLong("Lot", serial);
        tag.putString("Step", step.id());
        tag.putBoolean("Final", finishedProduct);
        tag.putInt("Elapsed", elapsed);
        tag.putInt("Seconds", duration);
        tag.putInt("Watts", watts);
        tag.put("Inputs", saveItems(inputs, lookup));
        tag.put("Products", saveItems(output, lookup));
        return tag;
    }

    static WorkBatch load(CompoundTag tag, HolderLookup.Provider lookup) {
        var step = IndustryRules.recipe(tag.getString("Step"));
        if (step == null) return null;
        int duration = Math.clamp(tag.getInt("Seconds"), 1, step.seconds());
        var batch = new WorkBatch(tag.getLong("Lot"), step, tag.getBoolean("Final"), duration,
                Math.clamp(tag.getInt("Watts"), 0, step.watts()), readItems(tag, "Inputs", lookup),
                readItems(tag, "Products", lookup));
        batch.elapsed = Math.clamp(tag.getInt("Elapsed"), 0, duration);
        return batch;
    }

    static ListTag saveItems(List<ItemStack> items, HolderLookup.Provider lookup) {
        var result = new ListTag();
        for (var item : items) if (!item.isEmpty()) result.add(item.save(lookup));
        return result;
    }

    static List<ItemStack> readItems(CompoundTag tag, String name, HolderLookup.Provider lookup) {
        var list = new ArrayList<ItemStack>();
        for (var row : tag.getList(name, Tag.TAG_COMPOUND)) {
            var item = ItemStack.parseOptional(lookup, (CompoundTag) row);
            if (!item.isEmpty()) list.add(item);
        }
        return List.copyOf(list);
    }
}
