package com.example.yuanxian.client.forging;

import static com.example.yuanxian.forging.IngotForgeMenu.TEXT;

import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.entity.flight.FlyingSwordRules;
import com.example.yuanxian.entity.flight.SwordRefinement;
import com.example.yuanxian.entity.flight.SwordRefinement.Line;
import com.example.yuanxian.entity.flight.SwordTier;
import com.example.yuanxian.forging.ForgingIngredients;
import com.example.yuanxian.forging.IngotForgeMenu;
import com.example.yuanxian.forging.IngotRecipes;
import com.example.yuanxian.forging.SwordForge;
import com.example.yuanxian.forging.WeaponUpgrade;
import com.example.yuanxian.forging.MaterialGrades;
import com.example.yuanxian.forging.array.ForgingArrayRules.Tier;
import com.example.yuanxian.item.RideableFlyingSwordItem;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class IngotForgeScreen extends WorkstationScreen<IngotForgeMenu> {
    private static final int INK = 0xff353b32;
    private static final int ROWS = 12;
    private final List<Button> rows = new ArrayList<>();
    private final List<IngotRecipes.Recipe> recipes = IngotRecipes.all();
    private IngotRecipes.Operation operation = IngotRecipes.Operation.MELT;
    private List<IngotRecipes.Recipe> visibleRecipes;
    private EditBox search;
    private static final int LACK = 0xff9a3326;
    private Button start, book, upgradeView, recast, refine, regrade;
    private Button swordUpgrade, swordRefine;
    private final List<Button> swordLines = new ArrayList<>();
    private Line line = Line.FEATHER;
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
        search = addRenderableWidget(new EditBox(font, leftPos + 128, topPos + 6, 102, 14, hint));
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
        upgradeView = control(Part.HAMMER, 236, 3, 75, 18, Component.empty(),
                b -> send(IngotForgeMenu.UPGRADE_VIEW));
        recast = control(Part.CRUCIBLE, 12, 114, 86, 19, Component.translatable(TEXT + "upgrades.recast"),
                b -> send(IngotForgeMenu.RECAST_BUTTON));
        regrade = control(Part.HAMMER, 104, 114, 56, 19, Component.literal("覆锻"),
                b -> send(IngotForgeMenu.REGRADE_BUTTON));
        refine = control(Part.RUNE, 166, 114, 85, 19, Component.translatable(TEXT + "upgrades.refine"),
                b -> send(IngotForgeMenu.REFINE_BUTTON));
        swordUpgrade = control(Part.CRUCIBLE, 12, 116, 86, 19, Component.translatable(TEXT + "sword.upgrade"),
                b -> send(IngotForgeMenu.SWORD_UPGRADE));
        swordLines.clear();
        for (var choice : Line.values()) {
            var button = new MachineControl(leftPos + 162, topPos + 37 + 15 * choice.ordinal(), 66, 14, Part.RUNE,
                    Component.empty(), b -> { line = choice; submitted = false; }, () -> line == choice);
            swordLines.add(addRenderableWidget(button));
        }
        swordRefine = control(Part.HAMMER, 162, 121, 66, 17, Component.translatable(TEXT + "sword.refine"),
                b -> send(IngotForgeMenu.SWORD_REFINE + line.ordinal()));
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
        if (recipe != null) send(recipes.indexOf(recipe));
    }

    private void send(int button) {
        if (minecraft != null && minecraft.gameMode != null) {
            submitted = true;
            choosingMode = false;
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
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
                var recipe = visibleRecipes.get(index);
                var name = recipe.result().getHoverName().copy();
                if (!recipe.label().isEmpty()) name.append(" · " + recipe.label());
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
        if (start.visible == menu.upgrades()) updateButtons();
        else refreshStart();
    }

    private void refreshStart() {
        boolean upgrades = menu.upgrades();
        book.visible = start.visible = !upgrades;
        search.setVisible(!upgrades && operation == IngotRecipes.Operation.PATTERN);
        upgradeView.setMessage(Component.translatable(TEXT + (upgrades ? "upgrades.back" : "upgrades.open")));
        var sword = upgrades ? SwordTier.of(menu.weapon()) : null;
        regrade.visible = upgrades && sword == null;
        swordUpgrade.visible = sword != null && sword.next() != null;
        swordRefine.visible = sword != null;
        for (var choice : Line.values()) {
            var button = swordLines.get(choice.ordinal());
            button.visible = sword != null;
            if (sword != null) button.setMessage(Component.translatable(TEXT + "sword." + choice.key())
                    .append(" " + SwordRefinement.of(menu.weapon()).level(choice)));
        }
        if (sword != null) {
            swordUpgrade.active = menu.output().isEmpty();
            swordRefine.active = SwordForge.canRefine(menu.weapon(), line);
        }
        recast.visible = refine.visible = upgrades && WeaponUpgrade.supported(menu.weapon());
        if (upgrades) {
            previous.visible = next.visible = false;
            for (var row : rows) row.visible = false;
            for (var mode : modes) mode.visible = false;
            boolean idle = menu.output().isEmpty() && menu.remaining() == 0;
            var grade = MaterialGrades.current(menu.weapon());
            regrade.active = idle && grade != null && grade.next() != null;
            regrade.setMessage(Component.literal(menu.remaining() > 0 ? menu.remaining() + " 秒" : "覆锻"));
            recast.active = idle && offer(WeaponUpgrade.RECAST) != null;
            refine.active = idle && offer(WeaponUpgrade.REFINE) != null;
        }
        start.active = !visibleRecipes.isEmpty() && menu.output().isEmpty();
    }

    private WeaponUpgrade.Offer offer(int action) {
        return menu.weapon().isEmpty() ? null : WeaponUpgrade.offer(menu.weapon(), action);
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
        var recipe = menu.upgrades() ? null : selected();
        if (menu.upgrades()) {
            renderUpgrades(graphics);
        } else if (recipe == null) {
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

    private void renderUpgrades(GuiGraphics graphics) {
        if (menu.weapon().isEmpty()) {
            if (menu.output().isEmpty()) graphics.drawString(font,
                    Component.translatable(TEXT + "upgrades.insert"), 13, 45, INK, false);
            return;
        }
        var sword = SwordTier.of(menu.weapon());
        if (sword != null) {
            renderSwordUpgrade(graphics, sword);
            renderSwordRefining(graphics, sword);
            return;
        }
        var grade = MaterialGrades.current(menu.weapon());
        if (grade != null) {
            var next = grade.next();
            Component cost = next == null ? Component.literal("已达 Ⅲ 档") :
                    Component.literal(grade.label() + " → " + next.label() + "  ")
                            .append(ForgingIngredients.description(next.component()))
                            .append(" ×" + MaterialGrades.piece(menu.weapon()).cost());
            graphics.drawString(font, cost, 12, 87, INK, false);
            if (next != null) graphics.drawString(font, "覆锻 " + MaterialGrades.seconds() + " 秒  "
                    + grade.watts() * MaterialGrades.seconds() + " 工能", 12, 99, INK, false);
        }
        if (!WeaponUpgrade.supported(menu.weapon())) return;
        var recastOffer = offer(WeaponUpgrade.RECAST);
        if (recastOffer != null) {
            renderOffer(graphics, recastOffer, 12, 33);
            graphics.drawString(font, Component.translatable(TEXT + "upgrades.experience",
                    WeaponUpgrade.lifetimeExperience(menu.weapon()), WeaponUpgrade.requiredExperience()), 58, 69, INK, false);
        } else {
            graphics.drawString(font, Component.translatable(TEXT + "upgrades.no_recast"), 12, 42, INK, false);
        }
        var refineOffer = offer(WeaponUpgrade.REFINE);
        if (refineOffer != null) {
            renderOffer(graphics, refineOffer, 166, 33);
            var effect = Component.literal(refineOffer.trait() + "  " + refineOffer.before() + " → " + refineOffer.after());
            int y = 77;
            for (var line : font.split(effect, 139)) {
                graphics.drawString(font, line, 166, y, INK, false);
                y += 10;
            }
        } else {
            graphics.drawString(font, Component.translatable(TEXT + "upgrades.refined"), 166, 42, INK, false);
        }
    }

    private void renderSwordUpgrade(GuiGraphics graphics, SwordTier sword) {
        var next = sword.next();
        if (next == null) {
            graphics.drawString(font, Component.translatable(TEXT + "sword.highest"), 12, 29, INK, false);
            return;
        }
        graphics.drawString(font, Component.translatable(TEXT + "sword.next", next.item().getDescription()), 12, 27, INK, false);
        renderCosts(graphics, SwordForge.upgradeCosts(next), 12, 38);
        graphics.drawString(font, Component.translatable(TEXT + "realm",
                Component.translatable("cultivation.realm.yuanxian." + next.rules().realm())), 12, 49, INK, false);
        var station = SwordForge.station(next);
        if (station != Tier.NONE) graphics.drawString(font,
                Component.translatable(TEXT + "station", station.label()), 58, 68, INK, false);
        var levels = SwordRefinement.of(menu.weapon());
        var from = FlyingSwordRules.get().flight(sword, levels, 0);
        var to = FlyingSwordRules.get().flight(next, levels, 0);
        double[][] rows = {{from.cruise(), to.cruise()}, {from.boost(), to.boost()}, {from.vertical(), to.vertical()}};
        String[] names = {"cruise", "boost", "vertical"};
        for (int i = 0; i < rows.length; i++) {
            graphics.drawString(font, Component.translatable(TEXT + "sword." + names[i],
                    RideableFlyingSwordItem.number(rows[i][0] * 20), RideableFlyingSwordItem.number(rows[i][1] * 20)),
                    12, 85 + 10 * i, INK, false);
        }
    }

    private void renderSwordRefining(GuiGraphics graphics, SwordTier sword) {
        var levels = SwordRefinement.of(menu.weapon());
        graphics.drawString(font, Component.translatable(TEXT + "sword.slots", levels.total(),
                SwordRefinement.slots(menu.weapon())), 164, 26, INK, false);
        for (var choice : Line.values())
            graphics.drawString(font, effect(choice, levels.level(choice)), 232, 40 + 15 * choice.ordinal(), INK, false);
        if (!SwordForge.canRefine(menu.weapon(), line)) return;
        graphics.drawString(font, Component.translatable(TEXT + "sword.after").append(effect(line, levels.level(line) + 1)),
                164, 83, INK, false);
        renderCosts(graphics, SwordRefinement.costs(sword, line), 164, 93);
    }

    private static Component effect(Line line, int level) {
        var rules = FlyingSwordRules.get().refining();
        double step = switch (line) {
            case FEATHER -> rules.speed();
            case WING -> rules.vertical();
            case SCALE -> rules.saving();
        };
        return Component.translatable(TEXT + "sword.effect." + line.key(), Math.round(step * level * 100));
    }

    /** 缺的材料标红。 */
    private void renderCosts(GuiGraphics graphics, Map<String, Integer> costs, int x, int y) {
        for (var cost : ordered(costs)) {
            boolean enough = ForgingIngredients.available(cost.getKey(), minecraft.player.getInventory().items)
                    .compareTo(java.math.BigInteger.valueOf(cost.getValue())) >= 0;
            graphics.drawString(font, ForgingIngredients.description(cost.getKey()).copy().append(" ×" + cost.getValue()),
                    x, y, enough ? INK : LACK, false);
            y += 9;
        }
    }

    private static List<Map.Entry<String, Integer>> ordered(Map<String, Integer> costs) {
        return costs.entrySet().stream().sorted(Map.Entry.comparingByValue()).toList();
    }

    /** 祭炼要的特产不止一种，悬停时列出全部。 */
    private void renderSwordTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        var sword = menu.upgrades() ? SwordTier.of(menu.weapon()) : null;
        if (sword == null || !SwordForge.canRefine(menu.weapon(), line)
                || mouseX < leftPos + 162 || mouseX >= leftPos + 272 || mouseY < topPos + 92 || mouseY >= topPos + 119) return;
        var costs = ordered(SwordRefinement.costs(sword, line));
        var key = costs.get(Math.min(costs.size() - 1, (mouseY - topPos - 92) / 9)).getKey();
        if (!key.startsWith("#yuanxian:sword_refining/")) return;
        var lines = new ArrayList<Component>(members(key));
        if (SwordRefinement.prime(sword, line) != null) {
            lines.add(Component.translatable(TEXT + "sword.prime"));
            lines.addAll(members("#yuanxian:sword_refining/scale_prime"));
        }
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    private static List<Component> members(String tag) {
        return BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, ResourceLocation.parse(tag.substring(1))))
                .stream().flatMap(set -> set.stream()).map(item -> item.value().getDescription()).toList();
    }

    private void renderOffer(GuiGraphics graphics, WeaponUpgrade.Offer offer, int x, int y) {
        graphics.drawString(font, ForgingIngredients.description(offer.metal().output().toString())
                .copy().append(" ×" + offer.count()), x, y, INK, false);
        offer.metal().realm().ifPresent(realm -> graphics.drawString(font, Component.translatable(TEXT + "realm",
                Component.translatable("cultivation.realm." + realm.getNamespace() + "." + realm.getPath())), x, y + 11, INK, false));
        if (offer.metal().minimumTier() != Tier.NONE) graphics.drawString(font,
                Component.translatable(TEXT + "station", offer.metal().minimumTier().label()), x, y + 22, INK, false);
    }

    private void renderRecipe(GuiGraphics graphics, IngotRecipes.Recipe recipe) {
        var result = recipe.result();
        String name =
                Component.translatable(TEXT + "result", result.getHoverName(), result.getCount())
                        .getString();
        if (!recipe.label().isEmpty()) name += " · " + recipe.label();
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
        int i = 0;
        for (var cost : recipe.costs().entrySet()) {
            if (recipe.costs().size() <= 3) {
                graphics.drawString(font, ForgingIngredients.description(cost.getKey()).copy()
                        .append(" ×" + cost.getValue()), 165, 81 + i * 9, INK, false);
            } else {
                var stack = ForgingIngredients.display(cost.getKey(), List.of()).copyWithCount(cost.getValue());
                int x = 165 + i * 19;
                graphics.renderItem(stack, x, 86);
                graphics.renderItemDecorations(font, stack, x, 86);
            }
            i++;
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
        renderSwordTooltip(graphics, mouseX, mouseY);
        var recipe = menu.upgrades() || choosingMode ? null : selected();
        if (recipe == null || recipe.costs().size() <= 3 || mouseY < topPos + 85 || mouseY >= topPos + 104) return;
        int index = Math.floorDiv(mouseX - leftPos - 164, 19);
        if (index < 0 || index >= recipe.costs().size()) return;
        var cost = List.copyOf(recipe.costs().entrySet()).get(index);
        graphics.renderTooltip(font, ForgingIngredients.description(cost.getKey()).copy()
                .append(" ×" + cost.getValue()), mouseX, mouseY);
    }
}
