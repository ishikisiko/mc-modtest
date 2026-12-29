package com.example.yuanxian.forging;

import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.item.QualityDisplay;
import com.example.yuanxian.player.StarterGear;
import com.example.yuanxian.sim.runtime.commerce.CommerceInventory;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ForgingCompletionTest {
    @BeforeAll static void bootstrap(){EquipmentInfusionTest.bootstrap();}
    private Workpiece piece(String recipe,int treatment){return new Workpiece(recipe,WorkshopItems.lastStage(recipe),WorkshopRules.get().formingPoints(recipe),treatment);}

    @Test void completedSwordToolAndArmorAlreadyHaveEveryQualityWithoutAnAffinity(){
        for(String recipe:List.of("qingfeng_sword","forged_pickaxe","xuantie_chestplate"))for(int q=1;q<=4;q++){
            var result=WorkshopEquipment.complete(piece(recipe,2),q);
            assertEquals(ForgeMark.uninfused(q),result.get(ModDataComponents.FORGE_MARK.get()));
            assertFalse(ForgedEquipment.infused(result));
            assertEquals(q,ForgingQualityDisplay.quality(result));assertEquals(q,QualityDisplay.quality(result));
            assertEquals(2,WorkshopEquipment.record(result).treatment());
            assertFalse(WorkshopStriking.direction(result,3));
            assertEquals(100,ForgedEquipment.qiCost(result,100));
        }
    }
    @Test void starterGearIsFullDurabilityLowerGradeAndKeepsItsOrderExclusionOnDisk(){
        var kit = StarterGear.create();
        assertEquals(List.of("forged_pickaxe", "forged_axe", "forged_shovel", "forged_hoe",
                "xuantie_sword", "xuantie_spear", "xuantie_helmet", "xuantie_chestplate",
                "xuantie_leggings", "xuantie_boots"), kit.stream()
                .map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()).toList());
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        for (var stack : kit) {
            assertEquals(1, stack.getCount());
            assertFalse(stack.isDamaged());
            assertTrue(WorkshopEquipment.craft(stack).isPresent());
            assertEquals(ForgeMark.uninfused(1), stack.get(ModDataComponents.FORGE_MARK.get()));
            var restored = ItemStack.parse(registries, stack.save(registries)).orElseThrow();
            assertTrue(StarterGear.isIssued(restored));
            assertEquals(0, CommerceInventory.orderGrade(restored, "chestplate"));
            var forged = new ItemStack(stack.getItem());
            ForgingCompletion.stamp(forged, 1);
            assertEquals(1, CommerceInventory.orderGrade(forged, "chestplate"));
        }
    }

    @Test void unfinishedStagesAndInvalidQualityCannotComplete(){
        for(int stage=0;stage<2;stage++){
            var piece=new Workpiece("qingfeng_sword",stage,0,0);
            assertThrows(IllegalArgumentException.class,()->WorkshopEquipment.complete(piece,4));
        }
        for(int q:new int[]{-1,0,5})assertThrows(IllegalArgumentException.class,()->WorkshopEquipment.complete(piece("qingfeng_sword",0),q));
    }
    @Test void infusionOperatorCannotUpgradeOrDowngradeTheCraftedQuality(){
        for(int crafted=1;crafted<=4;crafted++)for(int operator=1;operator<=4;operator++){
            var item=WorkshopEquipment.complete(piece("qingfeng_sword",1),crafted);var original=item.copy();
            var infused=EquipmentInfusion.prepare(item,"channeling",operator);
            assertTrue(infused.valid());assertEquals(new ForgeMark("channeling",crafted),infused.result().get(ModDataComponents.FORGE_MARK.get()));
            assertTrue(ItemStack.matches(original,item));
            assertFalse(EquipmentInfusion.prepare(infused.result(),"tough",operator).valid());
        }
    }
    @Test void rawCommandItemsCannotHaveQualityAssignedByInfusion(){
        var raw=WorkshopEquipment.complete(piece("qingfeng_sword",0),1);raw.remove(ModDataComponents.FORGE_MARK.get());
        var result=EquipmentInfusion.prepare(raw,"sharp",4);
        assertFalse(result.valid());assertEquals(20,result.reason());assertTrue(result.result().isEmpty());assertTrue(result.costs().isEmpty());
        assertFalse(raw.has(ModDataComponents.FORGE_MARK.get()));
    }
    @Test void recipeCompletionStampIsIdempotentAndLeavesOtherItemsAlone(){
        var raw=WorkshopEquipment.complete(piece("forged_pickaxe",0),1);raw.remove(ModDataComponents.FORGE_MARK.get());
        raw.set(DataComponents.CUSTOM_NAME,Component.literal("成器留名"));
        ForgingCompletion.stamp(raw,2);var before=raw.copy();ForgingCompletion.stamp(raw,4);
        assertTrue(ItemStack.matches(before,raw));assertEquals(ForgeMark.uninfused(2),raw.get(ModDataComponents.FORGE_MARK.get()));
        var vanilla=new ItemStack(Items.IRON_PICKAXE);ForgingCompletion.stamp(vanilla,4);assertFalse(vanilla.has(ModDataComponents.FORGE_MARK.get()));
    }
    @Test void toolQualityAddsFlatBaseSpeedForMatchingBlocksBeforeAndAfterInfusion() {
        var effective = Blocks.STONE.defaultBlockState();
        var ineffective = Blocks.GLASS.defaultBlockState();
        // Standalone bootstrap does not load vanilla block tags.
        var tool = new Tool(List.of(Tool.Rule.minesAndDrops(List.of(Blocks.STONE), 6.0F)), 1.0F, 1);
        for (String recipe : List.of("forged_pickaxe", "forged_axe", "forged_shovel", "forged_hoe")) {
            for (int quality = 1; quality <= 4; quality++) {
                var result = WorkshopEquipment.complete(piece(recipe, 2), quality);
                result.set(DataComponents.TOOL, tool);
                float expected = 6.0F + (quality - 1) * .5F;
                assertEquals(expected, WorkshopTool.qualityMiningSpeed(result, effective, result.getDestroySpeed(effective)));
                assertEquals(1.0F, WorkshopTool.qualityMiningSpeed(result, ineffective, result.getDestroySpeed(ineffective)));
                var infused = EquipmentInfusion.prepare(result, "tough", 1);
                assertTrue(infused.valid());
                assertEquals(expected, WorkshopTool.qualityMiningSpeed(infused.result(), effective, infused.result().getDestroySpeed(effective)));
            }
        }
        var raw = new ItemStack(Items.IRON_PICKAXE);
        raw.set(DataComponents.TOOL, tool);
        raw.set(ModDataComponents.FORGE_MARK.get(), ForgeMark.uninfused(4));
        assertEquals(6.0F, WorkshopTool.qualityMiningSpeed(raw, effective, raw.getDestroySpeed(effective)));

        var differentMaterial = WorkshopEquipment.complete(piece("forged_pickaxe", 2), 4);
        differentMaterial.set(DataComponents.TOOL, new Tool(List.of(Tool.Rule.minesAndDrops(List.of(Blocks.STONE), 9.0F)), 1.0F, 1));
        assertEquals(10.5F, WorkshopTool.qualityMiningSpeed(differentMaterial, effective, differentMaterial.getDestroySpeed(effective)));
        differentMaterial.remove(ModDataComponents.FORGE_MARK.get());
        assertEquals(9.0F, WorkshopTool.qualityMiningSpeed(differentMaterial, effective, differentMaterial.getDestroySpeed(effective)));
    }
    @Test void qualityOnlyMetadataSurvivesItemPersistenceAndWireRoundTrip(){
        var registries=RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        for(int q=1;q<=4;q++){
            var item=WorkshopEquipment.complete(piece("forged_pickaxe",2),q);
            var mark=item.get(ModDataComponents.FORGE_MARK.get());
            assertEquals(mark,ForgeMark.CODEC.parse(JsonOps.INSTANCE,ForgeMark.CODEC.encodeStart(JsonOps.INSTANCE,mark).getOrThrow()).getOrThrow());
            var bytes=Unpooled.buffer();try{ForgeMark.STREAM_CODEC.encode(bytes,mark);assertEquals(mark,ForgeMark.STREAM_CODEC.decode(bytes));assertFalse(bytes.isReadable());}finally{bytes.release();}
            assertTrue(ItemStack.matches(item,ItemStack.parse(registries,item.save(registries)).orElseThrow()));
        }
    }
    @Test void advancedToolsUseTheMaterialBaseSpeedAndASeparateWorkpieceModelKey() {
        var steps = List.of(.5F, .5F, 1F, 1.5F, 2F);
        var stone = Blocks.STONE.defaultBlockState();
        var materials = WorkshopToolSets.materials();
        assertEquals(MaterialGrades.all().size(),materials.size());
        for (var material : materials) {
            var grade = MaterialGrades.forIngot(material.tier().ingot().toString());
            float baseSpeed = grade.mine();
            for (String kind : WorkshopRules.TOOL_KINDS) {
                String recipe = material.prefix() + "_" + kind;
                var craft = WorkshopRules.get().craft(recipe);
                assertEquals(recipe, craft.modelKey());
                assertTrue(craft.requires_pattern());
                for (int quality = 1; quality <= 4; quality++) {
                    var result = WorkshopEquipment.complete(piece(recipe,2),quality);
                    var tool = result.get(DataComponents.TOOL);
                    assertNotNull(tool);
                    assertEquals(baseSpeed, tool.rules().stream().flatMap(r -> r.speed().stream()).findFirst().orElseThrow());
                    result.set(DataComponents.TOOL, new Tool(List.of(Tool.Rule.minesAndDrops(List.of(Blocks.STONE),baseSpeed)),1,1));
                    assertEquals(baseSpeed + (quality - 1) * steps.get(grade.realm()),
                            WorkshopTool.qualityMiningSpeed(result, stone, result.getDestroySpeed(stone)));
                }
            }
        }
    }

    private static double attack(ItemStack stack) {
        var event = new ItemAttributeModifierEvent(stack, EquipmentQuality.storedAttributes(stack));
        EquipmentQuality.attributes(event);
        return 1 + event.getModifiers().stream().filter(e -> e.attribute().equals(Attributes.ATTACK_DAMAGE))
                .mapToDouble(e -> e.modifier().amount()).sum();
    }

    @Test void qualityIsReadFromTheMarkAndFollowsTheCurrentMetal() {
        var sword = new ItemStack(BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.parse("yuanxian:zhuji_baiqing_lingyun_sword")));
        assertEquals(8, attack(sword));
        ForgingCompletion.stamp(sword, 4);
        assertEquals(9.5, attack(sword));
        var advanced = MaterialGrades.advance(sword);
        assertEquals(10, attack(advanced));
        advanced.set(ModDataComponents.TEMPER.get(), new TemperRecord(0, 0, 0, 0, 2));
        var recast = WeaponUpgrade.apply(advanced, WeaponUpgrade.RECAST);
        assertEquals(14, attack(recast));
        WorkshopEquipment.refresh(recast);
        assertEquals(14, attack(recast));
        assertEquals(9.5, attack(sword));
    }

    @Test void qualityRaisesTheAttackCapAndSurvivesWashing() {
        var sword = WorkshopEquipment.complete(piece("qi_moqing_sword", 2), 4);
        assertEquals(8.5, attack(sword));
        var sharp = EquipmentInfusion.prepare(sword, "sharp", 4).result();
        assertEquals(11.5, attack(sharp));
        var washed = ForgedEquipment.wash(sharp, false);
        assertEquals(8.5, attack(washed));
        int strikes = WorkshopEquipment.craft(sharp).orElseThrow().max_strikes();
        sharp.set(ModDataComponents.TEMPER.get(), new TemperRecord(0, strikes, 0, 0, 1));
        WorkshopEquipment.refresh(sharp);
        assertEquals(12.75, attack(sharp), 1e-6);
    }

    @Test void eachArmorSlotAddsItsOwnQuality() {
        for (int quality = 1; quality <= 4; quality++) {
            double total = 0;
            for (String slot : List.of("helmet", "chestplate", "leggings", "boots")) {
                var armor = WorkshopEquipment.complete(piece("xuantie_" + slot, 2), quality);
                var event = new ItemAttributeModifierEvent(armor, EquipmentQuality.storedAttributes(armor));
                EquipmentQuality.attributes(event);
                total += event.getModifiers().stream()
                        .filter(e -> e.attribute().equals(com.example.yuanxian.stats.runtime.ModStatsAttributes.BODY_DEFENSE))
                        .mapToDouble(e -> e.modifier().amount()).sum();
            }
            assertEquals(quality - 1, total);
        }
    }

    @Test void upgradedArmorReplacesSavedDefenseInsteadOfStackingIt() {
        var chest = WorkshopEquipment.complete(piece("qi_tingyu_chestplate", 2), 4);
        assertTrue(QualityDisplay.supports(chest.getItem()));
        var upgraded = MaterialGrades.advance(chest);
        var defense = com.example.yuanxian.stats.runtime.ModStatsAttributes.BODY_DEFENSE;
        var old = EquipmentQuality.storedAttributes(upgraded).withModifierAdded(defense,
                new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        net.minecraft.resources.ResourceLocation.parse("yuanxian:armor.chestplate"), .45,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                net.minecraft.world.entity.EquipmentSlotGroup.CHEST);
        upgraded.set(DataComponents.ATTRIBUTE_MODIFIERS, old);
        for (int n = 0; n < 2; n++) {
            var event = new ItemAttributeModifierEvent(upgraded, EquipmentQuality.storedAttributes(upgraded));
            EquipmentQuality.attributes(event);
            var slots = event.getModifiers().stream().filter(e -> e.attribute().equals(defense)).toList();
            assertEquals(1, slots.size());
            assertEquals(1.5, slots.getFirst().modifier().amount());
            WorkshopEquipment.refresh(upgraded);
        }
    }
    @Test void temperingRepairAndRefreshPreserveUninfusedQuality(){
        var item=WorkshopEquipment.complete(piece("forged_pickaxe",2),3);
        item.setDamageValue(80);item.set(DataComponents.CUSTOM_NAME,Component.literal("长用旧镐"));
        var craft=WorkshopEquipment.craft(item).orElseThrow();
        item.set(ModDataComponents.TEMPER.get(),WorkshopEquipment.record(item).earn(100,WorkshopRules.get()));
        var result=WorkshopStriking.result(item,2,FoundryRules.get().hammer("forging_hammer"),0,700).stack();
        assertEquals(ForgeMark.uninfused(3),result.get(ModDataComponents.FORGE_MARK.get()));
        assertEquals(80,result.getDamageValue());assertEquals(item.getHoverName(),result.getHoverName());
        int maximum=result.getMaxDamage();WorkshopEquipment.refresh(result);assertEquals(maximum,result.getMaxDamage());
        result.setDamageValue(Math.max(0,result.getDamageValue()-ForgedEquipment.repairAmount(result)));
        assertEquals(ForgeMark.uninfused(3),result.get(ModDataComponents.FORGE_MARK.get()));
        assertTrue(result.getDamageValue()<80);
    }
    @Test void directInfusionCannotReplaceAnExistingCraftedQuality(){
        var item=WorkshopEquipment.complete(piece("qingfeng_sword",0),2);var before=item.copy();
        assertThrows(IllegalArgumentException.class,()->ForgedEquipment.apply(item,new ForgeMark("sharp",4)));
        assertTrue(ItemStack.matches(before,item));
    }
}
