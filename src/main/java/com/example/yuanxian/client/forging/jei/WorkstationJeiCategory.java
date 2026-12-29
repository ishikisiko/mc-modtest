package com.example.yuanxian.client.forging.jei;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.crafting.Ingredient;

final class WorkstationJeiCategory implements IRecipeCategory<WorkstationJeiRecipe> {
    static final class Station {
        final RecipeType<WorkstationJeiRecipe> type;
        final String id;
        final Component title;
        final List<String> catalysts;
        final Supplier<List<WorkstationJeiRecipe>> recipes;

        Station(String id, String title, List<String> catalysts, Supplier<List<WorkstationJeiRecipe>> recipes) {
            this.type = RecipeType.create("yuanxian", id, WorkstationJeiRecipe.class);
            this.id = id;
            this.title = Component.literal(title);
            this.catalysts = List.copyOf(catalysts);
            this.recipes = recipes;
        }
    }

    private final Station station;
    private final IDrawable icon;
    private final IDrawable arrow;

    WorkstationJeiCategory(IGuiHelper gui, Station station) {
        this.station = station;
        this.icon = gui.createDrawableItemLike(ForgingJeiCategory.stack(station.catalysts.getFirst()).getItem());
        this.arrow = gui.getRecipeArrow();
    }

    @Override public RecipeType<WorkstationJeiRecipe> getRecipeType() { return station.type; }
    @Override public Component getTitle() { return station.title; }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 176; }
    @Override public int getHeight() { return 112; }
    @Override public ResourceLocation getRegistryName(WorkstationJeiRecipe recipe) {
        return ResourceLocation.fromNamespaceAndPath("yuanxian", station.id + "/" + recipe.id());
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, WorkstationJeiRecipe recipe, IFocusGroup focuses) {
        int index = 0;
        for (var cost : recipe.costs().entrySet()) {
            var id = cost.getKey();
            var ingredient = id.startsWith("#")
                    ? Ingredient.of(TagKey.create(Registries.ITEM, ResourceLocation.parse(id.substring(1))))
                    : Ingredient.of(ForgingJeiCategory.stack(id));
            builder.addSlot(RecipeIngredientRole.INPUT, 5 + index % 4 * 18, 20 + index / 4 * 18)
                    .setStandardSlotBackground()
                    .addItemStacks(Arrays.stream(ingredient.getItems()).map(stack -> stack.copyWithCount(cost.getValue())).toList());
            index++;
        }
        if (!recipe.alternativeInputs().isEmpty()) builder.addSlot(RecipeIngredientRole.INPUT,
                5 + index % 4 * 18, 20 + index / 4 * 18).setStandardSlotBackground().addItemStacks(recipe.alternativeInputs());
        builder.addSlot(RecipeIngredientRole.RENDER_ONLY, 93, 29)
                .addItemStack(ForgingJeiCategory.stack(recipe.station()));
        if (!recipe.output().isEmpty()) builder.addSlot(RecipeIngredientRole.OUTPUT, 151, 28).setOutputSlotBackground()
                .addItemStack(recipe.output());
        for (int i = 0; i < recipe.coProducts().size(); i++)
            builder.addSlot(RecipeIngredientRole.OUTPUT, 151-i*19, 52).setStandardSlotBackground()
                    .addItemStack(recipe.coProducts().get(i));
        if (!recipe.learningItem().isEmpty()) {
            builder.addSlot(RecipeIngredientRole.CATALYST, 151, 56).setStandardSlotBackground()
                    .addItemStack(ForgingJeiCategory.stack(recipe.learningItem()))
                    .addRichTooltipCallback((slot, tooltip) -> tooltip.add(Component.literal("需先研读一次")));
        }
    }

    @Override
    public void draw(WorkstationJeiRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double x, double y) {
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, recipe.operation(), 5, 4, 0x404040, false);
        if (!recipe.output().isEmpty()) arrow.draw(graphics, 118, 29);
        if (!recipe.learningItem().isEmpty())
            graphics.drawString(font, "研读条件", 103, 59, 0x404040, false);
        int lineY = 78;
        for (var note : recipe.notes()) {
            for (var line : font.split(note, 164)) {
                if (lineY + 9 > getHeight()) {
                    graphics.drawString(font, "…", 165, 101, 0x606060, false);
                    return;
                }
                graphics.drawString(font, line, 5, lineY, 0x505050, false);
                lineY += 10;
            }
        }
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, WorkstationJeiRecipe recipe, IRecipeSlotsView slots,
                           double mouseX, double mouseY) {
        if (mouseY >= 75 && mouseY < getHeight()) recipe.notes().forEach(tooltip::add);
    }
}
