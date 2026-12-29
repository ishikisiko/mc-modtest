package com.example.yuanxian.client.forging.jei;

import com.example.yuanxian.block.ModBlocks;
import com.example.yuanxian.forging.ForgingRules;
import com.example.yuanxian.forging.WorkshopRules;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.item.ModItems;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.slf4j.LoggerFactory;

/** Optional client leaf, discovered by JEI only when it is installed. */
@JeiPlugin
public final class ForgingJeiPlugin implements IModPlugin {
    /** 同类同品阶的秘籍共用一个物品，按功法分条后才能搜到具体一本并查到它的配方。 */
    private static final ISubtypeInterpreter<ItemStack> BY_TECHNIQUE = new ISubtypeInterpreter<>() {
        @Override public Object getSubtypeData(ItemStack stack, UidContext context) {
            return stack.get(ModDataComponents.TECHNIQUE.get());
        }
        @Override public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) {
            var technique = stack.get(ModDataComponents.TECHNIQUE.get());
            return technique == null ? "" : technique.toString();
        }
    };

    @Override public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath("yuanxian", "forging");
    }
    @Override public void registerItemSubtypes(ISubtypeRegistration registration) {
        for (var manual : ModItems.MANUALS) registration.registerSubtypeInterpreter(manual.get(), BY_TECHNIQUE);
    }
    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new ForgingJeiCategory(gui));
        registration.addRecipeCategories(new WorkpieceJeiCategory(gui));
        registration.addRecipeCategories(new AssemblyJeiCategory(gui));
        registration.addRecipeCategories(new OreGenerationCategory(gui));
        for (var station : WorkstationJeiCatalog.STATIONS)
            registration.addRecipeCategories(new WorkstationJeiCategory(gui, station));
    }
    @Override public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(OreGenerationCategory.TYPE, OreGeneration.all());
        registration.addRecipes(AssemblyJeiCategory.TYPE, AssemblyJeiRecipe.all());
        registration.addRecipes(ForgingJeiCategory.TYPE,
                ForgingJeiRecipe.create(ForgingRules.get(), WorkshopRules.get()));
        registration.addRecipes(WorkpieceJeiCategory.TYPE, WorkpieceJeiCategory.all());
        for (var station : WorkstationJeiCatalog.STATIONS)
            registration.addRecipes(station.type, station.recipes.get());
        AcquisitionJei.register(registration);
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.FORGING_ANVIL.get()), ForgingJeiCategory.TYPE);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.FORGING_TABLE.get()), ForgingJeiCategory.TYPE);
        registration.addRecipeCatalyst(ForgingJeiCategory.stack(WorkstationJeiCatalog.ARRAY), ForgingJeiCategory.TYPE);
        for (var station : new Block[] {ModBlocks.HEATING_KILN.get(), ModBlocks.FORGING_ANVIL.get(),
                ModBlocks.QUENCHING_TROUGH.get(), ModBlocks.ASSEMBLY_TABLE.get()})
            registration.addRecipeCatalyst(new ItemStack(station), WorkpieceJeiCategory.TYPE);
        for (var station : WorkstationJeiCatalog.STATIONS)
            for (String catalyst : station.catalysts)
                registration.addRecipeCatalyst(ForgingJeiCategory.stack(catalyst), station.type);
    }
    @Override public void onRuntimeAvailable(IJeiRuntime runtime) {
        var ores = runtime.getRecipeManager().createRecipeLookup(OreGenerationCategory.TYPE).get().toList();
        LoggerFactory.getLogger(ForgingJeiPlugin.class).info("ORE_JEI recipes={} ores={}",
                ores.size(), ores.stream().map(OreGeneration::id).toList());
        var recipes = runtime.getRecipeManager().createRecipeLookup(ForgingJeiCategory.TYPE).get().toList();
        LoggerFactory.getLogger(ForgingJeiPlugin.class).info("FORGING_JEI recipes={} outputs={}",
                recipes.size(), recipes.stream().map(ForgingJeiRecipe::output).toList());
        for (var station : WorkstationJeiCatalog.STATIONS) {
            var entries = runtime.getRecipeManager().createRecipeLookup(station.type).get().toList();
            LoggerFactory.getLogger(ForgingJeiPlugin.class).info("WORKSTATION_JEI {} recipes={}", station.id, entries.size());
        }
    }
}
