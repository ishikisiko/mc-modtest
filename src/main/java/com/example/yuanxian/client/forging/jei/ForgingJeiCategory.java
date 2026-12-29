package com.example.yuanxian.client.forging.jei;

import com.example.yuanxian.forging.array.DingCrafting;
import com.example.yuanxian.forging.array.ForgingArrayContent;
import com.example.yuanxian.forging.array.ForgingArrayRules;
import com.example.yuanxian.forging.ForgingIngredients;
import com.example.yuanxian.forging.PreparationBlockEntity;
import com.example.yuanxian.forging.Workpiece;
import java.util.Arrays;
import java.util.List;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

public final class ForgingJeiCategory implements IRecipeCategory<ForgingJeiRecipe> {
    public static final RecipeType<ForgingJeiRecipe> TYPE =
            RecipeType.create("yuanxian", "forging", ForgingJeiRecipe.class);
    private final IDrawable arrow, array;

    public ForgingJeiCategory(IGuiHelper gui) {
        array = gui.createDrawableItemLike(ForgingArrayContent.PARTS.get(ForgingArrayRules.Role.CONTROLLER).get());
        arrow = gui.getRecipeArrow();
    }

    @Override public RecipeType<ForgingJeiRecipe> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return text("title"); }
    @Override public IDrawable getIcon() { return array; }
    @Override public int getWidth() { return 176; }
    @Override public int getHeight() { return 108; }

    static ItemStack stack(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
    }

    /** 材料可以写物品，也可以写标签。 */
    static List<ItemStack> stacks(String id, int count) {
        var ingredient = id.startsWith("#")
                ? Ingredient.of(TagKey.create(Registries.ITEM, ResourceLocation.parse(id.substring(1))))
                : Ingredient.of(stack(id));
        return Arrays.stream(ingredient.getItems()).map(item -> item.copyWithCount(count)).toList();
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, ForgingJeiRecipe recipe, IFocusGroup focuses) {
        int index = 0;
        for (var cost : recipe.materials().entrySet()) {
            builder.addSlot(RecipeIngredientRole.INPUT, 5 + index % 3 * 18,
                            38 - (recipe.materials().size() - 1) / 3 * 9 + index / 3 * 18)
                    .setStandardSlotBackground()
                    .addItemStacks(stacks(cost.getKey(), cost.getValue()));
            index++;
        }
        builder.addSlot(RecipeIngredientRole.OUTPUT, 150, 38).setOutputSlotBackground()
                .addItemStack(stack(recipe.output()))
                .addRichTooltipCallback((slot, tooltip) -> tooltip.add(DingCrafting.requiresDing(recipe.id())
                        ? Component.literal("开炉时按炼器资质和锻造工艺判定品质。")
                        : Component.literal("鼎内开炉或手工装配时按炼器资质判定品质。")));
        if (!recipe.pattern().isEmpty()) {
            builder.addSlot(RecipeIngredientRole.CATALYST, 86, 81).setStandardSlotBackground()
                    .addItemStack(stack(recipe.pattern()))
                    .addRichTooltipCallback((slot, tooltip) -> tooltip.add(text("pattern_hint")));
        }
    }

    @Override
    public void draw(ForgingJeiRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics,
            double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, Component.literal("配方材料"), 4, 5, 0x404040, false);
        graphics.drawString(font, text("output"), 146, 5, 0x404040, false);
        graphics.pose().pushPose();
        graphics.pose().translate(80, 26, 0);
        graphics.pose().scale(2, 2, 1);
        array.draw(graphics);
        graphics.pose().popPose();
        arrow.draw(graphics, 120, 38);
        graphics.drawString(font, Component.literal("鼎内锻造"), 72, 63, 0x606060, false);
        graphics.drawString(font, text(recipe.pattern().isEmpty() ? "no_pattern" : "pattern"),
                4, 85, 0x606060, false);
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, ForgingJeiRecipe recipe, IRecipeSlotsView slots,
            double mouseX, double mouseY) {
        if (mouseX >= 72 && mouseX < 114 && mouseY >= 22 && mouseY < 76) {
            DingCrafting.recipes().stream().filter(entry -> entry.definition().id().equals(recipe.id())).findFirst()
                    .ifPresent(entry -> tooltip.add(Component.literal("所需炉鼎 ").append(entry.tier().label())));
            if (!DingCrafting.requiresDing(recipe.id())) {
                tooltip.add(Component.literal("也可用单方块工位起坯、手工加工和装配。"));
                tooltip.add(Component.literal("普通鼎自动制作每件实付"));
                PreparationBlockEntity.automaticCosts(new Workpiece(recipe.id(), 0, 0, 0), true).forEach(
                        (id, count) -> tooltip.add(ForgingIngredients.description(id).copy().append(" ×" + count)));
            } else {
                var definitions = DingCrafting.recipes();
                for (int i = 0; i < definitions.size(); i++) {
                    if (!definitions.get(i).definition().id().equals(recipe.id())) continue;
                    for (int method = 1; method < 3; method++) tooltip.add(Component.literal(
                            DingCrafting.process(method).label() + " · 中品灵石 ×" + DingCrafting.cost(i, method)));
                    break;
                }
            }
        }
    }

    @Override public ResourceLocation getRegistryName(ForgingJeiRecipe recipe) {
        return ResourceLocation.fromNamespaceAndPath("yuanxian", "forging/" + recipe.id());
    }

    private static Component text(String key) {
        return Component.translatable("jei.yuanxian.forging." + key);
    }
}
