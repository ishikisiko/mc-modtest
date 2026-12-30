package com.example.yuanxian.equipment.immortal;

import com.example.yuanxian.stats.runtime.ModStatsAttributes;
import com.example.yuanxian.forging.MaterialGrades;
import com.example.yuanxian.forging.ForgingQualityDisplay;
import com.google.common.base.Suppliers;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/** 原版护甲负责穿戴、附魔、修复和耐久；逐部位属性与套装说明同源。 */
public final class ImmortalArmorItem extends ArmorItem {
    private final ImmortalEquipmentCatalogue.ArmorDefinition definition;
    private final ArmorSetRules.Kind set;
    private final Supplier<ItemAttributeModifiers> modifiers = Suppliers.memoize(this::createModifiers);

    public ImmortalArmorItem(Properties properties, ImmortalEquipmentCatalogue.ArmorDefinition definition,
                             Holder<ArmorMaterial> material) {
        super(material, definition.type(),
                properties.durability(MaterialGrades.piece(definition.id().getPath()).grade().wear(definition.type().getName())));
        this.definition = definition;
        this.set = ArmorSetRules.Kind.fromId(definition.setId());
    }

    public ImmortalEquipmentCatalogue.ArmorDefinition definition() { return definition; }
    public ArmorSetRules.Kind set() { return set; }

    @Override
    public float getToughness() { return definition.stats().toughness(); }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() { return modifiers.get(); }

    private ItemAttributeModifiers createModifiers() {
        var slot = EquipmentSlotGroup.bySlot(definition.type().getSlot());
        String path = "armor." + definition.type().getName();
        return super.getDefaultAttributeModifiers()
                .withModifierAdded(Attributes.ARMOR_TOUGHNESS, new AttributeModifier(
                        ResourceLocation.withDefaultNamespace(path), getToughness(), AttributeModifier.Operation.ADD_VALUE), slot)
                .withModifierAdded(ModStatsAttributes.BODY_DEFENSE, new AttributeModifier(
                        ResourceLocation.fromNamespaceAndPath("yuanxian", path), definition.stats().bodyDefense(),
                        AttributeModifier.Operation.ADD_VALUE), slot);
    }

    @Override
    public Component getName(ItemStack stack) {
        return ForgingQualityDisplay.coloredName(super.getName(stack), stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        ForgingQualityDisplay.armorTooltip(stack, lines);
        MaterialGrades.tooltip(stack, lines);
        var rules = ArmorSetRules.get(set);
        lines.add(Component.literal(rules.name() + " · " + ArmorSetEquipment.realmName(rules.level())).withStyle(ChatFormatting.GOLD));
        lines.add(Component.literal("两件 " + rules.twoDescription()).withStyle(ChatFormatting.GREEN));
        var details = rules.fourDescription();
        lines.add(Component.literal("四件 " + details.getFirst()).withStyle(ChatFormatting.AQUA));
        for (int i = 1; i < details.size(); i++) lines.add(Component.literal(details.get(i)).withStyle(ChatFormatting.GRAY));
        String terms = "冷却 " + rules.seconds("cooldown") + " 秒";
        if (rules.active()) terms += " · 耗灵 " + rules.percent("qi_cost") + " · 在 H 功法页绑定";
        lines.add(Component.literal(terms).withStyle(ChatFormatting.GRAY));
    }

    @Override
    public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot,
                                            ArmorMaterial.Layer layer, boolean innerModel) {
        return definition.texture();
    }
}
