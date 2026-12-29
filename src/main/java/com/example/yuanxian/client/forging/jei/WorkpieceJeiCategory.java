package com.example.yuanxian.client.forging.jei;

import com.example.yuanxian.block.ModBlocks;
import com.example.yuanxian.forging.ForgingRules;
import com.example.yuanxian.forging.FoundryRules;
import com.example.yuanxian.forging.Workpiece;
import com.example.yuanxian.forging.WorkpieceItem;
import com.example.yuanxian.forging.WorkpieceSteps;
import com.example.yuanxian.forging.WorkshopItems;
import com.example.yuanxian.forging.WorkshopRules;
import com.example.yuanxian.forging.array.DingCrafting;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** 每种器谱一页，按顺序列出器坯的手工工序；从器坯查过来时标出下一步。 */
final class WorkpieceJeiCategory implements IRecipeCategory<WorkshopRules.Craft> {
    static final RecipeType<WorkshopRules.Craft> TYPE =
            RecipeType.create("yuanxian", "workpiece", WorkshopRules.Craft.class);
    private static final int ROW = 31, STATIONS = 60, RESULT = 153;
    private final IDrawable icon;
    private final IDrawable arrow;

    WorkpieceJeiCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemLike(ModBlocks.FORGING_ANVIL.get());
        arrow = gui.getRecipeArrow();
    }

    static List<WorkshopRules.Craft> all() {
        return WorkshopRules.get().crafts().stream()
                .filter(craft -> !DingCrafting.requiresDing(craft.recipe())).toList();
    }

    @Override public RecipeType<WorkshopRules.Craft> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.literal("炼器工序"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 176; }
    @Override public int getHeight() { return ROW * 4; }
    @Override public ResourceLocation getRegistryName(WorkshopRules.Craft craft) {
        return ResourceLocation.fromNamespaceAndPath("yuanxian", "workpiece/" + craft.recipe());
    }

    /** 起坯之后的每一步，前一步的产物就是下一步放进去的器坯。 */
    private static List<String> steps(WorkshopRules.Craft craft) {
        var steps = new ArrayList<String>();
        steps.add("起坯：炼器鼎里选好器谱");
        steps.add("锤打：烧热，持锤潜行右键敲打");
        steps.add(craft.usesHandle() ? "淬火：再烧热，在锻器台淬火" : "淬火：再烧热淬火，直接成器");
        if (craft.usesHandle()) steps.add("装配：装上" + WorkpieceSteps.handle(craft.recipe()));
        return steps;
    }

    private static ItemStack blank(WorkshopRules.Craft craft, int stage) {
        var rules = WorkshopRules.get();
        int points = stage == 0 ? 0 : stage == 1 ? rules.shapeAt(craft.recipe()) : rules.formingPoints(craft.recipe());
        return WorkshopItems.blank(new Workpiece(craft.recipe(), stage, points, craft.armor() ? 2 : 0));
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, WorkshopRules.Craft craft, IFocusGroup focuses) {
        var definition = ForgingRules.get().recipe(craft.recipe()).orElseThrow();
        var kiln = new ItemStack(ModBlocks.HEATING_KILN.get());
        var anvil = new ItemStack(ModBlocks.FORGING_ANVIL.get());
        int last = WorkshopItems.lastStage(craft.recipe());

        // 主材只作示意；从主材查用途时仍去「锻造」页，免得多出几十页。
        int index = 0;
        for (var cost : WorkshopRules.get().blankCosts(definition).entrySet()) {
            if (index == 3) break;
            builder.addSlot(RecipeIngredientRole.RENDER_ONLY, 4 + index++ * 18, 11).setStandardSlotBackground()
                    .addItemStacks(ForgingJeiCategory.stacks(cost.getKey(), cost.getValue()));
        }
        station(builder, 0, 1, List.of(new ItemStack(ModBlocks.FORGING_TABLE.get())));
        for (int stage = 0; stage <= last; stage++) {
            builder.addSlot(RecipeIngredientRole.OUTPUT, RESULT, 11 + stage * ROW).setStandardSlotBackground()
                    .addItemStack(blank(craft, stage));
            builder.addSlot(RecipeIngredientRole.INPUT, 4, 11 + (stage + 1) * ROW).setStandardSlotBackground()
                    .addItemStack(blank(craft, stage));
        }
        station(builder, 1, 0, List.of(kiln));
        station(builder, 1, 1, List.of(anvil));
        station(builder, 2, 0, List.of(kiln));
        station(builder, 2, 1, List.of(anvil));
        station(builder, 2, 2, List.of(new ItemStack(ModBlocks.QUENCHING_TROUGH.get())));
        if (craft.usesHandle()) {
            station(builder, 3, 0, FoundryRules.get().handles().stream()
                    .filter(handle -> !craft.flyingSword() || handle.id().equals("wood"))
                    .map(handle -> ForgingJeiCategory.stack("yuanxian:" + handle.id() + "_handle")).toList());
            station(builder, 3, 1, List.of(new ItemStack(ModBlocks.ASSEMBLY_TABLE.get())));
        }
        builder.addSlot(RecipeIngredientRole.OUTPUT, RESULT, 11 + (last + 1) * ROW).setStandardSlotBackground()
                .addItemStack(ForgingJeiCategory.stack(definition.output()));
    }

    private static void station(IRecipeLayoutBuilder builder, int row, int column, List<ItemStack> stacks) {
        builder.addSlot(RecipeIngredientRole.RENDER_ONLY, STATIONS + column * 19, 11 + row * ROW).addItemStacks(stacks);
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, WorkshopRules.Craft craft, IFocusGroup focuses) {
        int next = focuses.getItemStackFocuses().map(focus -> focus.getTypedValue().getIngredient())
                .filter(stack -> stack.getItem() instanceof WorkpieceItem piece && piece.recipe().equals(craft.recipe()))
                .mapToInt(stack -> ((WorkpieceItem) stack.getItem()).stage() + 1).findFirst().orElse(-1);
        builder.addWidget(new Steps(steps(craft), next, arrow));
    }

    private record Steps(List<String> labels, int next, IDrawable arrow) implements IRecipeWidget {
        @Override public ScreenPosition getPosition() { return new ScreenPosition(0, 0); }

        @Override public void drawWidget(GuiGraphics graphics, double mouseX, double mouseY) {
            var font = Minecraft.getInstance().font;
            for (int i = 0; i < labels.size(); i++) {
                int y = i * ROW;
                boolean current = i == next;
                if (current) graphics.renderOutline(0, y, 176, ROW, 0xFF9A3B2A);
                graphics.drawString(font, (current ? "下一步 · " : "") + labels.get(i), 4, y + 2,
                        current ? 0x9A3B2A : 0x404040, false);
                arrow.draw(graphics, 123, y + 11);
            }
        }
    }
}
