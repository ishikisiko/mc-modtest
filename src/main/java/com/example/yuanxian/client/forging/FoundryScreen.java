package com.example.yuanxian.client.forging;

import com.example.yuanxian.client.story.ClientFirstCrafts;
import com.example.yuanxian.client.story.CraftCues;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.forging.*;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.story.craft.CraftGuidance;
import com.example.yuanxian.story.craft.CraftHint;
import com.example.yuanxian.story.craft.FirstCraft;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.lwjgl.glfw.GLFW;

import java.util.*;
import java.util.stream.IntStream;

/** Paper/bronze panels show actual requirements and preview the same server-owned assembly plan. */
public final class FoundryScreen extends WorkstationScreen<FoundryMenu> {
    private static final int INK = 0xFF353B32,
            PAPER = 0xFFE1D6B9,
            GOLD = 0xFF9B7B49,
            JADE = 0xFF397C6F,
            MUTED = 0xFF766B55;
    private Button first, second, cancel, stone, bag, ingots;
    private Button previous, next;
    private EditBox search;
    private List<Integer> matches = List.of();
    private int pendingRecipe = -1;

    public FoundryScreen(FoundryMenu menu, Inventory player, Component title) {
        super(menu, player, title);
        imageWidth = FoundryMenu.WIDTH;
        imageHeight = FoundryMenu.HEIGHT;
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private boolean toolsOpen;
    private Button copper;

    private Button tool(Part part, int x, int y, int w, int h, String label, int action) {
        return control(part, x, y, w, h, Component.literal(label), b -> send(action));
    }

    @Override
    protected void init() {
        super.init();
        first = second = cancel = stone = bag = ingots = null;
        switch (menu.kind()) {
            case PREPARATION -> {
                String text = search == null ? "" : search.getValue();
                var hint = Component.translatable("screen.yuanxian.foundry.search");
                search =
                        addRenderableWidget(
                                new EditBox(font, leftPos + 153, topPos + 6, 136, 14, hint));
                search.setHint(hint);
                search.setMaxLength(64);
                search.setValue(text);
                matches = findRecipes(text);
                previous =
                        control(Part.LEFT, 9, 29, 21, 17, Component.literal("上件器谱"), b -> step(-1));
                next =
                        control(
                                Part.RIGHT,
                                125,
                                29,
                                21,
                                17,
                                Component.literal("下件器谱"),
                                b -> step(1));
                first = tool(Part.HAMMER, 152, 28, 65, 26, "起坯", 0);
                second = tool(Part.FIRE, 221, 28, 69, 26, "开炉", 1);
                cancel = tool(Part.BACK, 101, 4, 20, 17, "撤炉", 3);
                control(
                        Part.GEAR,
                        126,
                        3,
                        18,
                        18,
                        Component.literal("鼎内工具"),
                        b -> {
                            toolsOpen = !toolsOpen;
                            updateButtons();
                        });
                copper = tool(Part.COIL, 10, 55, 68, 20, "灌灵", 2);
                stone = tool(Part.RUNE, 83, 55, 65, 20, "阵石", 4);
                bag =
                        tool(
                                Part.SHUTTLE,
                                154,
                                55,
                                67,
                                20,
                                "储物袋",
                                com.example.yuanxian.storagebag.StorageBagForgeMenu.OPEN_BUTTON);
                ingots = tool(Part.CRUCIBLE, 225, 55, 63, 20, "炉方", IngotForgeMenu.OPEN_BUTTON);
                search.setResponder(
                        value -> {
                            matches = findRecipes(value);
                            if (canSelect() && !value.isBlank() && !matches.isEmpty())
                                select(matches.getFirst());
                            updateButtons();
                        });
            }
            case ASSEMBLY -> {
                first = tool(Part.CLAMP, 132, 69, 48, 45, "组装或换柄", 0);
                cancel = tool(Part.BACK, 247, 110, 31, 17, "取消组装", 1);
            }
            case KILN -> {}
        }
        updateButtons();
    }

    private boolean canSelect() {
        return !menu.active() && menu.input().isEmpty();
    }

    private static List<Integer> findRecipes(String text) {
        String query = ForgeRecipeSearch.query(text);
        var crafts = WorkshopRules.get().crafts();
        return IntStream.range(0, crafts.size())
                .filter(
                        index ->
                                query.isEmpty()
                                        || ForgeRecipeSearch.matches(
                                                ResourceLocation.parse(
                                                        ForgingRules.get()
                                                                .recipe(crafts.get(index).recipe())
                                                                .orElseThrow()
                                                                .output()),
                                                query))
                .boxed()
                .toList();
    }

    private void step(int offset) {
        if (matches.isEmpty()) return;
        int current = matches.indexOf(pendingRecipe >= 0 ? pendingRecipe : menu.recipeIndex());
        select(matches.get(current < 0 ? 0 : Math.floorMod(current + offset, matches.size())));
        updateButtons();
    }

    private void select(int index) {
        pendingRecipe = index;
        send(FoundryMenu.RECIPE_BASE + index);
    }

    private int currentRecipe() {
        if (WorkshopItems.valid(menu.input())) {
            var piece = menu.input().get(ModDataComponents.WORKPIECE.get());
            return WorkshopRules.get().crafts().indexOf(WorkshopRules.get().craft(piece.recipe()));
        }
        if (pendingRecipe >= 0) return pendingRecipe;
        return menu.recipeIndex();
    }

    private boolean showRecipe() {
        return !canSelect() || matches.contains(currentRecipe());
    }

    private Component recipeName() {
        var craft = WorkshopRules.get().crafts().get(currentRecipe());
        var recipe = ForgingRules.get().recipe(craft.recipe()).orElseThrow();
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(recipe.output())).getDescription();
    }

    private void updateButtons() {
        if (stone != null) {
            copper.visible = stone.visible = bag.visible = ingots.visible = toolsOpen;
            copper.active = !menu.active();
            stone.active = !menu.active();
        }
        if (cancel != null) cancel.visible = menu.active();
        if (bag != null) bag.active = !menu.active();
        if (ingots != null) ingots.active = !menu.active();
        if (cancel != null) cancel.active = menu.active();
        boolean idle = !menu.active() && menu.output().isEmpty();
        if (menu.kind() == FoundryMenu.Kind.PREPARATION) {
            if (!canSelect() || pendingRecipe == menu.recipeIndex()) pendingRecipe = -1;
            search.setEditable(canSelect());
            previous.active =
                    next.active =
                            canSelect()
                                    && !matches.isEmpty()
                                    && (matches.size() > 1
                                            || !matches.contains(menu.recipeIndex()));
            int index = currentRecipe();
            second.active = idle && showRecipe() && pendingRecipe < 0 && menu.knows(index);
            first.active = second.active && menu.input().isEmpty();
            if (showRecipe()) {
                var craft = WorkshopRules.get().crafts().get(index);
                var recipe = ForgingRules.get().recipe(craft.recipe()).orElseThrow();
                first.setTooltip(costs(WorkshopRules.get().blankCosts(recipe), "得到器坯，可取出后进行手工加工。"));
                var piece =
                        WorkshopItems.valid(menu.input())
                                ? menu.input().get(ModDataComponents.WORKPIECE.get())
                                : new Workpiece(craft.recipe(), 0, 0, craft.armor() ? 2 : 0);
                String assembly = craft.usesHandle() ? "使用普通木柄。" : "";
                second.setTooltip(
                        costs(
                                PreparationBlockEntity.automaticCosts(
                                        piece, menu.input().isEmpty()),
                                "自动完成标准器物。" + assembly + "用水后返还空桶，保留已有手工贡献。"));
            } else {
                first.setTooltip(null);
                second.setTooltip(null);
            }
        } else if (menu.kind() == FoundryMenu.Kind.ASSEMBLY && first != null) {
            var plan = AssemblyPlan.prepare(menu.input(), menu.material(), 1);
            first.active = idle && plan.valid();
            String detail = assemblyStatus(plan.reason());
            if (plan.valid()) {
                detail =
                        WorkshopItems.valid(menu.input())
                                ? "开始装配时按炼器资质判定成败和品质。"
                                : "保留品质、锻造增益、炼灵、附魔和损伤比例。换柄后从右槽返还旧柄。";
            }
            first.setTooltip(Tooltip.create(Component.literal(detail)));
        }
    }

    private Tooltip costs(Map<String, Integer> costs, String detail) {
        var text = Component.literal(detail + "\n从背包消耗：\n");
        costs.forEach(
                (key, n) ->
                        text.append(ForgingIngredients.description(key)).append(" ×" + n + "\n"));
        return Tooltip.create(text);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateButtons();
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (search != null
                && search.isFocused()
                && search.canConsumeInput()
                && key != GLFW.GLFW_KEY_ESCAPE
                && key != GLFW.GLFW_KEY_TAB) return search.keyPressed(key, scan, modifiers);
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    protected void renderStation(GuiGraphics g, float partial, int mx, int my) {
        int x = leftPos, y = topPos;
        casing(
                g,
                switch (menu.kind()) {
                    case KILN -> Face.CLAY;
                    case ASSEMBLY -> Face.WOOD;
                    case PREPARATION -> Face.BRONZE;
                });
        if (menu.kind() == FoundryMenu.Kind.PREPARATION) {
            MachineArt.face(g, Face.PAPER, x + 7, y + 25, 141, 27);
            if (toolsOpen) MachineArt.face(g, Face.IRON, x + 6, y + 53, 288, 25);
            else {
                MachineArt.part(g, Part.CRUCIBLE, x + 142, y + 62, 32, menu.active());
                MachineArt.bevel(
                        g,
                        x + 49,
                        y + 99,
                        146,
                        4,
                        MachineArt.WELL,
                        MachineArt.LIGHT,
                        MachineArt.EDGE);
                MachineArt.trough(
                        g,
                        x + 130,
                        y + 112,
                        62,
                        5,
                        menu.progress(),
                        menu.duration(),
                        MachineArt.HEAT);
            }
        } else if (menu.kind() == FoundryMenu.Kind.KILN) {
            var kiln = com.example.yuanxian.block.ModBlocks.HEATING_KILN.get().defaultBlockState();
            StationPanel.station(g, x + 12, y + 27, 60, 49, kiln, partial);
            MachineArt.part(g, Part.BELLOWS, x + 76, y + 40, 31, false);
            MachineArt.trough(
                    g,
                    x + 115,
                    y + 59,
                    157,
                    8,
                    menu.heat(),
                    FoundryRules.get().heat().capacity(),
                    MachineArt.HEAT);
        } else {
            if (menu.input().isEmpty()) {
                MachineArt.face(g, Face.PAPER, x + 13, y + 27, 93, 47);
                MachineArt.part(g, Part.ANVIL, x + 20, y + 31, 34, false);
                MachineArt.part(g, Part.SHUTTLE, x + 60, y + 32, 32, false);
            }
            MachineArt.bevel(
                    g, x + 43, y + 98, 159, 4, MachineArt.WELL, MachineArt.LIGHT, MachineArt.EDGE);
            MachineArt.trough(
                    g,
                    x + 131,
                    y + 115,
                    50,
                    5,
                    menu.progress(),
                    menu.duration(),
                    MachineArt.COPPER);
        }
        for (var slot : stationSlots)
            if (slot.isActive()) MachineArt.socket(g, x + slot.x, y + slot.y);
        if (menu.kind() == FoundryMenu.Kind.ASSEMBLY && menu.output().isEmpty()) {
            var plan = AssemblyPlan.prepare(menu.input(), menu.material(), 1);
            if (plan.valid()) g.renderItem(plan.result(), x + 202, y + 92);
        }
    }

    private static String assemblyStatus(int status) {
        return switch (status) {
            case 1 -> "放入精磨器坯，或需要换柄的成品。";
            case 2 -> "器坯尚未完成精磨。";
            case 3 -> "检查柄材槽。装配护甲或拳套时留空。";
            case 4 -> "当前已经使用这种柄材。";
            case 5 -> "先取走成品和返还物。";
            case 6 -> "正在组装。";
            case 7 -> "装配状态异常，请取消并取回原件。";
            case 8 -> "组装完成。";
            case 9 -> "玄铁飞剑使用普通木柄。";
            default -> "待装入器坯";
        };
    }

    private String status() {
        return switch (menu.kind()) {
            case ASSEMBLY -> assemblyStatus(menu.status());
            case KILN ->
                    switch (menu.status()) {
                        case 1 -> "正在加热。";
                        case 2 -> "火候已足，窑中继续保温。";
                        case 3 -> "回火完成，可以取出精磨。";
                        case 4 -> "燃料不足，器坯仍留在窑中。";
                        default -> "放入器坯与燃料，自动加热。";
                    };
            case PREPARATION ->
                    switch (menu.status()) {
                        case 1 -> "先取走器坯。";
                        case 2 -> "先取走产物和返还物。";
                        case 3 -> "请放入有效器坯。";
                        case 4 -> "尚未学会这张器谱。";
                        case 5 -> "背包中的材料不足。";
                        case 6 -> "起坯完成，可取出手工加工。";
                        case 7 -> "只有开炉者可以撤炉。";
                        case 8 -> "正在自动制作，关闭界面后仍会继续。";
                        case 9 -> "炉次异常，请撤炉取回材料。";
                        case 10 -> "器物制作完成。";
                        default -> "";
                    };
        };
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 10, 8, INK, false);
        if (menu.kind() == FoundryMenu.Kind.PREPARATION) {
            String name =
                    showRecipe()
                            ? recipeName().getString()
                            : Component.translatable("screen.yuanxian.foundry.no_match")
                                    .getString();
            if (font.width(name) > 84)
                name = font.plainSubstrByWidth(name, 84 - font.width("…")) + "…";
            g.drawString(
                    font,
                    name,
                    77 - font.width(name) / 2,
                    33,
                    !showRecipe() ? MUTED : menu.knows(currentRecipe()) ? INK : 0xFF9B4A36,
                    false);
            g.drawString(font, "器坯", 29, 80, INK, false);
            g.drawString(font, "标准成品", 190, 80, INK, false);
            g.drawString(font, "返还物", 250, 80, INK, false);
        } else if (menu.kind() == FoundryMenu.Kind.KILN) {
            g.drawString(
                    font,
                    "火候 " + menu.heat() + " / " + FoundryRules.get().heat().capacity(),
                    115,
                    42,
                    INK,
                    false);
            g.drawString(font, "器坯", 29, 80, INK, false);
            g.drawString(font, "燃料", 93, 80, INK, false);

        } else {
            g.drawString(font, "器坯 / 成品", 15, 80, INK, false);
            g.drawString(font, "柄材", 85, 80, INK, false);
            g.drawString(font, "预览 / 成品", 186, 80, INK, false);
            g.drawString(font, "旧柄", 255, 80, INK, false);
            var plan = AssemblyPlan.prepare(menu.input(), menu.material(), 1);
            if (plan.valid()) renderAssemblyPreview(g, plan.result());
        }
        if (guiding()) return;
        var lines = font.split(Component.literal(status()), 278);
        if (!lines.isEmpty()) g.drawString(font, lines.getFirst(), 10, 130, INK, false);
        if (menu.kind() != FoundryMenu.Kind.PREPARATION)
            g.drawString(
                    font,
                    "炼器资质 " + menu.aptitude() + " · 熟练 " + menu.skill() + " 级",
                    163,
                    8,
                    MUTED,
                    false);
    }

    private void renderAssemblyPreview(GuiGraphics g, ItemStack after) {
        var craft = WorkshopEquipment.craft(after);
        if (craft.isEmpty()) {
            g.drawString(font, after.getHoverName(), 12, 29, JADE, false);
            return;
        }
        var before = baseline();
        boolean armor = craft.get().armor();
        g.drawString(
                font, armor ? "护甲装配" : FoundryEquipment.handle(after).name(), 12, 29, JADE, false);
        var attribute =
                armor
                        ? net.minecraft.world.entity.ai.attributes.Attributes.ARMOR
                        : net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE;
        String stats =
                (armor ? "护甲 " : "伤害 ")
                        + comparison(
                                number(attributeValue(before, attribute, armor ? 0 : 1)),
                                number(attributeValue(after, attribute, armor ? 0 : 1)));
        if (!armor)
            stats +=
                    "　速度 "
                            + comparison(
                                    "×" + number(FoundryEquipment.speed(before)),
                                    "×" + number(FoundryEquipment.speed(after)));
        g.drawString(font, stats, 12, 43, INK, false);
        String durability =
                "耐久 "
                        + comparison(
                                Integer.toString(before.getMaxDamage()),
                                Integer.toString(after.getMaxDamage()));
        if (!armor)
            durability +=
                    "　耗灵 "
                            + comparison(
                                    ForgedEquipment.qiCost(before, 100) + "%",
                                    ForgedEquipment.qiCost(after, 100) + "%");
        g.drawString(font, durability, 12, 56, INK, false);
    }

    private static String comparison(String before, String after) {
        return before.equals(after) ? after : before + " → " + after;
    }

    private static String number(double value) {
        return java.math.BigDecimal.valueOf(value)
                .setScale(2, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }

    private static double attributeValue(
            ItemStack stack,
            net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
            int base) {
        return base
                + stack
                        .getOrDefault(
                                net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS,
                                net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY)
                        .modifiers()
                        .stream()
                        .filter(
                                e ->
                                        e.attribute().equals(attribute)
                                                && e.modifier().operation()
                                                        == net.minecraft.world.entity.ai.attributes
                                                                .AttributeModifier.Operation
                                                                .ADD_VALUE)
                        .mapToDouble(e -> e.modifier().amount())
                        .sum();
    }

    private ItemStack baseline() {
        if (!WorkshopItems.valid(menu.input())) return menu.input();
        var piece = menu.input().get(ModDataComponents.WORKPIECE.get());
        return PreparationBlockEntity.standard(
                WorkshopItems.blank(
                        new Workpiece(
                                piece.recipe(),
                                0,
                                0,
                                WorkshopRules.get().craft(piece.recipe()).armor() ? 2 : 0)),
                1);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        if (guiding()) guidePickaxe(g);
        renderTooltip(g, mx, my);
        if (menu.kind() == FoundryMenu.Kind.PREPARATION
                && showRecipe()
                && isHovering(33, 29, 87, 17, mx, my)) g.renderTooltip(font, recipeName(), mx, my);
        if (menu.kind() == FoundryMenu.Kind.ASSEMBLY
                && menu.output().isEmpty()
                && isHovering(202, 92, 16, 16, mx, my)) {
            var plan = AssemblyPlan.prepare(menu.input(), menu.material(), 1);
            if (plan.valid()) {
                if (WorkshopItems.valid(menu.input()))
                    g.renderTooltip(font, Component.literal("成败与品质在开始装配时按炼器资质随机判定。"), mx, my);
                else g.renderTooltip(font, plan.result(), mx, my);
            }
        }
    }

    private boolean guiding() {
        return ClientFirstCrafts.tracking(FirstCraft.PICKAXE) && !menu.active()
                && (menu.input().isEmpty() || CraftGuidance.pickaxe(menu.input()) != null)
                && (menu.output().isEmpty() || FirstCraft.PICKAXE.matches(menu.output()));
    }

    private void guidePickaxe(GuiGraphics g) {
        if (!menu.output().isEmpty() || menu.getSlot(3).hasItem()) {
            int index = menu.output().isEmpty() ? 3 : 2;
            guideSlot(g, index);
            String message = index == 3 ? "取走返还物" : menu.myResult() ? "取走精铁镐" : "先取走原来的镐";
            if (menu.kind() == FoundryMenu.Kind.PREPARATION) preparationHint(g, message);
            else guide(g, message, menu.getSlot(index).getItem());
            return;
        }
        switch (menu.kind()) {
            case PREPARATION -> guidePreparation(g);
            case KILN -> guideKiln(g);
            case ASSEMBLY -> guideAssembly(g);
        }
    }

    // The ordinary ding has a search field in the title bar. Use its existing status line.
    private void preparationHint(GuiGraphics g, String text) {
        g.drawString(font, text, leftPos + 10, topPos + 130, INK, false);
    }

    private void guidePreparation(GuiGraphics g) {
        if (!menu.input().isEmpty()) {
            guideSlot(g, 0);
            preparationHint(g, "取出镐坯，送到加热窑");
            return;
        }
        var rules = WorkshopRules.get();
        int target = rules.crafts().indexOf(rules.craft(FirstCraft.PICKAXE.id));
        if (!matches.contains(target)) {
            CraftCues.mark(g, search);
            preparationHint(g, "搜索「精铁镐」");
        } else if (currentRecipe() != target) {
            CraftCues.mark(g, currentRecipe() < target ? next : previous);
            preparationHint(g, "翻到精铁镐的器谱");
        } else {
            var recipe = ForgingRules.get().recipe(FirstCraft.PICKAXE.id).orElseThrow();
            for (var cost : rules.blankCosts(recipe).entrySet()) {
                var available = ForgingIngredients.available(cost.getKey(), minecraft.player.getInventory().items);
                if (available.compareTo(java.math.BigInteger.valueOf(cost.getValue())) < 0) {
                    preparationHint(g, "起坯还缺" + ForgingIngredients.description(cost.getKey()).getString()
                            + " ×" + (cost.getValue() - available.intValue()));
                    return;
                }
            }
            CraftCues.mark(g, first);
            preparationHint(g, menu.status() == 5 ? "材料不足，鼠标移到按钮上查看用量" : "点「起坯」手工锻打，或点「开炉」自动制作");
        }
    }

    private void guideKiln(GuiGraphics g) {
        var piece = CraftGuidance.pickaxe(menu.input());
        if (piece == null) {
            guideSlot(g, 0);
            guide(g, "把镐坯放进加热窑", ModItems.HEATING_KILN.get().getDefaultInstance());
        } else if (piece.stage() >= 3) {
            guideSlot(g, 0);
            guide(g, piece.stage() == 3 ? "取出镐坯，送回锻器台精磨" : "取出镐坯，送到组装台", menu.input());
        } else if (piece.stage() < 2 && menu.heat() >= FoundryRules.get().heat().minimum()
                && (menu.heat() >= FoundryRules.get().heat().ideal() || menu.fuel() == 0)) {
            if (ClientFirstCrafts.hint().step() == CraftHint.Step.TRANSFER)
                guide(g, "关掉面板，持锤右键旁边的锻器台", ModItems.FORGING_HAMMER.get().getDefaultInstance());
            else {
                guideSlot(g, 0);
                guide(g, "取出热坯，放到锻器台上", menu.input());
            }
        } else if (menu.fuel() <= 0 && menu.material().isEmpty()) {
            guideIngredient(g, 1, Items.COAL.getDefaultInstance(), HeatingKilnBlockEntity::isFuel, 1, "燃料");
        } else {
            guide(g, piece.stage() == 2 ? "等镐坯回火" : "等镐坯烧热", menu.input());
        }
    }

    private void guideAssembly(GuiGraphics g) {
        var piece = CraftGuidance.pickaxe(menu.input());
        if (piece == null || piece.stage() != 4) {
            guideSlot(g, 0);
            guide(g, piece == null ? "放入精磨好的镐坯" : "先把镐坯加工到精磨", menu.input());
        } else if (menu.material().isEmpty()) {
            var wood = ModItems.FOUNDRY_ITEMS.get("wood_handle").get().getDefaultInstance();
            guideIngredient(g, 1, wood, s -> s.getItem() instanceof FoundryMaterialItem h && !h.flame(), 1, "柄材");
        } else if (first.active) {
            CraftCues.mark(g, first);
            guide(g, "点夹具装上镐柄", FirstCraft.PICKAXE.product().getDefaultInstance());
        } else {
            guideSlot(g, 1);
            guide(g, assemblyStatus(AssemblyPlan.prepare(menu.input(), menu.material(), 1).reason()), menu.material());
        }
    }
}
