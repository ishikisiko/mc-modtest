package com.example.yuanxian.client.forging.jei;

import com.example.yuanxian.item.ModItems;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

final class AssemblyJeiCategory implements IRecipeCategory<AssemblyJeiRecipe> {
    static final RecipeType<AssemblyJeiRecipe> TYPE = RecipeType.create("yuanxian", "multiblocks", AssemblyJeiRecipe.class);
    static final int WIDTH = 210, HEIGHT = 148;
    private final IDrawable icon;

    AssemblyJeiCategory(IGuiHelper gui) { icon = gui.createDrawableItemLike(ModItems.ARRAY_TERMINAL.get()); }

    @Override public RecipeType<AssemblyJeiRecipe> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.literal("多方块搭建"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return WIDTH; }
    @Override public int getHeight() { return HEIGHT; }
    @Override public ResourceLocation getRegistryName(AssemblyJeiRecipe recipe) {
        return ResourceLocation.fromNamespaceAndPath("yuanxian", "multiblocks/" + recipe.id());
    }

    static int x(int index) { return 1 + index % 5 * 42; }
    static int y(int index) { return 94 + index / 5 * 18; }

    @Override public void setRecipe(IRecipeLayoutBuilder builder, AssemblyJeiRecipe recipe, IFocusGroup focuses) {
        for (int i = 0; i < recipe.materials().size(); i++) {
            var material = recipe.materials().get(i);
            // JEI indexes every core, part and optional replacement as a use. The widget draws exact
            // counts independently of stack limits, including a changing number of storage parcels.
            var slot = builder.addSlot(RecipeIngredientRole.INPUT, x(i), y(i))
                    .setStandardSlotBackground().addItemStack(material.item().getDefaultInstance());
            if (material.optional()) slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(
                    Component.literal("可替换至多 " + material.count() + " 格，替换后扣除对应的原构件")));
            else if (recipe.parcels() == 0) slot.addRichTooltipCallback((view, tooltip) ->
                    tooltip.add(Component.literal("整座用量：" + material.count())));
        }
        if (!recipe.id().equals("enchanting_table")) builder.addInvisibleIngredients(RecipeIngredientRole.INPUT)
                .addItemStack(ModItems.ARRAY_TERMINAL.get().getDefaultInstance());
    }

    @Override public void createRecipeExtras(IRecipeExtrasBuilder builder, AssemblyJeiRecipe recipe, IFocusGroup focuses) {
        var view = new AssemblyJeiView(recipe);
        builder.addWidget(view);
        builder.addGuiEventListener(view);
    }
}
