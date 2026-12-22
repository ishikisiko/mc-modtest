package com.example.yuanxian.forging;

import com.example.yuanxian.block.ModBlocks;
import com.example.yuanxian.item.ModDataComponents;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class FoundryLifecycleTest {
    private static final TagKey<Item> FUEL=TagKey.create(net.minecraft.core.registries.Registries.ITEM,ResourceLocation.parse("yuanxian:forging_fuels"));
    private static final TagKey<Item> XUANTIE=TagKey.create(net.minecraft.core.registries.Registries.ITEM,ResourceLocation.parse("yuanxian:forging_materials/xuantie"));
    private static final HolderLookup.Provider REGISTRIES=RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    @BeforeAll @SuppressWarnings("deprecation") static void bootstrap(){
        PhysicalWorkshopTest.bootstrap();
        var blocks=(MappedRegistry<Block>)BuiltInRegistries.BLOCK;blocks.unfreeze();
        try{
            if(!blocks.containsKey(ModBlocks.FORGING_TABLE.getId()))Registry.register(blocks,ModBlocks.FORGING_TABLE.getId(),new com.example.yuanxian.block.ForgingTableBlock(Block.Properties.of()));
            for(var kind:List.of(FoundryMenu.Kind.KILN,FoundryMenu.Kind.ASSEMBLY)){
                var id=ResourceLocation.parse("yuanxian:"+(kind==FoundryMenu.Kind.KILN?"heating_kiln":"assembly_table"));
                if(!blocks.containsKey(id))Registry.register(blocks,id,new FoundryStationBlock(Block.Properties.of(),kind));
            }
        }finally{blocks.freeze();}
        var types=(MappedRegistry<BlockEntityType<?>>)BuiltInRegistries.BLOCK_ENTITY_TYPE;types.unfreeze();
        try{
            Registry.register(types,ResourceLocation.parse("yuanxian:forging_ding"),BlockEntityType.Builder.of(PreparationBlockEntity::new,ModBlocks.FORGING_TABLE.get()).build(null));
            Registry.register(types,ResourceLocation.parse("yuanxian:heating_kiln"),BlockEntityType.Builder.of(HeatingKilnBlockEntity::new,ModBlocks.HEATING_KILN.get()).build(null));
            Registry.register(types,ResourceLocation.parse("yuanxian:assembly_table"),BlockEntityType.Builder.of(AssemblyBlockEntity::new,ModBlocks.ASSEMBLY_TABLE.get()).build(null));
        }finally{types.freeze();}
    }
    @BeforeEach void materials(){
        BuiltInRegistries.ITEM.bindTags(Map.of(FUEL,List.of(Items.COAL.builtInRegistryHolder()),
                XUANTIE,List.of(com.example.yuanxian.item.ModItems.XUANTIE_INGOT.get().builtInRegistryHolder())));
    }
    @AfterEach void clear(){BuiltInRegistries.ITEM.bindTags(Map.of(FUEL,List.of(), XUANTIE,List.of()));}
    private static void field(Object object,String name,Object value)throws Exception{
        Class<?> owner=object.getClass();java.lang.reflect.Field field=null;
        while(owner!=null){try{field=owner.getDeclaredField(name);break;}catch(NoSuchFieldException e){owner=owner.getSuperclass();}}
        assertNotNull(field,name);field.setAccessible(true);field.set(object,value);
    }
    private static CompoundTag save(FoundryBlockEntity block){var tag=new CompoundTag();block.saveAdditional(tag,REGISTRIES);return tag;}
    private static PreparationBlockEntity preparation(){return new PreparationBlockEntity(BlockPos.ZERO,ModBlocks.FORGING_TABLE.get().defaultBlockState());}
    private static AssemblyBlockEntity assembly(){return new AssemblyBlockEntity(BlockPos.ZERO,ModBlocks.ASSEMBLY_TABLE.get().defaultBlockState());}
    private static ItemStack blank(int stage){return WorkshopItems.blank(new Workpiece("forged_shovel",stage,stage==0?0:WorkshopRules.get().formingPoints("forged_shovel"),0));}
    private static PreparationBlockEntity batch()throws Exception{
        var block=preparation();var input=blank(0);block.setItem(0,input);
        var costs=PreparationBlockEntity.automaticCosts(input.get(ModDataComponents.WORKPIECE.get()),true);
        var reserved=new ArrayList<ItemStack>();
        costs.forEach((ref,count)->reserved.add(ForgingIngredients.display(ref,List.of()).copyWithCount(count)));
        field(block,"snapshot",input.copy());field(block,"frozen",PreparationBlockEntity.standard(input,2));field(block,"owner",UUID.randomUUID());
        field(block,"paidRaw",true);field(block,"reserved",reserved);field(block,"quality",2);field(block,"duration",400);field(block,"progress",17);return block;
    }
    @Test void starterToolsUseXuantieForBlanksAndBothRepairRoutes(){
        var amounts = Map.of("pickaxe",3,"axe",3,"shovel",1,"hoe",2);
        var material = "#" + XUANTIE.location();
        amounts.forEach((kind, count) -> {
            var recipe = ForgingRules.get().recipe("forged_" + kind).orElseThrow();
            assertEquals(Map.of(material, count), WorkshopRules.get().blankCosts(recipe));
            assertFalse(WorkshopRules.get().craft(recipe.id()).requires_pattern());
            var tool = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(recipe.output())));
            assertEquals(1, ForgedEquipment.repairCosts(tool).get(material));
            assertTrue(tool.getItem().isValidRepairItem(tool, new ItemStack(com.example.yuanxian.item.ModItems.XUANTIE_INGOT.get())));
            assertFalse(tool.getItem().isValidRepairItem(tool, new ItemStack(Items.IRON_INGOT)));
        });
    }
    @Test void automaticBatchRestoresItsExactEscrowAndFrozenItemWithoutAddingOfflineProgress()throws Exception{
        var original=save(batch());var restored=preparation();restored.loadAdditional(original,REGISTRIES);var actual=save(restored);
        assertTrue(restored.active());assertTrue(restored.locked(0));assertEquals(17,restored.data.get(1));assertEquals(400,restored.data.get(2));
        for(String key:List.of("Items","Snapshot","Frozen","Reserved","Owner","PaidRaw"))assertEquals(original.get(key),actual.get(key),key);
        assertFalse(actual.getBoolean("Invalid"));assertTrue(restored.getItem(2).isEmpty());
    }
    @Test void damagedAutomaticSnapshotOrEscrowCannotProduceAFrozenReward()throws Exception{
        var original=save(batch());
        for(String key:List.of("Snapshot","Reserved","Owner")){
            var corrupt=original.copy();corrupt.remove(key);var restored=preparation();restored.loadAdditional(corrupt,REGISTRIES);
            assertTrue(restored.active(),key);assertEquals(9,restored.data.get(3));assertTrue(save(restored).getBoolean("Invalid"));
            assertFalse(save(restored).contains("Frozen"));assertTrue(restored.getItem(2).isEmpty());
        }
    }
    @Test void assemblySaveKeepsTheOriginalAndRejectsTamperingWithEitherPart()throws Exception{
        var block=assembly();var input=blank(4);var material=new ItemStack(com.example.yuanxian.item.ModItems.FOUNDRY_ITEMS.get("bamboo_handle").get());
        block.setItem(0,input);block.setItem(1,material);var plan=AssemblyPlan.prepare(input,material,2);assertTrue(plan.valid());
        field(block,"snapshot",input.copy());field(block,"material",material.copy());field(block,"frozen",plan.result());field(block,"owner",UUID.randomUUID());
        field(block,"quality",2);field(block,"duration",FoundryRules.get().assembly().ticks());field(block,"progress",3);
        var original=save(block);var restored=assembly();restored.loadAdditional(original,REGISTRIES);
        assertTrue(restored.active());assertFalse(save(restored).getBoolean("Invalid"));assertEquals(3,restored.data.get(1));assertTrue(ItemStack.matches(input,restored.getItem(0)));
        var corrupt=original.copy();corrupt.remove("Material");var invalid=assembly();invalid.loadAdditional(corrupt,REGISTRIES);
        assertTrue(invalid.active());assertEquals(7,invalid.data.get(3));assertTrue(ItemStack.matches(input,invalid.getItem(0)));assertTrue(ItemStack.matches(material,invalid.getItem(1)));assertTrue(invalid.getItem(2).isEmpty());
    }
    @Test void kilnRetainsItemHeatAndFuelAcrossSaveAndKeepsOnlyOneItem(){
        var block=new HeatingKilnBlockEntity(BlockPos.ZERO,ModBlocks.HEATING_KILN.get().defaultBlockState());var input=blank(0);ForgeHeat.set(input,900,1000);
        block.setItem(0,input);block.setItem(1,new ItemStack(Items.COAL,5));var saved=save(block);saved.putInt("Burn",765);
        var restored=new HeatingKilnBlockEntity(BlockPos.ZERO,ModBlocks.HEATING_KILN.get().defaultBlockState());restored.loadAdditional(saved,REGISTRIES);
        assertEquals(765,restored.fuel());var taken=restored.removeItemNoUpdate(0);assertTrue(ItemStack.matches(input,taken));assertEquals(890,ForgeHeat.get(taken,1100));assertTrue(restored.removeItemNoUpdate(0).isEmpty());
        assertEquals(5,restored.getItem(1).getCount());
    }
}
