package com.example.yuanxian.forging;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;

/** Set metal provides the repair ingredient and progression values for a vanilla tier. */
public record ForgedMaterialTier(Tiers vanilla, float getSpeed, int getUses, ResourceLocation ingot) implements Tier {
    public ForgedMaterialTier {
        if (!Float.isFinite(getSpeed) || getSpeed <= 1 || getUses < 1) {
            throw new IllegalArgumentException("Invalid forged material tier: " + ingot);
        }
    }

    @Override public float getAttackDamageBonus() { return vanilla.getAttackDamageBonus(); }
    @Override public TagKey<Block> getIncorrectBlocksForDrops() {
        var grade = MaterialGrades.forIngot(ingot.toString());
        return grade == null ? vanilla.getIncorrectBlocksForDrops() : grade.incorrect();
    }
    @Override public int getEnchantmentValue() { return vanilla.getEnchantmentValue(); }
    @Override public Ingredient getRepairIngredient() {
        return Ingredient.of(BuiltInRegistries.ITEM.getOptional(ingot).orElseThrow());
    }
}
