package com.example.yuanxian.forging;

import com.example.yuanxian.cultivation.CultivationAttachments;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.crafting.CraftingAptitudes;
import com.example.yuanxian.cultivation.crafting.CraftingRules;
import com.example.yuanxian.item.ModDataComponents;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Plans one finished item's infusion without changing the input or paying its costs. */
public final class EquipmentInfusion {
    private EquipmentInfusion() { }

    public record Preparation(int reason, ItemStack result, Map<String,Integer> costs) {
        public Preparation { costs=Map.copyOf(costs); }
        public boolean valid() { return reason==0; }
    }

    public static int qualityCap(ServerPlayer player) {
        var aptitude=player.getData(CultivationAttachments.CRAFTING.get());
        return aptitude.initialized()&&CultivationService.getProfile(player).awakened()
                ?aptitude.qualityCap(CraftingAptitudes.Profession.FORGING,CraftingRules.get()):0;
    }

    public static Preparation prepare(ItemStack input, String trait, int cap) {
        var craft=WorkshopEquipment.craft(input);
        if(input.getCount()!=1||craft.isEmpty()||ForgedEquipment.infused(input)
                || !WeaponUpgrade.recast(input) && com.example.yuanxian.forging.array.DingCrafting.requiresDing(craft.get().recipe()))return rejected(2);
        if(cap<1||cap>4)return rejected(7);
        var completed=input.get(ModDataComponents.FORGE_MARK.get());
        if(completed==null)return rejected(20);
        var recipe=ForgingRules.get().recipe(craft.get().recipe()).orElseThrow();
        if(trait==null||!recipe.traits().contains(trait))return rejected(11);

        var result=input.copyWithCount(1);
        ForgedEquipment.apply(result,new ForgeMark(trait,completed.quality()));
        if(result.has(ModDataComponents.TEMPER.get()) || WeaponUpgrade.recast(result))WorkshopEquipment.refresh(result);
        return new Preparation(0,result,costs(input,recipe,trait));
    }

    static Map<String, Integer> costs(ItemStack stack, ForgingRules.Recipe recipe, String trait) {
        var costs = WorkshopRules.get().infusionCosts(recipe,trait);
        var metal = WeaponUpgrade.recastMetal(stack);
        if (metal != null) {
            costs = new java.util.TreeMap<>(costs);
            costs.computeIfPresent(recipe.infusionMaterial(), (key, count) -> count == 1 ? null : count - 1);
            costs.merge(metal.output().toString(), 1, Integer::sum);
        }
        return costs;
    }

    private static Preparation rejected(int reason) {
        return new Preparation(reason,ItemStack.EMPTY,Map.of());
    }
}
