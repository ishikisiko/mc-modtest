package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.equipment.EquipmentArmorItem;
import com.example.yuanxian.equipment.immortal.ImmortalArmorItem;
import com.example.yuanxian.industry.IndustryRules;
import com.example.yuanxian.item.CombatWeaponItem;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.stats.runtime.ModStatsAttributes;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;

/** 品质跟随器物，按当前材料求值。只在读取属性时应用，不把结果写进物品。 */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class EquipmentQuality {
    private static final ResourceLocation FOUNDRY_ATTACK = ResourceLocation.fromNamespaceAndPath("yuanxian", "foundry_attack");

    private EquipmentQuality() {}

    static float bonus(ItemStack stack, boolean armor) {
        var mark = stack.get(ModDataComponents.FORGE_MARK.get());
        if (mark == null || mark.quality() == 1) return 0;
        var rules = ForgingRules.get();
        var recipe = rules.forOutput(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        if (recipe.isEmpty()) return 0;
        var grade = MaterialGrades.current(stack);
        String realm = grade == null ? recipe.get().qualityTier() : IndustryRules.config().classes().get(grade.realm());
        var step = rules.qualityStep(realm);
        return (mark.quality() - 1) * (armor ? step.bodyDefense() : step.attackAndMining());
    }

    /** 锻造相关的写入从组件或物品原始值开始，不能保存属性查询事件临时加上的数值。 */
    static ItemAttributeModifiers storedAttributes(ItemStack stack) {
        var stored = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        return stored.modifiers().isEmpty() ? stack.getItem().getDefaultAttributeModifiers(stack) : stored;
    }

    @SubscribeEvent
    public static void attributes(ItemAttributeModifierEvent event) {
        var stack = event.getItemStack();
        var item = stack.getItem();
        if (item instanceof ImmortalArmorItem || item instanceof EquipmentArmorItem) {
            var type = ((ArmorItem) item).getType();
            double defense = bonus(stack, true);
            if (item instanceof ImmortalArmorItem) {
                // 已经锻造的护甲可能存着旧的部位分配，沿用原修饰 ID 覆盖。
                var base = (ImmortalArmorItem) WeaponUpgrade.base(stack).getItem();
                defense += base.definition().stats().bodyDefense();
            } else if (defense == 0) return;
            var id = ResourceLocation.fromNamespaceAndPath("yuanxian", "armor." + type.getName());
            event.replaceModifier(ModStatsAttributes.BODY_DEFENSE,
                    new AttributeModifier(id, defense, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.bySlot(type.getSlot()));
        } else if (item instanceof CombatWeaponItem) {
            double bonus = bonus(stack, false);
            if (bonus > 0) weapon(event, bonus);
        }
    }

    private static void weapon(ItemAttributeModifierEvent event, double bonus) {
        var stack = event.getItemStack();
        var base = event.getDefaultModifiers().modifiers().stream()
                .filter(e -> e.attribute().equals(Attributes.ATTACK_DAMAGE) && e.modifier().id().equals(Item.BASE_ATTACK_DAMAGE_ID))
                .findFirst();
        if (base.isEmpty()) return;
        double attack = base.get().modifier().amount() + bonus;
        event.replaceModifier(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID,
                attack, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        double extra = FoundryEquipment.attackAdjustment(1 + attack, event.getModifiers(),
                FoundryEquipment.benefits(stack), FoundryEquipment.handle(stack));
        if (Math.abs(extra) < 1e-7) {
            event.removeModifier(Attributes.ATTACK_DAMAGE, FOUNDRY_ATTACK);
        } else {
            event.replaceModifier(Attributes.ATTACK_DAMAGE, new AttributeModifier(FOUNDRY_ATTACK,
                    extra, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        }
    }
}
