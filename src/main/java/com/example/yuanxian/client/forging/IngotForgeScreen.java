package com.example.yuanxian.client.forging;

import com.example.yuanxian.forging.ForgingIngredients;
import com.example.yuanxian.forging.IngotForgeMenu;
import com.example.yuanxian.forging.IngotRecipes;
import com.example.yuanxian.forging.array.ForgingArrayRules.Tier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import static com.example.yuanxian.forging.IngotForgeMenu.TEXT;

public final class IngotForgeScreen extends AbstractContainerScreen<IngotForgeMenu> {
    private static final int INK = 0xff353b32;
    private static final int ROWS = 5;
    private final List<Button> rows = new ArrayList<>();
    private final List<IngotRecipes.Recipe> recipes = IngotRecipes.all();
    private IngotRecipes.Operation operation = IngotRecipes.Operation.MELT;
    private List<IngotRecipes.Recipe> visibleRecipes;
    private EditBox search;
    private Button start;
    private Button previous;
    private Button next;
    private int page;
    private int selectedRow;
    private boolean submitted;

    public IngotForgeScreen(IngotForgeMenu menu, Inventory player, Component title) {
        super(menu, player, title);
        imageWidth = IngotForgeMenu.WIDTH;
        imageHeight = IngotForgeMenu.HEIGHT;
        visibleRecipes = recipesFor(operation);
    }

    @Override
    protected void init() {
        super.init();
        String query = search == null ? "" : search.getValue();
        var hint = Component.translatable(TEXT + "search");
        search = addRenderableWidget(new EditBox(font, leftPos + 164, topPos + 6, 142, 14, hint));
        search.setHint(hint);
        search.setMaxLength(64);
        search.setValue(query);
        search.setVisible(operation == IngotRecipes.Operation.PATTERN);
        search.setResponder(value -> {
            visibleRecipes = recipesFor(operation);
            page = 0;
            turnPage(0);
        });
        int x = 10;
        for (var mode : IngotRecipes.Operation.values()) {
            button(x, 23, 50, Component.translatable(TEXT + "operation." + mode.ordinal()),
                    () -> chooseMode(mode), () -> operation == mode);
            x += 54;
        }
        rows.clear();
        for (int i = 0; i < ROWS; i++) {
            int row = i;
            rows.add(button(10, 44 + row * 17, 145, Component.empty(), () -> {
                selectedRow = row;
                submitted = false;
            }, () -> selectedRow == row));
        }
        previous = button(10, 130, 24, Component.literal("‹"), () -> turnPage(-1), () -> false);
        next = button(131, 130, 24, Component.literal("›"), () -> turnPage(1), () -> false);
        start = button(168, 126, 79, Component.translatable(TEXT + "start"), this::submit, () -> false);
        updateButtons();
    }

    private Button button(int x, int y, int width, Component label, Runnable action, BooleanSupplier selected) {
        return addRenderableWidget(new WorkshopScreen.InkButton(leftPos + x, topPos + y, width, 16,
                label, ignored -> action.run(), selected));
    }

    private List<IngotRecipes.Recipe> recipesFor(IngotRecipes.Operation mode) {
        String query = mode == IngotRecipes.Operation.PATTERN ? ForgeRecipeSearch.query(search.getValue()) : "";
        return recipes.stream().filter(recipe -> recipe.operation() == mode)
                .filter(recipe -> query.isEmpty() || ForgeRecipeSearch.matches(recipe.output(), query)).toList();
    }

    private void chooseMode(IngotRecipes.Operation mode) {
        operation = mode;
        search.setVisible(mode == IngotRecipes.Operation.PATTERN);
        visibleRecipes = recipesFor(mode);
        page = 0;
        turnPage(0);
    }

    private void turnPage(int offset) {
        page += offset;
        selectedRow = 0;
        submitted = false;
        updateButtons();
    }

    private IngotRecipes.Recipe selected() {
        return visibleRecipes.isEmpty() ? null : visibleRecipes.get(page * ROWS + selectedRow);
    }

    private void submit() {
        var recipe = selected();
        if (recipe != null && minecraft != null && minecraft.gameMode != null) {
            submitted = true;
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, recipes.indexOf(recipe));
        }
    }

    private void updateButtons() {
        for (int i = 0; i < ROWS; i++) {
            int index = page * ROWS + i;
            var row = rows.get(i);
            row.visible = index < visibleRecipes.size();
            if (row.visible) {
                var name = visibleRecipes.get(index).result().getHoverName();
                row.setMessage(name);
                row.setTooltip(Tooltip.create(name));
            }
        }
        previous.active = page > 0;
        next.active = (page + 1) * ROWS < visibleRecipes.size();
        refreshStart();
        start.setMessage(Component.translatable(TEXT + "action." + operation.ordinal()));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        refreshStart();
    }

    private void refreshStart() {
        start.active = !visibleRecipes.isEmpty() && menu.output().isEmpty();
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (search.isFocused() && search.canConsumeInput() && key != GLFW.GLFW_KEY_ESCAPE && key != GLFW.GLFW_KEY_TAB)
            return search.keyPressed(key, scan, modifiers);
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partial, int mouseX, int mouseY) {
        StationPanel.paper(graphics, leftPos, topPos, imageWidth, imageHeight);
        for (var slot : menu.slots) StationPanel.slot(graphics, leftPos + slot.x, topPos + slot.y);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 10, 8, INK, false);
        var recipe = selected();
        if (recipe == null) {
            graphics.drawString(font, Component.translatable(TEXT + "no_match"), 12, 48, INK, false);
        } else {
            renderRecipe(graphics, recipe);
        }
        int status = !menu.output().isEmpty() ? 1 : submitted && menu.status() > 1 ? menu.status() : 0;
        graphics.drawString(font, Component.translatable(TEXT + "status." + status), 10, 148, INK, false);
    }

    private void renderRecipe(GuiGraphics graphics, IngotRecipes.Recipe recipe) {
        var result = recipe.result();
        String name = Component.translatable(TEXT + "result", result.getHoverName(), result.getCount()).getString();
        if (font.width(name) > 141) name = font.plainSubstrByWidth(name, 141 - font.width("…")) + "…";
        graphics.drawString(font, name, 165, 46, INK, false);
        recipe.realm().ifPresent(realm -> graphics.drawString(font, Component.translatable(
                TEXT + "realm",
                Component.translatable("cultivation.realm." + realm.getNamespace() + "." + realm.getPath())),
                165, 59, INK, false));
        if (recipe.minimumTier() != Tier.NONE) {
            graphics.drawString(font, Component.translatable(TEXT + "station", recipe.minimumTier().label()),
                    165, 69, INK, false);
        }
        int y = 81;
        for (var cost : recipe.costs().entrySet()) {
            graphics.drawString(font, ForgingIngredients.description(cost.getKey()).copy().append(" ×" + cost.getValue()),
                    165, y, INK, false);
            y += 9;
        }
        graphics.drawCenteredString(font, (page + 1) + " / " + Math.ceilDiv(visibleRecipes.size(), ROWS), 82, 134, INK);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.render(graphics, mouseX, mouseY, partial);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
