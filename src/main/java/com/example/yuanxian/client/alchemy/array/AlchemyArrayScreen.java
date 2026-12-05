package com.example.yuanxian.client.alchemy.array;

import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.alchemy.PillQuality;
import com.example.yuanxian.alchemy.array.*;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Cell;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Role;
import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Tier;
import com.example.yuanxian.client.alchemy.RecipeText;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.client.workstation.WorkstationScreen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.*;

public final class AlchemyArrayScreen extends WorkstationScreen<AlchemyArrayMenu> {
    private static final int INK = 0xFF352E29, PANEL = 0xFF303D32, COPPER = 0xFF907650;
    private static final int PAPER = 0xFFE6D8B7,
            MUTED = 0xFF685D50,
            GOLD = 0xFF936139,
            ALERT = 0xFF983F2D;
    private static final String[] LANES = {"甲", "乙"};
    private static final String[] OUTLETS = {"总出丹口", "左分丹盘", "右分丹盘"};
    private static final String[] BLUEPRINT_NAMES = {"青铜", "回焰", "凝露"};
    private static final String[] STATUS = {
        "请选择丹方",
        "待补药材",
        "待补灵石",
        "成品槽已满，等待取丹",
        "正在炼制",
        "等待启动",
        "青铜炉阵缺件，已暂停",
        "本批炼完后停炉",
        "炉体等级不足，等待修复"
    };

    private enum Tab {
        FURNACE,
        RECIPES,
        BLUEPRINT,
        SORTING
    }

    private final List<MachineControl> recipeButtons = new ArrayList<>();
    private final List<ItemStack> icons =
            AlchemyRules.get().recipes().stream()
                    .map(
                            r ->
                                    net.minecraft.core.registries.BuiltInRegistries.ITEM
                                            .get(
                                                    net.minecraft.resources.ResourceLocation.parse(
                                                            r.output()))
                                            .getDefaultInstance())
                    .toList();
    private final Button[] laneButtons = new Button[2],
            quotas = new Button[4],
            routes = new Button[4];
    private Button start, previousPage, nextPage, tierWheel, layerWheel;
    private Tab tab = Tab.FURNACE;
    private Tier blueprintTier = Tier.BRONZE;
    private int lane, layer, page;

    public AlchemyArrayScreen(AlchemyArrayMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = AlchemyArrayMenu.WIDTH;
        imageHeight = AlchemyArrayMenu.HEIGHT;
    }

    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private void toggle(Tab page) {
        tab = tab == page ? Tab.FURNACE : page;
        if (tab == Tab.BLUEPRINT && menu.formed() && blueprintTier != menu.tier()) {
            blueprintTier = menu.tier();
            layer = 0;
        }
        updateButtons();
    }

    @Override
    protected void init() {
        super.init();
        recipeButtons.clear();
        control(Part.BOOK, 220, 3, 22, 18, Component.literal("丹方册"), b -> toggle(Tab.RECIPES));
        control(Part.RUNE, 252, 3, 22, 18, Component.literal("阵图"), b -> toggle(Tab.BLUEPRINT));
        control(Part.GEAR, 284, 3, 22, 18, Component.literal("分丹设置"), b -> toggle(Tab.SORTING));
        for (int i = 0; i < 2; i++) {
            int n = i;
            laneButtons[i] =
                    control(
                            Part.SLIP,
                            9 + i * 50,
                            26,
                            49,
                            17,
                            Component.literal("胆" + LANES[i]),
                            b -> {
                                lane = n;
                                page = 0;
                                updateButtons();
                            });
        }
        for (int i = 0; i < icons.size(); i++) {
            int n = i;
            var recipe = AlchemyRules.get().recipes().get(i);
            var choice =
                    control(
                                    Part.SLIP,
                                    10,
                                    48,
                                    19,
                                    19,
                                    icons.get(i).getHoverName(),
                                    b -> {
                                        send(
                                                (lane == 0
                                                                ? AlchemyArrayMenu.FIRST_RECIPE
                                                                : AlchemyArrayMenu.SECOND_RECIPE)
                                                        + n);
                                    })
                            .item(() -> icons.get(n));
            choice.setTooltip(
                    Tooltip.create(
                            icons.get(i)
                                    .getHoverName()
                                    .copy()
                                    .append("\n")
                                    .append(RecipeText.tooltip(recipe))
                                    .append(
                                            "\n所需炉阵 "
                                                    + tierName(
                                                            AlchemyArrayRules.get()
                                                                    .tier(recipe.id())))));
            recipeButtons.add(choice);
        }
        previousPage = control(Part.LEFT, 12, 115, 18, 17, Component.literal("上一页"), b -> page--);
        nextPage = control(Part.RIGHT, 85, 115, 18, 17, Component.literal("下一页"), b -> page++);
        tierWheel =
                control(
                        Part.WHEEL,
                        9,
                        26,
                        53,
                        18,
                        Component.empty(),
                        b -> {
                            blueprintTier = Tier.values()[1 + blueprintTier.ordinal() % 3];
                            layer = 0;
                            updateButtons();
                        });
        layerWheel =
                control(
                        Part.WHEEL,
                        62,
                        26,
                        48,
                        18,
                        Component.empty(),
                        b -> {
                            layer = layer >= AlchemyArrayRules.get().height(blueprintTier) ? -1 : layer + 1;
                        });
        for (int i = 0; i < 4; i++) {
            int n = i;
            boolean down = i % 2 == 0;
            quotas[i] =
                    control(
                            down ? Part.LEFT : Part.RIGHT,
                            down ? 124 : 162,
                            i < 2 ? 57 : 94,
                            16,
                            13,
                            Component.literal((down ? "减少" : "增加") + "药胆" + LANES[i / 2] + "轮炼批数"),
                            b -> send(AlchemyArrayMenu.QUOTA + n));
            routes[i] =
                    control(
                            Part.WHEEL,
                            10,
                            43 + i * 21,
                            98,
                            18,
                            Component.empty(),
                            b -> send(AlchemyArrayMenu.ROUTE + n));
        }
        start =
                control(
                        Part.FIRE,
                        190,
                        64,
                        53,
                        45,
                        Component.literal("启动连续炼制"),
                        b -> send(menu.enabled() ? AlchemyArrayMenu.STOP : AlchemyArrayMenu.START));
        updateButtons();
    }

    private void updateButtons() {
        if (start == null) return;
        if (!menu.showSecondLane()) lane = 0;
        boolean adjust = !menu.active() && !menu.enabled(),
                expanded = menu.tier().supports(Tier.RETURN_FLAME);
        int count = 0;
        for (int i = 0; i < icons.size(); i++) if (menu.knows(i)) count++;
        page = Math.clamp(page, 0, Math.max(0, (count - 1) / 15));
        for (int i = 0; i < 2; i++) {
            laneButtons[i].visible = tab == Tab.RECIPES && menu.showSecondLane();
            laneButtons[i].active = i != lane;
        }
        int row = 0;
        for (int i = 0; i < icons.size(); i++) {
            var choice = recipeButtons.get(i);
            boolean known = menu.knows(i);
            var tier = AlchemyArrayRules.get().tier(AlchemyRules.get().recipes().get(i).id());
            choice.visible = tab == Tab.RECIPES && known && row / 15 == page;
            choice.active =
                    adjust
                            && (lane == 0 || expanded)
                            && (tier == Tier.BRONZE || menu.tier().supports(tier));
            if (choice.visible)
                choice.setPosition(
                        leftPos + 10 + (row % 5) * 19, topPos + 48 + (row % 15) / 5 * 20);
            if (known) row++;
        }
        previousPage.visible = nextPage.visible = tab == Tab.RECIPES && count > 15;
        previousPage.active = page > 0;
        nextPage.active = (page + 1) * 15 < count;
        tierWheel.visible = layerWheel.visible = tab == Tab.BLUEPRINT;
        if (tierWheel.visible) {
            tierWheel.setMessage(Component.literal(BLUEPRINT_NAMES[blueprintTier.ordinal() - 1]));
            var list =
                    Component.literal(
                            tierName(blueprintTier)
                                    + " · "
                                    + "完整用料");
            for (var entry : materials())
                list.append("\n")
                        .append(roleItem(entry.getKey()).getHoverName())
                        .append(" ×" + entry.getValue());
            tierWheel.setTooltip(Tooltip.create(list));
            layerWheel.setMessage(Component.literal(layer == -1 ? "地基下层" : "第 " + (layer + 1) + " 层"));
        }
        for (int i = 0; i < 4; i++) {
            int which = i / 2, v = menu.quota(which);
            quotas[i].visible = tab == Tab.RECIPES && menu.showSecondLane();
            quotas[i].active =
                    adjust
                            && (i % 2 == 0
                                    ? v > (which == 0 ? 1 : 0) && (expanded || which == 1)
                                    : expanded
                                            && v < AlchemyArrayMenu.MAX_BATCHES
                                            && (which == 0 || menu.selectedRecipe(1) >= 0));
            routes[i].visible = tab == Tab.SORTING;
            routes[i].active = menu.tier() == Tier.CONDENSING;
            routes[i].setMessage(
                    PillQuality.name(i + 1).copy().append(" " + OUTLETS[menu.route(i + 1)]));
        }
        start.active =
                menu.enabled()
                        || adjust
                                && menu.status() == 5
                                && canBrew(menu.selectedRecipe(0))
                                && (menu.quota(1) == 0
                                        || expanded && canBrew(menu.selectedRecipe(1)));
        start.setMessage(Component.literal(menu.enabled() ? "停止后续批次" : "启动连续炼制"));
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 256 && tab != Tab.FURNACE) {
            tab = Tab.FURNACE;
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private boolean canBrew(int index) {
        return menu.knows(index)
                && menu.tier()
                        .supports(
                                AlchemyArrayRules.get()
                                        .tier(AlchemyRules.get().recipes().get(index).id()));
    }

    private Component pillName(int index) {
        return RecipeText.name(AlchemyRules.get().recipes().get(index));
    }

    private static String tierName(Tier tier) {
        return switch (tier) {
            case NONE -> "未成型";
            case BRONZE -> "青铜丹炉阵";
            case RETURN_FLAME -> "回焰丹炉";
            case CONDENSING -> "凝露丹炉";
        };
    }

    @Override
    protected void renderStation(GuiGraphics g, float dt, int mx, int my) {
        int x = leftPos, y = topPos;
        casing(g, Face.BRONZE);
        MachineArt.face(g, tab == Tab.FURNACE ? Face.CLAY : Face.PAPER, x + 6, y + 24, 105, 118);
        if (tab == Tab.BLUEPRINT) drawBlueprint(g);
        else if (tab == Tab.FURNACE) {
            MachineArt.part(g, Part.RETORT, x + 14, y + 43, 60, menu.active());
            int which = menu.active() ? menu.lane() : lane;
            int selected = menu.selectedRecipe(which);
            if (selected >= 0) MachineArt.item(g, icons.get(selected), x + 72, y + 59, 25);
        }
        MachineArt.bevel(
                g, x + 178, y + 47, 68, 4, MachineArt.WELL, MachineArt.LIGHT, MachineArt.EDGE);
        MachineArt.trough(
                g, x + 121, y + 112, 174, 6, menu.progress(), menu.duration(), MachineArt.HEAT);
        sockets(g);
    }

    private void line(GuiGraphics g, String text, int x, int y, int w, int ink) {
        g.drawString(font, font.plainSubstrByWidth(text, w), x, y, ink, false);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        line(g, menu.formed() ? tierName(menu.tier()) : "丹炉阵未成型", 10, 8, 172, INK);
        line(g, menu.showSecondLane() ? "药胆甲" : "药材", 124, 27, 62, MUTED);
        line(g, "灵石", 203, 27, 37, MUTED);
        line(g, "出丹", 253, 27, 42, MUTED);
        if (menu.showSecondLane()) line(g, "药胆乙", 124, 65, 60, MUTED);
        if (quotas[0].visible) {
            g.drawCenteredString(font, Integer.toString(menu.quota(0)), 151, 59, INK);
            g.drawCenteredString(font, Integer.toString(menu.quota(1)), 151, 96, INK);
        }
        String status = STATUS[Math.clamp(menu.status(), 0, STATUS.length - 1)];
        if (menu.active() && menu.duration() > 0)
            status += " " + Math.clamp(100 * menu.progress() / menu.duration(), 0, 100) + "%";
        if (menu.quota(1) > 0)
            status =
                    "药胆"
                            + LANES[menu.lane()]
                            + " "
                            + (menu.completed() + 1)
                            + "/"
                            + menu.quota(menu.lane())
                            + "  "
                            + status;
        line(g, status, 121, 126, 186, menu.status() == 3 || menu.status() >= 6 ? ALERT : INK);
        if (tab == Tab.FURNACE) {
            int selected = menu.selectedRecipe(menu.active() ? menu.lane() : lane);
            if (selected >= 0) {
                line(g, icons.get(selected).getHoverName().getString(), 12, 105, 92, INK);
                line(
                        g,
                        "每炉灵石 " + AlchemyRules.get().recipes().get(selected).fuelCount(),
                        12,
                        119,
                        90,
                        MUTED);
            } else line(g, "未装丹方", 19, 111, 80, MUTED);
            if (menu.successes() + menu.failures() > 0)
                line(g, "上炉成 " + menu.successes() + " 败 " + menu.failures(), 235, 91, 72, MUTED);
        } else if (tab == Tab.RECIPES) {
            if (!menu.showSecondLane()) line(g, "已学丹方", 12, 31, 89, INK);
            if (recipeButtons.stream().noneMatch(b -> b.visible))
                g.drawWordWrap(font, Component.literal("使用丹方后可在此选方。"), 12, 55, 91, MUTED);
            if (previousPage.visible)
                g.drawCenteredString(font, Integer.toString(page + 1), 55, 119, INK);
        } else if (tab == Tab.SORTING) {
            line(g, "分丹盘", 12, 29, 90, INK);
            if (menu.tier() != Tier.CONDENSING) line(g, "需凝露丹炉", 12, 129, 93, ALERT);
        } else {
            var bad = mismatch();
            String hint =
                    menu.mismatchCount(blueprintTier) == 0
                            ? "阵图吻合"
                            : bad == null
                                    ? "相邻炉阵占用"
                                    : "缺件 "
                                            + menu.mismatchCount(blueprintTier)
                                            + " 处 "
                                            + coordinates(world(bad));
            line(g, hint, 121, 139, 185, ALERT);
        }
    }

    private int gridSize() {
        return 2 * AlchemyArrayRules.get().radius(blueprintTier) + 1;
    }

    private int cellSize() { return 77 / gridSize(); }

    private int cellX(Cell cell) {
        int size = gridSize();
        return leftPos + 53 - size * cellSize() / 2 + (size / 2 - cell.x()) * cellSize();
    }

    private int cellY(Cell cell) {
        return topPos + 48 + (gridSize() - 1 - cell.z()) * cellSize();
    }

    private void drawBlueprint(GuiGraphics g) {
        var rules = AlchemyArrayRules.get();
        Cell mismatch = mismatch();
        int size = cellSize();
        for (var cell : rules.cells(blueprintTier)) {
            if (cell.y() != layer) continue;
            int x = cellX(cell), y = cellY(cell);
            int border = cell.equals(mismatch) ? ALERT : cell.modular() ? GOLD : 0xFF53665A;
            g.fill(x, y, x + size, y + size, border);
            g.fill(x + 1, y + 1, x + size - 1, y + size - 1, 0xFF17241D);
            if (cell.role() == Role.AIR) {
                g.fill(x + size / 2, y + size / 2, x + size / 2 + 1, y + size / 2 + 1, MUTED);
            } else {
                g.pose().pushPose();
                g.pose().translate(x + 1, y + 1, 0);
                float scale = (size - 2) / 16f;
                g.pose().scale(scale, scale, 1f);
                g.renderItem(roleItem(cell.role()), 0, 0);
                g.pose().popPose();
            }
        }
        g.drawString(font, "↓ 炉前 · " + direction(menu.facing()), leftPos + 20, topPos + 131, INK, false);
    }

    private List<Map.Entry<Role, Integer>> materials() {
        var counts = new EnumMap<Role, Integer>(Role.class);
        for (var cell : AlchemyArrayRules.get().cells(blueprintTier))
            if (cell.role() != Role.AIR) counts.merge(cell.role(), 1, Integer::sum);
        return List.copyOf(counts.entrySet());
    }

    private Cell mismatch() {
        int i = menu.mismatchIndex(blueprintTier);
        var cells = AlchemyArrayRules.get().cells(blueprintTier);
        return i >= 0 && i < cells.size() ? cells.get(i) : null;
    }

    private BlockPos world(Cell cell) {
        return AlchemyArrayPattern.worldPos(menu.controllerPos(), menu.facing(), cell);
    }

    private static String coordinates(BlockPos pos) {
        return "(" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + ")";
    }

    private static String direction(Direction direction) {
        return switch (direction) {
            case NORTH -> "北";
            case SOUTH -> "南";
            case EAST -> "东";
            case WEST -> "西";
            default -> "?";
        };
    }

    private static ItemStack roleItem(Role role) {
        return new ItemStack(AlchemyArrayContent.PARTS.get(role).get());
    }

    private static Component roleName(Role role) {
        return role == Role.AIR ? Component.literal("留空") : roleItem(role).getHoverName();
    }

    private String installation(Cell cell) {
        return switch (cell.role()) {
            case AIR -> "此格留空";
            case INPUT, FUEL ->
                    "接口朝"
                            + direction(AlchemyArrayPattern.outward(menu.facing(), cell))
                            + "，从炉外接入漏斗";
            case RETORT ->
                    "药胆"
                            + (cell.x() > 0 ? "甲" : "乙")
                            + "，接口朝"
                            + direction(AlchemyArrayPattern.outward(menu.facing(), cell));
            case OUTPUT, SORTING_TRAY ->
                    "接口朝"
                            + direction(AlchemyArrayPattern.outward(menu.facing(), cell))
                            + "，下方可装取丹漏斗";
            case CONTROLLER -> "炉心正面朝" + direction(menu.facing());
            case CASING -> "炉壁朝向不限";
            case VENT, RETURN_PIPE, CONDENSER -> cell.modular()
                    ? "舱面朝" + direction(AlchemyArrayPattern.outward(menu.facing(), cell))
                    : "固定炉身构件，朝向不限";
        };
    }

    private void blueprintTooltip(GuiGraphics g, int mx, int my) {
        for (var cell : AlchemyArrayRules.get().cells(blueprintTier)) {
            if (cell.y() == layer
                    && inside(mx, my, cellX(cell), cellY(cell), cellSize(), cellSize())) {
                var details = new ArrayList<>(List.of(roleName(cell.role()),
                        Component.literal("世界坐标 " + coordinates(world(cell))),
                        Component.literal(installation(cell))));
                if (cell.modular()) details.add(Component.literal("可用炉壁封住此舱位"));
                g.renderComponentTooltip(font, details, mx, my);
                return;
            }
        }
    }

    private static boolean inside(int mx, int my, int x, int y, int width, int height) {
        return mx >= x && mx < x + width && my >= y && my < y + height;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        updateButtons();
        super.render(g, mouseX, mouseY, delta);
        renderTooltip(g, mouseX, mouseY);
        if (tab == Tab.BLUEPRINT) blueprintTooltip(g, mouseX, mouseY);
    }
}
