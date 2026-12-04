package com.example.yuanxian.client.forging;

import static com.example.yuanxian.forging.IngotForgeMenu.TEXT;

import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.forging.ForgingIngredients;
import com.example.yuanxian.forging.IngotForgeMenu;
import com.example.yuanxian.forging.IngotRecipes;
import com.example.yuanxian.forging.array.ForgingArrayRules.Tier;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class IngotForgeScreen extends WorkstationScreen<IngotForgeMenu> {
    private static final int INK = 0xff353b32;
    private static final int ROWS = 12;
    private final List<Button> rows = new ArrayList<>();
    private final List<IngotRecipes.Recipe> recipes = IngotRecipes.all();
    private IngotRecipes.Operation operation = IngotRecipes.Operation.MELT;
    private List<IngotRecipes.Recipe> visibleRecipes;
    private EditBox search;
    private Button start, book;
    private final List<Button> modes = new ArrayList<>();
    private boolean choosingMode;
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
        search.setResponder(
                value -> {
                    visibleRecipes = recipesFor(operation);
                    page = 0;
                    turnPage(0);
                });
        modes.clear();
        rows.clear();
        book =
                control(
                        Part.BOOK,
                        10,
                        23,
                        141,
                        18,
                        Component.empty(),
                        b -> {
                            choosingMode = !choosingMode;
                            updateButtons();
                        });
        for (var mode : IngotRecipes.Operation.values()) {
            Part tool =
                    switch (mode) {
                        case MELT -> Part.CRUCIBLE;
                        case PACK -> Part.CLAMP;
                        case UNPACK -> Part.HAMMER;
                        case EXPAND -> Part.SPOOL;
                        case PATTERN -> Part.BOOK;
                    };
            int n = mode.ordinal();
            modes.add(
                    control(
                            tool,
                            11 + 73 * (n % 2),
                            47 + 24 * (n / 2),
                            70,
                            20,
                            Component.translatable(TEXT + "operation." + n),
                            b -> {
                                choosingMode = false;
                                chooseMode(mode);
                            }));
        }
        for (int i = 0; i < ROWS; i++) {
            int row = i;
            var choice =
                    new MachineControl(
                                    leftPos + 14 + (i % 4) * 34,
                                    topPos + 45 + (i / 4) * 24,
                                    24,
                                    23,
                                    Part.SLIP,
                                    Component.empty(),
                                    b -> {
                                        selectedRow = row;
                                        submitted = false;
                                    },
                                    () -> selectedRow == row)
                            .item(() -> visibleRecipes.get(page * ROWS + row).result());
            rows.add(addRenderableWidget(choice));
        }
        previous = control(Part.LEFT, 12, 122, 20, 17, Component.literal("上一页"), b -> turnPage(-1));
        next = control(Part.RIGHT, 128, 122, 20, 17, Component.literal("下一页"), b -> turnPage(1));
        start =
                control(
                        Part.CRUCIBLE,
                        218,
                        111,
                        36,
                        35,
                        Component.translatable(TEXT + "start"),
                        b -> submit());
        updateButtons();
    }

    private List<IngotRecipes.Recipe> recipesFor(IngotRecipes.Operation mode) {
        String query =
                mode == IngotRecipes.Operation.PATTERN
                        ? ForgeRecipeSearch.query(search.getValue())
                        : "";
        return recipes.stream()
                .filter(recipe -> recipe.operation() == mode)
                .filter(
                        recipe ->
                                query.isEmpty()
                                        || ForgeRecipeSearch.matches(recipe.output(), query))
                .toList();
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
            minecraft.gameMode.handleInventoryButtonClick(
                    menu.containerId, recipes.indexOf(recipe));
        }
    }

    private void updateButtons() {
        book.setMessage(Component.translatable(TEXT + "operation." + operation.ordinal()));
        for (var mode : modes) mode.visible = choosingMode;
        previous.visible = next.visible = !choosingMode && visibleRecipes.size() > ROWS;
        for (int i = 0; i < ROWS; i++) {
            int index = page * ROWS + i;
            var row = rows.get(i);
            row.visible = !choosingMode && index < visibleRecipes.size();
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
        if (key == GLFW.GLFW_KEY_ESCAPE && choosingMode) {
            choosingMode = false;
            updateButtons();
            return true;
        }
        if (search.isFocused()
                && search.canConsumeInput()
                && key != GLFW.GLFW_KEY_ESCAPE
                && key != GLFW.GLFW_KEY_TAB) return search.keyPressed(key, scan, modifiers);
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    protected void renderStation(GuiGraphics graphics, float partial, int mouseX, int mouseY) {
        casing(graphics, Face.IRON);
        MachineArt.face(graphics, Face.PAPER, leftPos + 7, topPos + 23, 147, 116);
        MachineArt.bevel(
                graphics,
                leftPos + 248,
                topPos + 132,
                27,
                4,
                MachineArt.WELL,
                MachineArt.LIGHT,
                MachineArt.EDGE);
        sockets(graphics);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 10, 8, INK, false);
        var recipe = selected();
        if (recipe == null) {
            graphics.drawString(
                    font, Component.translatable(TEXT + "no_match"), 12, 48, INK, false);
        } else {
            renderRecipe(graphics, recipe);
        }
        int status =
                !menu.output().isEmpty() ? 1 : submitted && menu.status() > 1 ? menu.status() : 0;
        if (status != 0)
            graphics.drawString(
                    font, Component.translatable(TEXT + "status." + status), 10, 139, INK, false);
    }

    private void renderRecipe(GuiGraphics graphics, IngotRecipes.Recipe recipe) {
        var result = recipe.result();
        String name =
                Component.translatable(TEXT + "result", result.getHoverName(), result.getCount())
                        .getString();
        if (font.width(name) > 141)
            name = font.plainSubstrByWidth(name, 141 - font.width("…")) + "…";
        graphics.drawString(font, name, 165, 46, INK, false);
        recipe.realm()
                .ifPresent(
                        realm ->
                                graphics.drawString(
                                        font,
                                        Component.translatable(
                                                TEXT + "realm",
                                                Component.translatable(
                                                        "cultivation.realm."
                                                                + realm.getNamespace()
                                                                + "."
                                                                + realm.getPath())),
                                        165,
                                        59,
                                        INK,
                                        false));
        if (recipe.minimumTier() != Tier.NONE) {
            graphics.drawString(
                    font,
                    Component.translatable(TEXT + "station", recipe.minimumTier().label()),
                    165,
                    69,
                    INK,
                    false);
        }
        int y = 81;
        for (var cost : recipe.costs().entrySet()) {
            graphics.drawString(
                    font,
                    ForgingIngredients.description(cost.getKey())
                            .copy()
                            .append(" ×" + cost.getValue()),
                    165,
                    y,
                    INK,
                    false);
            y += 9;
        }
        if (!choosingMode && visibleRecipes.size() > ROWS)
            graphics.drawCenteredString(
                    font,
                    (page + 1) + " / " + Math.ceilDiv(visibleRecipes.size(), ROWS),
                    82,
                    125,
                    INK);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.render(graphics, mouseX, mouseY, partial);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
