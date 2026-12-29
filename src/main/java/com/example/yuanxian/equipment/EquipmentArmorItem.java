package com.example.yuanxian.equipment;

import com.example.yuanxian.forging.ForgedEquipment;
import com.example.yuanxian.forging.ForgingQualityDisplay;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;

/** Iron-tier armor with authored visuals and shared forging durability. No extra damage reduction hook. */
public final class EquipmentArmorItem extends ArmorItem {
    private final EquipmentCatalogue.Entry definition;

    public EquipmentArmorItem(Properties properties, EquipmentCatalogue.Entry definition) {
        super(ArmorMaterials.IRON, definition.type(),
                properties.durability(definition.type().getDurability(definition.durabilityMultiplier())));
        this.definition = definition;
    }

    @Override public boolean isValidRepairItem(ItemStack stack, ItemStack ingredient) {
        return ForgedEquipment.acceptsRepairMaterial(stack, ingredient, super::isValidRepairItem);
    }

    @Override public net.minecraft.network.chat.Component getName(ItemStack stack) {
        return ForgingQualityDisplay.coloredName(super.getName(stack), stack);
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context,
            java.util.List<net.minecraft.network.chat.Component> lines, net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack,context,lines,flag);
        ForgingQualityDisplay.armorTooltip(stack, lines);
        com.example.yuanxian.forging.WorkshopEquipment.tooltip(stack,lines);
    }

    public EquipmentCatalogue.Entry definition() { return definition; }

    @Override
    public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot,
                                             ArmorMaterial.Layer layer, boolean innerModel) {
        return definition.texture();
    }
}
