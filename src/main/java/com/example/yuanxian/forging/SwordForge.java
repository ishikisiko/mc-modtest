package com.example.yuanxian.forging;

import com.example.yuanxian.entity.flight.FlyingSwordRules;
import com.example.yuanxian.entity.flight.SwordRefinement;
import com.example.yuanxian.entity.flight.SwordRefinement.Line;
import com.example.yuanxian.entity.flight.SwordTier;
import com.example.yuanxian.forging.array.ForgingArrayRules.Tier;
import com.example.yuanxian.item.ModDataComponents;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

/** 飞剑的升档、祭炼和洗炼。升档换成后一把剑，品质、附魔和祭炼原样带走。 */
public final class SwordForge {
    private SwordForge() { }

    /** 已是最高一档时为 null。 */
    public static SwordTier next(ItemStack sword) {
        var tier = SwordTier.of(sword);
        return tier == null ? null : tier.next();
    }

    public static Map<String, Integer> upgradeCosts(SwordTier next) {
        return Map.of(next.rules().ingot(), next.rules().ingots());
    }

    /** 与同境界的金属锭用同一档鼎。 */
    public static Tier station(SwordTier next) {
        return IngotRecipes.all().stream()
                .filter(recipe -> recipe.operation() == IngotRecipes.Operation.MELT
                        && recipe.realm().filter(next.realm()::equals).isPresent())
                .map(IngotRecipes.Recipe::minimumTier).findFirst().orElse(Tier.NONE);
    }

    static ItemStack upgrade(ItemStack sword) { return sword.transmuteCopy(next(sword).item(), 1); }

    public static boolean canRefine(ItemStack sword, Line line) {
        var levels = SwordRefinement.of(sword);
        return SwordTier.of(sword) != null && levels.total() < SwordRefinement.slots(sword)
                && levels.level(line) < FlyingSwordRules.get().refining().maxLevel();
    }

    static ItemStack refine(ItemStack sword, Line line) {
        var result = sword.copy();
        result.set(ModDataComponents.SWORD_REFINEMENT.get(), SwordRefinement.of(sword).raise(line));
        return result;
    }

    /** 退回全部祭炼格，材料不退。没祭炼过的剑返回空。 */
    public static ItemStack wash(ItemStack sword) {
        if (sword.getCount() != 1 || SwordTier.of(sword) == null || SwordRefinement.of(sword).total() == 0) return ItemStack.EMPTY;
        var result = sword.copy();
        result.remove(ModDataComponents.SWORD_REFINEMENT.get());
        return result;
    }
}
