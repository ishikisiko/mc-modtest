package com.example.yuanxian.client.alchemy.array;

import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.alchemy.PillQuality;
import com.example.yuanxian.alchemy.array.*;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Cell;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Role;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Tier;
import com.example.yuanxian.client.alchemy.RecipeText;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class AlchemyArrayScreen extends AbstractContainerScreen<AlchemyArrayMenu> {
    private static final int INK = 0xFF232C27, PANEL = 0xFF303D32, COPPER = 0xFF907650;
    private static final int PAPER = 0xFFE6D8B7, MUTED = 0xFFBAC4AF, GOLD = 0xFFD7B66F, ALERT = 0xFFE6A17D;
    private static final String[] LANES = {"甲", "乙"};
    private static final String[] OUTLETS = {"总出丹口", "左分丹盘", "右分丹盘"};
    private static final String[] BLUEPRINT_NAMES = {"青铜", "回焰", "凝露"};
    private static final String[] STATUS = {"请选择丹方", "待补药材", "待补灵石", "成品槽已满，等待取丹",
            "正在炼制", "等待启动", "青铜炉阵缺件，已暂停", "本批炼完后停炉", "炉体等级不足，等待修复"};
    private static final int BLUEPRINT_CELL = 11;
    private enum Tab { RECIPES, BLUEPRINT, SORTING }

    private final List<Button> recipeButtons = new ArrayList<>();
    private final Button[] tabs = new Button[3], laneButtons = new Button[2], layerButtons = new Button[3],
            tierButtons = new Button[3], quotas = new Button[4], routes = new Button[4];
    private Button start, stop, previousPage, nextPage;
    private Tab tab = Tab.RECIPES;
    private Tier blueprintTier = Tier.BRONZE;
    private int lane, layer, page;

    public AlchemyArrayScreen(AlchemyArrayMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = AlchemyArrayMenu.WIDTH;
        imageHeight = AlchemyArrayMenu.HEIGHT;
        inventoryLabelX = 100;
        inventoryLabelY = 156;
    }

    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private Button button(String label, int x, int y, int width, int height, Button.OnPress onPress) {
        return addRenderableWidget(Button.builder(Component.literal(label), onPress)
                .bounds(leftPos + x, topPos + y, width, height).build());
    }

    @Override protected void init() {
        super.init();
        recipeButtons.clear();
        tabs[0] = button("丹方", 8, 24, 39, 17, b -> tab = Tab.RECIPES);
        tabs[1] = button("蓝图", 49, 24, 39, 17, b -> {
            if (tab != Tab.BLUEPRINT && menu.formed()) blueprintTier = menu.tier();
            tab = Tab.BLUEPRINT;
        });
        tabs[2] = button("分丹", 90, 24, 39, 17, b -> tab = Tab.SORTING);
        for (int i = 0; i < 2; i++) {
            final int index = i;
            laneButtons[i] = button("药胆" + LANES[i], 8 + 62*i, 45, 59, 17, b -> lane = index);
            laneButtons[i].setTooltip(Tooltip.create(Component.literal(i == 0
                    ? "炉前左侧药胆和原进药口共用这一组药槽。" : "炉前右侧药胆连接这一组药槽。")));
        }
        var recipes = AlchemyRules.get().recipes();
        for (int i = 0; i < recipes.size(); i++) {
            final int index = i;
            var recipe = recipes.get(i);
            var b = button("", 8, 66, 121, 18,
                    ignored -> send((lane == 0 ? AlchemyArrayMenu.FIRST_RECIPE : AlchemyArrayMenu.SECOND_RECIPE) + index));
            Tier required = AlchemyArrayRules.get().tier(recipe.id());
            b.setTooltip(Tooltip.create(RecipeText.tooltip(recipe).copy()
                    .append(Component.literal("\n炉阵要求 " + tierName(required)))));
            recipeButtons.add(b);
        }
        previousPage = button("上一页", 8, 126, 58, 17, b -> page = Math.max(0, page - 1));
        nextPage = button("下一页", 71, 126, 58, 17, b -> page++);
        String[] layers = {"底层", "中层", "顶层"};
        for (int i = 0; i < layers.length; i++) {
            final int index = i;
            tierButtons[i] = button(BLUEPRINT_NAMES[i], 8 + i*41, 45, 39, 14,
                    b -> blueprintTier = Tier.values()[index + 1]);
            layerButtons[i] = button(layers[i], 8 + i*41, 61, 39, 14, b -> layer = index - 1);
        }
        for (int i = 0; i < quotas.length; i++) {
            final int offset = i;
            boolean decrease = i % 2 == 0;
            quotas[i] = button(decrease ? "−" : "+", decrease ? 219 : 254, i < 2 ? 60 : 80, 14, 16,
                    b -> send(AlchemyArrayMenu.QUOTA + offset));
            quotas[i].setTooltip(Tooltip.create(Component.literal("调整药胆" + LANES[i / 2]
                    + "每轮炼制的批数。乙设为零时，甲使用单方连续炼制。")));
        }
        for (int i = 0; i < routes.length; i++) {
            final int index = i;
            routes[i] = button("", 8, 49 + i*22, 121, 18, b -> send(AlchemyArrayMenu.ROUTE + index));
        }
        start = button("启动连续炼制", 140, 139, 106, 16, b -> send(AlchemyArrayMenu.START));
        start.setTooltip(Tooltip.create(Component.literal("启动者须学会所有参与轮炼的丹方，且资质满足丹方要求。")));
        stop = button("停止后续批次", 252, 139, 106, 16, b -> send(AlchemyArrayMenu.STOP));
        stop.setTooltip(Tooltip.create(Component.literal("已经开炉的这一批会继续。炉体缺件或成品槽已满时，本批会暂停。")));
        updateButtons();
    }

    private void updateButtons() {
        if (start == null) return;
        for (int i = 0; i < tabs.length; i++) tabs[i].active = tab.ordinal() != i;
        if (!menu.showSecondLane()) lane = 0;
        boolean recipeTab = tab == Tab.RECIPES, blueprintTab = tab == Tab.BLUEPRINT, sortingTab = tab == Tab.SORTING;
        boolean adjustable = !menu.active() && !menu.enabled();
        boolean expanded = menu.tier().supports(Tier.RETURN_FLAME);
        for (int i = 0; i < laneButtons.length; i++) {
            laneButtons[i].visible = recipeTab && menu.showSecondLane();
            laneButtons[i].active = i != lane;
        }

        int count = 0;
        for (int i = 0; i < recipeButtons.size(); i++) if (menu.knows(i)) count++;
        page = Math.min(page, Math.max(0, (count - 1) / 3));
        previousPage.visible = nextPage.visible = recipeTab && count > 3;
        previousPage.active = page > 0;
        nextPage.active = (page + 1) * 3 < count;
        int row = 0;
        var recipes = AlchemyRules.get().recipes();
        for (int i = 0; i < recipes.size(); i++) {
            var b = recipeButtons.get(i);
            Tier required = AlchemyArrayRules.get().tier(recipes.get(i).id());
            b.visible = recipeTab && menu.knows(i) && row / 3 == page;
            b.active = adjustable && (lane == 0 || expanded)
                    && (required == Tier.BRONZE || menu.tier().supports(required));
            if (b.visible) {
                b.setY(topPos + 66 + (row % 3) * 19);
                b.setMessage(Component.literal(menu.selectedRecipe(lane) == i ? "✓ " : "").append(pillName(i)));
            }
            if (menu.knows(i)) row++;
        }
        for (int i = 0; i < tierButtons.length; i++) {
            tierButtons[i].visible = layerButtons[i].visible = blueprintTab;
            tierButtons[i].active = blueprintTier.ordinal() != i + 1;
            layerButtons[i].active = layer != i - 1;
        }
        for (int i = 0; i < quotas.length; i++) {
            int target = i / 2, value = menu.quota(target);
            quotas[i].visible = menu.showSecondLane();
            quotas[i].active = adjustable && (i % 2 == 0 ? value > (target == 0 ? 1 : 0) && (expanded || target == 1)
                    : expanded && value < AlchemyArrayMenu.MAX_BATCHES && (target == 0 || menu.selectedRecipe(1) >= 0));
        }
        for (int i = 0; i < routes.length; i++) {
            routes[i].visible = sortingTab;
            routes[i].active = menu.tier() == Tier.CONDENSING;
            routes[i].setMessage(PillQuality.name(i + 1).copy().append(" → " + OUTLETS[menu.route(i + 1)]));
        }

        start.active = adjustable && menu.status() == 5 && canBrew(menu.selectedRecipe(0))
                && (menu.quota(1) == 0 || (expanded && canBrew(menu.selectedRecipe(1))));
        start.setMessage(Component.literal(menu.enabled() ? "连续炼制已启用" : menu.active() ? "等待本批完成" : "启动连续炼制"));
        stop.active = menu.enabled();
    }

    private boolean canBrew(int index) {
        return menu.knows(index) && menu.tier().supports(
                AlchemyArrayRules.get().tier(AlchemyRules.get().recipes().get(index).id()));
    }

    private Component pillName(int index) { return RecipeText.name(AlchemyRules.get().recipes().get(index)); }

    private static String tierName(Tier tier) {
        return switch (tier) {
            case NONE -> "未成型";
            case BRONZE -> "青铜丹炉阵";
            case RETURN_FLAME -> "回焰丹炉";
            case CONDENSING -> "凝露丹炉";
        };
    }

    @Override protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.fill(x - 2, y - 2, x + imageWidth + 2, y + imageHeight + 2, COPPER);
        g.fill(x, y, x + imageWidth, y + imageHeight, INK);
        g.fill(x + 4, y + 21, x + 134, y + 157, PANEL);
        g.fill(x + 136, y + 21, x + imageWidth - 6, y + 158, PANEL);
        g.fill(x + 8, y + 19, x + imageWidth - 8, y + 20, COPPER);
        for (var slot : menu.slots) if (slot.isActive()) {
            g.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, COPPER);
            g.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, 0xFF141F18);
        }
        g.fill(x + 140, y + 99, x + 356, y + 103, 0xFF121D16);
        int progress = menu.duration() <= 0 ? 0 : Math.clamp(216 * menu.progress() / menu.duration(), 0, 216);
        g.fill(x + 140, y + 99, x + 140 + progress, y + 103, GOLD);
        if (tab == Tab.BLUEPRINT) drawBlueprint(g);
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, menu.formed() ? tierName(menu.tier()) : "丹炉阵未成型", 10, 8, PAPER, false);
        g.drawString(font, "炉面朝" + direction(menu.facing()), 283, 8, MUTED, false);
        g.drawString(font, menu.showSecondLane() ? "药胆甲" : "药材", 148, 27, MUTED, false);
        g.drawString(font, "灵石", 232, 27, MUTED, false);
        g.drawString(font, "成品", 276, 27, MUTED, false);
        if (menu.showSecondLane()) {
            g.drawString(font, "药胆乙", 148, 63, MUTED, false);
            g.drawCenteredString(font, Integer.toString(menu.quota(0)), 243, 64, PAPER);
            g.drawCenteredString(font, menu.quota(1) == 0 ? "停" : Integer.toString(menu.quota(1)), 243, 84, MUTED);
        }
        if (menu.aptitude() > 0) g.drawString(font, "授权资质 " + menu.aptitude(), 277, 64, MUTED, false);
        if (menu.successes() + menu.failures() > 0)
            g.drawString(font, "上炉成 " + menu.successes() + "  败 " + menu.failures(), 277, 84, MUTED, false);
        int status = Math.clamp(menu.status(), 0, STATUS.length - 1);
        String statusText = STATUS[status];
        if (menu.active() && menu.duration() > 0)
            statusText += " " + Math.clamp(100 * menu.progress() / menu.duration(), 0, 100) + "%";
        if (menu.quota(1) > 0)
            statusText = "药胆" + LANES[menu.lane()] + " " + (menu.completed() + 1) + "/" + menu.quota(menu.lane()) + "  " + statusText;
        g.drawString(font, statusText, 140, 107, status == 3 || status >= 6 ? ALERT : PAPER, false);

        if (tab == Tab.BLUEPRINT) {
            int missing = menu.mismatchCount(blueprintTier);
            Cell cell = mismatch();
            String text = missing == 0 ? tierName(blueprintTier) + "已成型"
                    : cell == null ? "有组件被相邻炉阵占用"
                    : "缺件或朝向错误 " + missing + " 处，首处 " + coordinates(world(cell));
            g.drawString(font, text, 140, 123, missing == 0 ? MUTED : ALERT, false);
        } else {
            int selected = menu.selectedRecipe(menu.lane());
            if (selected >= 0) {
                var recipe = AlchemyRules.get().recipes().get(selected);
                g.drawString(font, pillName(selected).copy().append("  每炉用灵石 " + recipe.fuelCount()),
                        140, 123, GOLD, false);
            }
        }
        if (tab == Tab.RECIPES && recipeButtons.stream().noneMatch(b -> b.visible))
            g.drawWordWrap(font, Component.literal("手持丹方使用，学会后可在此选择。"), 10, 69, 116, MUTED);
        if (tab == Tab.SORTING)
            g.drawWordWrap(font, Component.literal(menu.tier() == Tier.CONDENSING ? "点击品质，更换取丹口。"
                    : "凝露丹炉成型后可配置。"), 10, 138, 122, MUTED);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, MUTED, false);
    }

    private int cellX(Cell cell) { return leftPos + 30 + (3 - cell.x()) * BLUEPRINT_CELL; }
    private int cellY(Cell cell) { return topPos + 77 + (4 - cell.z()) * BLUEPRINT_CELL; }

    private void drawBlueprint(GuiGraphics g) {
        var rules = AlchemyArrayRules.get();
        Cell mismatch = mismatch();
        for (var cell : rules.cells(blueprintTier)) {
            if (cell.y() != layer) continue;
            int x = cellX(cell), y = cellY(cell);
            int border = cell.equals(mismatch) ? ALERT : rules.tier(cell) == blueprintTier ? GOLD : 0xFF53665A;
            g.fill(x, y, x + BLUEPRINT_CELL, y + BLUEPRINT_CELL, border);
            g.fill(x + 1, y + 1, x + BLUEPRINT_CELL - 1, y + BLUEPRINT_CELL - 1, 0xFF17241D);
            if (cell.role() == Role.AIR) {
                g.drawCenteredString(font, "·", x + 5, y + 2, MUTED);
            } else {
                g.pose().pushPose();
                g.pose().translate(x + 1, y + 1, 0);
                g.pose().scale(.5625f, .5625f, 1f);
                g.renderItem(roleItem(cell.role()), 0, 0);
                g.pose().popPose();
            }
        }
        g.drawString(font, "↓ 炉前", leftPos + 54, topPos + 157, GOLD, false);
        g.drawString(font, blueprintTier == Tier.BRONZE ? "基础材料" : "本次新增", leftPos + 8, topPos + 173, MUTED, false);
        var materials = materials();
        for (int i = 0; i < materials.size(); i++) {
            var entry = materials.get(i);
            int x = leftPos + 8 + i % 2 * 43, y = topPos + 188 + i / 2 * 18;
            g.renderItem(roleItem(entry.getKey()), x, y);
            g.drawString(font, "×" + entry.getValue(), x + 17, y + 4, PAPER, false);
        }
    }

    private List<Map.Entry<Role, Integer>> materials() {
        var counts = new EnumMap<Role, Integer>(Role.class);
        for (var cell : AlchemyArrayRules.get().additions(blueprintTier))
            if (cell.role() != Role.AIR) counts.merge(cell.role(), 1, Integer::sum);
        return List.copyOf(counts.entrySet());
    }

    private Cell mismatch() {
        int i = menu.mismatchIndex(blueprintTier);
        var cells = AlchemyArrayRules.get().allCells();
        return i >= 0 && i < cells.size() ? cells.get(i) : null;
    }

    private BlockPos world(Cell cell) { return AlchemyArrayPattern.worldPos(menu.controllerPos(), menu.facing(), cell); }
    private static String coordinates(BlockPos pos) { return "(" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + ")"; }

    private static String direction(Direction direction) {
        return switch (direction) { case NORTH -> "北"; case SOUTH -> "南"; case EAST -> "东"; case WEST -> "西"; default -> "?"; };
    }

    private static ItemStack roleItem(Role role) { return new ItemStack(AlchemyArrayContent.PARTS.get(role).get()); }
    private static Component roleName(Role role) {
        return role == Role.AIR ? Component.literal("留空") : roleItem(role).getHoverName();
    }

    private String installation(Cell cell) {
        return switch (cell.role()) {
            case AIR -> "中层中心留空";
            case VENT -> "炉壁围住顶层中央的排气盖";
            case INPUT, FUEL -> "接口朝" + direction(AlchemyArrayPattern.outward(menu.facing(), cell)) + "，从炉外接入漏斗";
            case RETORT -> "药胆" + (cell.x() > 0 ? "甲" : "乙") + "，接口朝" + direction(AlchemyArrayPattern.outward(menu.facing(), cell));
            case OUTPUT, SORTING_TRAY -> "接口朝" + direction(AlchemyArrayPattern.outward(menu.facing(), cell)) + "，下方可装取丹漏斗";
            case CONTROLLER -> "炉心正面朝" + direction(menu.facing());
            case CASING, RETURN_PIPE, CONDENSER -> "朝向不限";
        };
    }

    private void blueprintTooltip(GuiGraphics g, int mx, int my) {
        for (var cell : AlchemyArrayRules.get().cells(blueprintTier)) {
            if (cell.y() == layer && inside(mx, my, cellX(cell), cellY(cell), BLUEPRINT_CELL, BLUEPRINT_CELL)) {
                g.renderComponentTooltip(font, List.of(roleName(cell.role()),
                        Component.literal("世界坐标 " + coordinates(world(cell))), Component.literal(installation(cell))), mx, my);
                return;
            }
        }
        var materials = materials();
        for (int i = 0; i < materials.size(); i++) {
            if (inside(mx, my, leftPos + 8 + i % 2 * 43, topPos + 188 + i / 2 * 18, 42, 17)) {
                var entry = materials.get(i);
                g.renderComponentTooltip(font, List.of(roleName(entry.getKey()).copy().append(" ×" + entry.getValue())), mx, my);
                return;
            }
        }
    }

    private static boolean inside(int mx, int my, int x, int y, int width, int height) {
        return mx >= x && mx < x + width && my >= y && my < y + height;
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        updateButtons();
        super.render(g, mouseX, mouseY, delta);
        renderTooltip(g, mouseX, mouseY);
        if (tab == Tab.BLUEPRINT) blueprintTooltip(g, mouseX, mouseY);
    }
}
