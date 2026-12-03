package com.example.yuanxian.forging;

import com.example.yuanxian.enchanting.SealRune;
import com.example.yuanxian.item.ModDataComponents;
import net.minecraft.world.item.ItemStack;
import java.util.Map;

/** Existing forming/training rules shared by the physical contact and its readback. */
public final class WorkshopStriking {
    private WorkshopStriking() {}
    public static boolean direction(ItemStack input, int direction) {
        var craft = WorkshopEquipment.craft(input);
        if (craft.isEmpty() || !craft.get().training(direction)) return false;
        var recipe = ForgingRules.get().recipe(craft.get().recipe()).orElseThrow();
        return direction != 3 || recipe.traits().contains("channeling") && ForgedEquipment.infused(input);
    }
    public static int reason(ItemStack input, ItemStack output, int heat, int direction) {
        if (!output.isEmpty()) return 1;
        if (input.getCount() != 1) return 9;
        var rules = WorkshopRules.get();
        if (WorkshopItems.valid(input)) {
            var piece = input.get(ModDataComponents.WORKPIECE.get());
            if (piece.stage() > 1 || piece.points() >= rules.formingPoints(piece.recipe())) return 2;
        } else {
            var craft = WorkshopEquipment.craft(input);
            if (craft.isEmpty()) return 9;
            if (!direction(input, direction)) return 11;
            var record = WorkshopEquipment.record(input);
            if (record.strikes() >= craft.get().max_strikes()) return 6;
            if (rules.available(record, craft.get()) == 0) return 5;
        }
        return heat >= FoundryRules.get().heat().minimum() ? 0 : 3;
    }
    public static Map<String, Integer> costs(ItemStack input) {
        return WorkshopItems.valid(input) ? Map.of() : WorkshopRules.get().training_cost();
    }
    public record Strike(ItemStack stack,int points){}
    public static Strike result(ItemStack input,int direction,FoundryRules.Hammer hammer,int skill,int heat) {
        return result(input,direction,hammer,skill,heat,ItemStack.EMPTY);
    }
    public static Strike result(ItemStack input,int direction,FoundryRules.Hammer hammer,int skill,int heat,ItemStack hammerStack) {
        if (WorkshopItems.valid(input)) {
            var before=input.get(ModDataComponents.WORKPIECE.get());
            var contribution=FormingMath.contribution(WorkshopRules.get().formingPoints(before.recipe())-before.points(),
                    hammer,skill,heat,FoundryRules.get(),SealRune.KUAICHENG.fraction(hammerStack),SealRune.JINGDUAN.fraction(hammerStack));
            if(contribution.points()<1)throw new IllegalArgumentException("Cold or completed workpiece");
            var piece=before.work(contribution.points(),WorkshopRules.get());
            var result=WorkshopItems.advance(input,piece);
            result.set(ModDataComponents.FORGE_CRAFT.get(),FoundryEquipment.record(input).work(contribution.points(),contribution.quality()));
            return new Strike(result,contribution.points());
        }
        var craft = WorkshopEquipment.craft(input).orElseThrow();
        if (!direction(input, direction)) throw new IllegalArgumentException("Invalid training direction");
        var result = input.copy();
        result.set(ModDataComponents.TEMPER.get(), WorkshopEquipment.record(input).strike(direction, craft, WorkshopRules.get()));
        WorkshopEquipment.refresh(result);
        return new Strike(result,0);
    }
}
