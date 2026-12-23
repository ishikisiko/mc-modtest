package com.example.yuanxian.industry;

import net.minecraft.nbt.CompoundTag;

/** A quota counts items still to start. A stock order latches until its high-water mark. */
final class ProductionOrder {
    final IndustrialRecipe step;
    final int target, low;
    int remaining;
    boolean filling;

    ProductionOrder(IndustrialRecipe step, int target, int low) {
        this.step = step;
        this.target = target;
        this.low = low;
        remaining = target;
    }

    int required(int present) {
        if (low == 0) return remaining;
        if (present < low) filling = true;
        if (present >= target) filling = false;
        return filling ? target - present : 0;
    }
    void started() { if (low == 0) remaining = Math.max(0, remaining - step.count()); }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putString("Recipe", step.id());
        tag.putInt("Target", target);
        tag.putInt("Minimum", low);
        tag.putInt("Remaining", remaining);
        tag.putBoolean("Filling", filling);
        return tag;
    }

    static ProductionOrder load(CompoundTag tag) {
        var step = IndustryRules.recipe(tag.getString("Recipe"));
        if (step == null) return null;
        int target = Math.clamp(tag.getInt("Target"), 1, 999);
        var order = new ProductionOrder(step, target, Math.clamp(tag.getInt("Minimum"), 0, target));
        order.remaining = Math.clamp(tag.getInt("Remaining"), 0, target);
        order.filling = tag.getBoolean("Filling");
        return order;
    }
}
