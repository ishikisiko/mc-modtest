package com.example.yuanxian.industry;

import com.example.yuanxian.alchemy.AlchemyBatch;
import com.example.yuanxian.alchemy.AlchemyKnowledge;
import com.example.yuanxian.alchemy.AlchemyOutputs;
import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.crafting.CraftingTalents;
import com.example.yuanxian.forging.array.DingCrafting;
import com.example.yuanxian.talisman.TalismanContent;
import com.example.yuanxian.talisman.TalismanForm;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

final class IndustryOutputs {
    private IndustryOutputs() {}

    static boolean known(ServerPlayer actor, IndustrialRecipe recipe) {
        if (IndustryRules.realm(actor) < recipe.realm()) return false;
        if (recipe.equipment()) return IndustryRules.equipment(recipe).known(actor);
        if (recipe.station().equals("alchemy")) {
            var apt = CultivationService.craftingAptitudes(actor);
            var rule = AlchemyRules.get().recipe("huiling").orElseThrow();
            return apt.initialized() && CultivationService.getProfile(actor).awakened()
                    && AlchemyKnowledge.knows(actor, "huiling")
                    && rule.allowsSingle() && rule.eligible(apt.alchemy());
        }
        if (recipe.station().equals("talisman")) {
            return CultivationService.craftingAptitudes(actor).talismanInitialized()
                    && CultivationService.getProfile(actor).spiritualRoot().isPresent()
                    && TalismanContent.VARIANTS.get(spell(recipe)).allows(actor);
        }
        return true;
    }

    private static int spell(IndustrialRecipe recipe) {
        return (recipe.product().equals(IndustryRules.LIGHTNING) ? TalismanForm.LIGHTNING : TalismanForm.WARD).ordinal();
    }

    static List<ItemStack> result(IndustrialRecipe recipe, ServerPlayer actor, int quality) {
        if (recipe.equipment()) return List.of(DingCrafting.complete(IndustryRules.equipment(recipe).craft(), quality));
        if (recipe.station().equals("alchemy")) {
            var rule = AlchemyRules.get().recipe("huiling").orElseThrow();
            var batch = AlchemyBatch.create(actor.getUUID(), rule, CultivationService.craftingAptitudes(actor).alchemy(),
                    CraftingTalents.modifier(actor), actor.getRandom()::nextGaussian);
            return AlchemyOutputs.of(rule, batch);
        }
        if (recipe.station().equals("talisman")) return List.of(TalismanContent.result(spell(recipe), 1));
        return recipe.outputs().entrySet().stream().map(e -> IndustryRules.stack(e.getKey(), e.getValue())).toList();
    }
}
