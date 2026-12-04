package com.example.yuanxian.client.enchanting;

import static com.example.yuanxian.enchanting.EnchantingMenu.*;
import static com.example.yuanxian.enchanting.EnchantingRules.RULES;

import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.enchanting.EnchantingMenu;
import com.example.yuanxian.enchanting.EnchantingRules;
import com.example.yuanxian.enchanting.RuneStorage;
import com.mojang.math.Axis;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public final class EnchantingScreen extends WorkstationScreen<EnchantingMenu> {
    private static final int INK = 0xff273b35;
    private static final int MUTED = 0xff605b4b;
    private static final int PAPER = 0xffe5dbc1;
    private static final int GOLD = 0xffa98d59;
    private static final int FULL_LIGHT = 0xF000F0;
    private final List<Control> controls = new ArrayList<>();
    private static final int RUNES_PER_PAGE = 6;
    private final List<Button> catalogue = new ArrayList<>();
    private final ItemStack tableIcon = Items.ENCHANTING_TABLE.getDefaultInstance();
    private final ItemStack bookIcon = Items.ENCHANTED_BOOK.getDefaultInstance();
    private final List<ItemStack> stoneIcons =
            RULES.stones().stream()
                    .map(
                            stone ->
                                    BuiltInRegistries.ITEM
                                            .get(EnchantingRules.id(stone.id()))
                                            .getDefaultInstance())
                    .toList();
    private Mode layout;
    private boolean choosing, adjusting;
    private static final int CHOOSE = -1;
    private int runePage;

    private record Control(
            Button widget, Supplier<String> caption, BooleanSupplier active, int action) {}

    public EnchantingScreen(EnchantingMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = WIDTH;
        imageHeight = HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        layout = menu.mode();
        controls.clear();
        catalogue.clear();
        choosing = false;
        adjusting = false;
        if (layout != Mode.STONE)
            control(
                    Part.GEAR,
                    279,
                    3,
                    20,
                    18,
                    Component.literal("刻台设置"),
                    b -> {
                        adjusting = !adjusting;
                        choosing = false;
                    });
        switch (layout) {
            case TABLE, SEAL -> table();
            case LIBRARY -> library();
            case STONE -> stone();
        }
        if (layout != Mode.STONE) catalogue();
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private void button(
            int x,
            int y,
            int width,
            Supplier<String> caption,
            int action,
            BooleanSupplier enabled,
            String tooltip) {
        boolean face =
                (layout == Mode.TABLE || layout == Mode.SEAL) && action == DRAW
                        || layout == Mode.STONE && action == WRITE
                        || layout == Mode.LIBRARY && action == PRINT;
        Button button;
        if (face) {
            button =
                    new MachineControl(
                            leftPos + 10,
                            topPos + 31,
                            113,
                            64,
                            Part.SEAL,
                            Component.literal(caption.get()),
                            b -> send(action)) {
                        @Override
                        protected void renderWidget(GuiGraphics g, int mx, int my, float dt) {
                            if (isHoveredOrFocused())
                                MachineArt.mark(
                                        g,
                                        getX() + 2,
                                        getY() + 2,
                                        getWidth() - 4,
                                        getHeight() - 4,
                                        MachineArt.COPPER);
                        }
                    };
        } else {
            Part part =
                    switch (action) {
                        case PREVIOUS, LEVEL_DOWN, DRAFT_DOWN -> Part.LEFT;
                        case NEXT, LEVEL_UP, DRAFT_UP -> Part.RIGHT;
                        case WRITE -> Part.BRUSH;
                        case XP -> Part.RUNE;
                        case DEPOSIT -> Part.BOOK;
                        case UPGRADE -> Part.HAMMER;
                        case WASH, RESET -> Part.BACK;
                        case REPLACE -> Part.SHUTTLE;
                        case LOAD_SLIP, SAVE_SLIP -> Part.SLIP;
                        case TREASURE, FOCUS, PRESET -> Part.WHEEL;
                        default ->
                                action >= LOWER
                                        ? Part.LEFT
                                        : action >= HOLD
                                                ? Part.SEAL
                                                : action >= RAISE ? Part.RIGHT : Part.RUNE;
                    };
            if (layout == Mode.TABLE && (action == PREVIOUS || action == NEXT)) y = 40;
            if (layout == Mode.TABLE && (action == FOCUS || action == UPGRADE || action == WASH))
                y = 80;
            if (layout == Mode.SEAL && (action == UPGRADE || action == WASH)) {
                x = action == UPGRADE ? 140 : 216;
                y = 75;
                width = 68;
            }
            if (layout == Mode.SEAL && action == TREASURE) {
                x = 139;
                y = 100;
                width = 148;
            }
            button =
                    new EngravedButton(
                            leftPos + x,
                            topPos + y,
                            width,
                            15,
                            part,
                            Component.literal(caption.get()),
                            b -> send(action));
        }
        if (!tooltip.isEmpty()) button.setTooltip(Tooltip.create(Component.literal(tooltip)));
        controls.add(new Control(addRenderableWidget(button), caption, enabled, action));
    }

    private void button(
            int x, int y, int width, String caption, int action, BooleanSupplier enabled) {
        button(x, y, width, () -> caption, action, enabled, "");
    }

    private void table() {
        boolean seal = layout == Mode.SEAL;
        for (int i = 0; i < (seal ? MAX_DRAW_ROWS : 4); i++) {
            final int row = i;
            int y = seal ? 33 + 16 * i : 35 + 17 * i;
            button(
                    136,
                    y,
                    91,
                    () -> candidate(row),
                    SELECT + i,
                    () -> menu.level(row) > 0,
                    "选中这条附魔");
            button(229, y, 14, "−", LOWER + i, () -> menu.level(row) > 1);
            button(243, y, 14, "＋", RAISE + i, () -> menu.level(row) > 0);
            if (seal)
                button(
                        257,
                        y,
                        39,
                        () -> menu.heldIndex() == row && menu.canHold() ? "已锁" : "锁定",
                        HOLD + i,
                        () -> menu.level(row) > 0 && menu.canHold(),
                        "阵力达到 " + RULES.lock_strength() + " 时可锁定一条。续抽会保留它和选定的等级。");
        }
        if (seal) {
            button(
                    136,
                    131,
                    61,
                    () -> "抽取 " + menu.price() + menu.priceGrade(),
                    DRAW,
                    () -> menu.formed() && !menu.input().isEmpty(),
                    "每次抽取按阵力消耗对应品级的灵石，可从灵石袋支付。");
            button(
                    199,
                    127,
                    48,
                    () -> menu.treasures() ? "宝藏 开" : "宝藏 关",
                    TREASURE,
                    menu::formed,
                    "开启后，适用的宝藏附魔加入候选，附带负面词条的概率升高。再抽一次即可采用当前设置。");
            button(
                    195,
                    127,
                    97,
                    () -> "刻写 " + menu.cost(),
                    WRITE,
                    () -> menu.mask() != 0,
                    "刻写消耗按钮所示的灵墨。");
            chooser(10, 131, 113);
            button(77, 111, 22, () -> "升", UPGRADE, () -> menu.existing() > 0, "将选中的已有附魔升一级。");
            button(101, 111, 22, () -> "洗", WASH, () -> menu.existing() > 0, "用灵墨洗去选中的已有附魔。");
            return;
        }
        button(136, 104, 48, "青金石", DRAW, () -> !menu.input().isEmpty());
        button(139, 104, 74, "经验 ×3", XP, () -> !menu.input().isEmpty());
        button(218, 104, 76, () -> "刻写 " + menu.cost() + "墨", WRITE, () -> menu.mask() != 0, "");
        button(136, 123, 16, "‹", PREVIOUS, () -> !menu.catalogue().isEmpty());
        button(279, 123, 16, "›", NEXT, () -> !menu.catalogue().isEmpty());
        chooser(123);
        button(
                136,
                136,
                51,
                () -> menu.preferred() ? "已定向" : "定向",
                FOCUS,
                menu::focused,
                "定向书架会提高这一词条的抽取权重");
        button(190, 136, 47, "升一级", UPGRADE, () -> menu.existing() > 0);
        button(240, 136, 55, "洗去", WASH, () -> menu.existing() > 0);
    }

    private void library() {
        button(136, 34, 16, "‹", PREVIOUS, () -> !menu.catalogue().isEmpty());
        button(279, 34, 16, "›", NEXT, () -> !menu.catalogue().isEmpty());
        chooser(34);
        button(136, 65, 17, "−", LEVEL_DOWN, () -> menu.targetLevel() > 1);
        button(174, 65, 17, "＋", LEVEL_UP, () -> menu.targetLevel() < menu.recorded());
        button(194, 65, 47, "印成书", PRINT, () -> menu.recorded() > 0);
        button(
                245,
                65,
                50,
                "收录书",
                DEPOSIT,
                () -> menu.input().is(net.minecraft.world.item.Items.ENCHANTED_BOOK));
        button(136, 99, 17, "−", DRAFT_DOWN, () -> menu.formed() && menu.draftLevel() > 0);
        button(
                174,
                99,
                17,
                "＋",
                DRAFT_UP,
                () ->
                        menu.formed()
                                && menu.draftLevel() < Math.max(menu.recorded(), menu.existing()));
        button(194, 99, 47, "还原", RESET, menu::formed);
        button(245, 99, 50, "换装", REPLACE, menu::feasible);
        button(136, 135, 53, () -> "配法 " + menu.preset(), PRESET, () -> true, "");
        button(193, 135, 49, "存玉简", SAVE_SLIP, menu::formed);
        button(246, 135, 49, "读玉简", LOAD_SLIP, menu::formed);
    }

    private void stone() {
        button(136, 35, 18, "‹", PREVIOUS, () -> true);
        button(277, 35, 18, "›", NEXT, () -> true);
        button(238, 103, 57, "开炉", WRITE, () -> !menu.input().isEmpty());
    }

    private void chooser(int y) {
        chooser(155, y, 120);
    }

    private void chooser(int x, int y, int width) {
        if (layout == Mode.TABLE) y = 40;
        if (layout == Mode.SEAL) {
            x = 139;
            y = 40;
            width = 149;
        }
        var button =
                new EngravedButton(
                        leftPos + x,
                        topPos + y,
                        width,
                        15,
                        Component.empty(),
                        b -> {
                            if (menu.catalogue().isEmpty()) return;
                            choosing = true;
                            runePage = menu.selection() / RUNES_PER_PAGE;
                        });
        button.setTooltip(Tooltip.create(Component.literal("选择附魔词条")));
        controls.add(
                new Control(
                        addRenderableWidget(button),
                        this::selectedRune,
                        () -> !menu.catalogue().isEmpty(),
                        CHOOSE));
    }

    private String selectedRune() {
        return menu.catalogue().isEmpty()
                ? ""
                : menu.current().value().description().getString()
                        + (layout != Mode.LIBRARY && menu.existing() > 0
                                ? " " + roman(menu.existing())
                                : "");
    }

    private void catalogue() {
        for (int i = 0; i < RUNES_PER_PAGE; i++) {
            int row = i;
            catalogue.add(
                    addRenderableWidget(
                            new EngravedButton(
                                    leftPos + 136,
                                    topPos + 33 + 17 * i,
                                    159,
                                    15,
                                    Component.empty(),
                                    button -> {
                                        int index = runePage * RUNES_PER_PAGE + row;
                                        if (index < menu.catalogue().size())
                                            send(CATALOGUE_SELECT + index);
                                        choosing = false;
                                    })));
        }
        catalogue.add(
                addRenderableWidget(
                        new EngravedButton(
                                leftPos + 136,
                                topPos + 136,
                                26,
                                15,
                                Component.literal("‹"),
                                b -> runePage = Math.max(0, runePage - 1))));
        catalogue.add(
                addRenderableWidget(
                        new EngravedButton(
                                leftPos + 165,
                                topPos + 136,
                                101,
                                15,
                                Component.literal("返回"),
                                b -> choosing = false)));
        catalogue.add(
                addRenderableWidget(
                        new EngravedButton(
                                leftPos + 269,
                                topPos + 136,
                                26,
                                15,
                                Component.literal("›"),
                                b -> {
                                    if ((runePage + 1) * RUNES_PER_PAGE < menu.catalogue().size())
                                        runePage++;
                                })));
        catalogue.forEach(button -> button.visible = false);
    }

    private String candidate(int index) {
        var candidates = RuneStorage.candidates(menu.input());
        if (index >= candidates.size() || menu.level(index) == 0) return "—";
        String id = candidates.get(index);
        var name =
                menu.catalogue().stream()
                        .filter(e -> e.unwrapKey().orElseThrow().location().toString().equals(id))
                        .findFirst()
                        .map(e -> e.value().description().getString())
                        .orElse(id);
        return ((menu.mask() & (1 << index)) != 0 ? "◆ " : "")
                + name
                + " "
                + roman(menu.level(index));
    }

    private static String roman(int level) {
        return switch (level) {
            case 0 -> "—";
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> Integer.toString(level);
        };
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (layout != menu.mode()) {
            clearWidgets();
            init();
        }
    }

    @Override
    protected void renderStation(GuiGraphics g, float partial, int mx, int my) {
        int x = leftPos, y = topPos;
        casing(
                g,
                layout == Mode.STONE
                        ? Face.BRONZE
                        : layout == Mode.LIBRARY ? Face.WOOD : Face.SLATE);
        MachineArt.face(g, Face.PAPER, x + 132, y + 27, 166, workHeight() - 30);
        MachineArt.bevel(g, x + 10, y + 30, 113, 65, 0xFFA4A0A3, 0xFF776F75, MachineArt.LIGHT);
        for (var slot : stationSlots)
            if (visibleSlot(slot.index)) MachineArt.socket(g, x + slot.x, y + slot.y);
        scene(g, x, y, partial);
        if (choosing) {
            MachineArt.face(g, Face.PAPER, x + 132, y + 27, 166, workHeight() - 30);
        }
    }

    private boolean visibleSlot(int slot) {
        return switch (layout) {
            case TABLE -> slot <= 2;
            case SEAL -> slot <= 1;
            case STONE -> slot == 0 || slot == 4;
            case LIBRARY -> true;
        };
    }

    private void scene(GuiGraphics g, int x, int y, float partial) {
        if (minecraft == null || minecraft.level == null) return;
        float time = minecraft.level.getGameTime() % 72000 + partial;
        if (layout == Mode.TABLE) {
            MachineArt.item(g, tableIcon, x + 40, y + 45, 52);
            MachineArt.item(g, bookIcon, x + 54, y + 34, 23);
            return;
        }
        if (layout == Mode.STONE) {
            MachineArt.part(g, Part.CLAMP, x + 42, y + 53, 43, false);
            MachineArt.item(g, stoneIcons.get(menu.selection()), x + 49, y + 34, 33);
            return;
        }
        var pose = g.pose();
        g.enableScissor(x + 12, y + 33, x + 121, y + 93);
        pose.pushPose();
        pose.translate(x + 65, y + (layout == Mode.LIBRARY ? 84 : 73), 90);
        float scale = layout == Mode.LIBRARY ? 4.15f : 6.2f;
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(24));
        pose.mulPose(Axis.YP.rotationDegrees(time * .38f + 30));
        var buffers = g.bufferSource();
        if (layout == Mode.LIBRARY) {
            EnchantingRenderer.box(
                    pose, buffers, -4.8f, 0, -4.5f, 9.6f, 1.85f, 9, "slate", FULL_LIGHT);
            for (int side : new int[] {-1, 1})
                EnchantingRenderer.box(
                        pose,
                        buffers,
                        side * 3.55f - .3f,
                        1.85f,
                        -.35f,
                        .6f,
                        6.4f,
                        .7f,
                        "bronze",
                        FULL_LIGHT);
            EnchantingRenderer.library(pose, buffers, FULL_LIGHT, time);
        } else {
            CasketRenderer.render(
                    pose, buffers, FULL_LIGHT, menu.mask() == 0 ? 1 : 2, 1, List.of(), -1);
        }
        g.flush();
        pose.popPose();
        g.disableScissor();
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 10, 11, INK, false);
        String info =
                switch (layout) {
                    case TABLE -> "附魔强度 " + menu.strength();
                    case SEAL ->
                            (menu.formed() ? "成阵" : "未成阵")
                                    + "   阵力 "
                                    + menu.strength()
                                    + " / "
                                    + com.example.yuanxian.enchanting.SealRules.RULES.strength_cap()
                                    + (menu.formed() && menu.strength() >= RULES.double_strength()
                                            ? "   可同刻两条"
                                            : "");
                    case LIBRARY -> menu.formed() ? "阵枢已接通" : "藏纹匣 · 存取附魔书";
                    case STONE -> "普通炼器鼎";
                };
        print(g, info, 273 - font.width(info), 10, MUTED);
        String status = menu.status();
        status = font.plainSubstrByWidth(status, 119);
        print(g, status, 10, 142, MUTED);
        print(g, layout == Mode.STONE ? "阵材" : "器物", 24, 100, MUTED);
        if (layout != Mode.STONE) {
            print(g, "灵墨", 50, 100, MUTED);
            if (layout != Mode.SEAL)
                print(g, layout == Mode.LIBRARY ? "空书" : "青金石", 76, 100, MUTED);
        }
        if (adjusting && !choosing && layout != Mode.LIBRARY) print(g, "刻台设置", 140, 29, MUTED);
        if (layout == Mode.SEAL && !choosing) {
            var curse = menu.negative();
            String warning =
                    curse == null
                            ? "下次负面概率 " + menu.risk() + "%"
                            : "本轮附带 " + curse.value().description().getString();
            print(g, warning, 294 - font.width(warning), 142, curse == null ? MUTED : 0xff8a3b49);
        } else if (layout == Mode.LIBRARY) {
            print(g, "玉简", 102, 100, MUTED);
            print(g, "出书", 78, 138, MUTED);
            if (choosing) return;
            if (!adjusting) {
                print(g, "库存 " + menu.points() + "  收录 " + roman(menu.recorded()), 136, 52, INK);
                print(g, roman(menu.targetLevel()), 157, 69, INK);
            }
            if (!adjusting) return;
            print(
                    g,
                    "装备词条  " + roman(menu.existing()) + " → " + roman(menu.draftLevel()),
                    136,
                    85,
                    INK);
            print(g, roman(menu.draftLevel()), 157, 103, INK);
            print(
                    g,
                    "收回 " + menu.returned() + "  取用 " + menu.taken() + "  灵墨 " + menu.cost(),
                    136,
                    119,
                    MUTED);
        } else if (layout == Mode.STONE) {
            var stone = RULES.stones().get(menu.selection());
            var id = EnchantingRules.id(stone.id());
            print(
                    g,
                    Component.translatable("item." + id.getNamespace() + "." + id.getPath())
                            .getString(),
                    161,
                    39,
                    INK);
            print(g, "开放强度 " + stone.strength(), 136, 56, INK);
            print(
                    g,
                    "需炼气 " + stone.stage().substring(stone.stage().lastIndexOf('_') + 1) + " 层",
                    136,
                    69,
                    MUTED);
            print(g, "修为 " + stone.progress() + "   紫水晶 ×" + stone.count(), 136, 82, MUTED);
        }
    }

    private void print(GuiGraphics g, String text, int x, int y, int color) {
        g.drawString(font, text, x, y, color, false);
    }

    private boolean shown(int id) {
        if (choosing) return false;
        if (id >= SELECT && id < LOWER + MAX_DRAW_ROWS) {
            int row = (id - SELECT) % MAX_DRAW_ROWS;
            return !adjusting && menu.level(row) > 0;
        }
        if (layout == Mode.STONE) return true;
        if (layout == Mode.LIBRARY)
            return switch (id) {
                case DRAFT_DOWN, DRAFT_UP, RESET, REPLACE, PRESET, SAVE_SLIP, LOAD_SLIP ->
                        adjusting;
                default -> !adjusting;
            };
        return switch (id) {
            case CHOOSE, PREVIOUS, NEXT, FOCUS, UPGRADE, WASH, TREASURE -> adjusting;
            default -> !adjusting;
        };
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 256 && (choosing || adjusting)) {
            if (choosing) choosing = false;
            else adjusting = false;
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        for (var control : controls) {
            control.widget.setMessage(Component.literal(control.caption.get()));
            control.widget.visible = shown(control.action);
            control.widget.active = control.active.getAsBoolean();
        }
        for (int i = 0; i < catalogue.size(); i++) {
            var widget = catalogue.get(i);
            int index = runePage * RUNES_PER_PAGE + i;
            widget.visible = choosing && (i >= RUNES_PER_PAGE || index < menu.catalogue().size());
            if (i < RUNES_PER_PAGE && widget.visible)
                widget.setMessage(menu.catalogue().get(index).value().description());
        }
        super.render(g, mx, my, partial);
        renderTooltip(g, mx, my);
    }
}
