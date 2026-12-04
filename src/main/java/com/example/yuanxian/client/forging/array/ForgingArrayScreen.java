package com.example.yuanxian.client.forging.array;

import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.forging.*;
import com.example.yuanxian.forging.array.*;
import com.example.yuanxian.forging.array.ForgingArrayRules.Tier;
import com.example.yuanxian.item.ModDataComponents;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.*;

/**
 * Compact Chinese blueprint and manual infusion screen. Structure and costs are never invented by
 * the UI.
 */
public final class ForgingArrayScreen extends WorkstationScreen<ForgingArrayMenu> {
    private static final int PAPER = 0xFFE0D6BB,
            INK = 0xFF343C35,
            GOLD = 0xFF82643B,
            JADE = 0xFF905838,
            MUTED = 0xFF716E60;
    private static final String[] ROLE_NAMES = {
        "留空", "阵枢", "阵基", "鼎壁", "炉心", "阵柱", "导火角座", "凝火匣", "镇星柱", "悬衡梁"
    };
    private final Map<ForgingArrayRules.Role, net.minecraft.world.item.ItemStack> planIcons =
            new EnumMap<>(ForgingArrayRules.Role.class);
    private static final int[] COLORS = {
        0xFFCDC6B0,
        0xFFA88750,
        0xFF969889,
        0xFF64716D,
        0xFFB67A4C,
        0xFF4D9688,
        0xFF9C7942,
        0xFFA55A42,
        0xFF576E91,
        0xFF756C8D
    };
    private static final String[] STATUS = {
        "放入成品，选择专长后开炉",
        "炉心炼灵中",
        "阵体不完整，修复后续炼",
        "成品槽占用，炼制暂停",
        "炼灵完成，请取出成品",
        "请放入尚未炼灵的成品",
        "请先觉醒并获得炼器资质",
        "背包或灵石袋材料不足",
        "已有炉次正在进行",
        "该器物不支持此专长",
        "仅开炉者可以撤炉退料",
        "炉次需恢复，请撤炉取回材料",
        "辅助火不可用，请检查火种与地火泉眼距离",
        "操作者灵力不足，真火炼制暂停",
        "温养材料不足，或火种已成熟",
        "火种温养完成",
        "熟练度不足，暂不能凝练真火",
        "本炉需要更高档的鼎，扩建成型后可继续"
    };
    private Button start, cancel, nurture, trueFire, nextTraits, blueprintButton;
    private final List<Button> traits = new ArrayList<>();
    private Tier pinnedBlueprint;
    private int layer = -1, traitPage;
    private boolean toolsOpen;
    private Button prev, next, bag, ingots;

    public ForgingArrayScreen(ForgingArrayMenu menu, Inventory player, Component title) {
        super(menu, player, title);
        imageWidth = ForgingArrayMenu.WIDTH;
        imageHeight = ForgingArrayMenu.HEIGHT;
        ForgingArrayContent.PARTS.forEach(
                (role, block) ->
                        planIcons.put(role, new net.minecraft.world.item.ItemStack(block.get())));
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private Button button(Part part, int x, int y, int width, String text, Button.OnPress action) {
        return control(part, x, y, width, 18, Component.literal(text), action);
    }

    @Override
    protected void init() {
        super.init();
        traits.clear();
        prev =
                button(
                        Part.LEFT,
                        10,
                        26,
                        22,
                        "‹",
                        b -> layer = layer == -1 ? blueprint().top() : layer - 1);
        next =
                button(
                        Part.RIGHT,
                        111,
                        26,
                        22,
                        "›",
                        b -> layer = layer == blueprint().top() ? -1 : layer + 1);
        blueprintButton =
                button(
                        Part.BOOK,
                        35,
                        26,
                        73,
                        "",
                        b -> {
                            var current = planTier();
                            pinnedBlueprint = current == Tier.STELLAR ? Tier.BASE : current.next();
                            layer = Math.min(layer, blueprint().top());
                            updateBlueprintButton();
                        });
        blueprintButton.setTooltip(Tooltip.create(Component.literal("点击切换三档阵图，左右箭头切换楼层。")));
        nextTraits =
                button(
                        Part.RIGHT,
                        277,
                        72,
                        28,
                        "换页",
                        b -> traitPage = (traitPage + 1) % pages(traitChoices()));
        for (int i = 0; i < 3; i++) {
            int cell = i;
            traits.add(
                    button(
                            Part.RUNE,
                            144 + i * 55,
                            94,
                            52,
                            "",
                            v -> {
                                var choices = traitChoices();
                                int index = traitPage * 3 + cell;
                                if (index < choices.size())
                                    send(10 + ForgeMark.TRAITS.indexOf(choices.get(index)));
                            }));
        }
        start = control(Part.FIRE, 191, 26, 36, 31, Component.literal("引火炼灵"), b -> send(0));
        cancel = control(Part.BACK, 274, 116, 29, 18, Component.literal("撤炉退料"), b -> send(1));
        cancel.setTooltip(
                Tooltip.create(Component.literal("仅开炉者可撤炉。原器物留在槽内，暂存材料退回背包。背包已满时掉落在地上。")));
        control(
                Part.GEAR,
                288,
                3,
                19,
                17,
                Component.literal("炉内工具"),
                b -> {
                    toolsOpen = !toolsOpen;
                    updateButtons();
                });
        nurture = button(Part.BELLOWS, 12, 37, 115, "温养火种", b -> send(2));
        trueFire = button(Part.FIRE, 12, 60, 115, "凝练三昧真火", b -> send(3));
        bag =
                button(
                        Part.SHUTTLE,
                        12,
                        106,
                        113,
                        "储物袋",
                        b -> send(com.example.yuanxian.storagebag.StorageBagForgeMenu.OPEN_BUTTON));
        ingots = button(Part.CRUCIBLE, 12, 83, 113, "炉方", b -> send(IngotForgeMenu.OPEN_BUTTON));
        updateButtons();
    }

    private Tier planTier() {
        return pinnedBlueprint == null ? menu.tier().next() : pinnedBlueprint;
    }

    private ForgingArrayRules.Layout blueprint() {
        return ForgingArrayRules.get().layout(planTier());
    }

    private void updateBlueprintButton() {
        var tier = planTier();
        int width = blueprint().radius() * 2 + 1;
        blueprintButton.setMessage(tier.label().copy().append(" " + width + "×" + width));
    }

    private static int tileSize(ForgingArrayRules.Layout layout) {
        return Math.min(15, 80 / (layout.radius() * 2 + 1));
    }

    private static int tileX(ForgingArrayRules.Cell cell, ForgingArrayRules.Layout layout) {
        return 72 + cell.x() * tileSize(layout) - tileSize(layout) / 2;
    }

    private static int tileY(ForgingArrayRules.Cell cell, ForgingArrayRules.Layout layout) {
        return 54 + (cell.z() - ForgingArrayRules.CENTER_Z + layout.radius()) * tileSize(layout);
    }

    private List<String> traitChoices() {
        var input = menu.input();
        if (input.isEmpty()) return List.of();
        var mark = input.get(ModDataComponents.FORGE_MARK.get());
        if (mark != null && mark.infused()) return List.of(mark.trait());
        return WorkshopEquipment.craft(input)
                .flatMap(c -> ForgingRules.get().recipe(c.recipe()))
                .map(ForgingRules.Recipe::traits)
                .orElseGet(List::of);
    }

    private static int pages(List<String> choices) {
        return Math.max(1, (choices.size() + 2) / 3);
    }

    private void updateButtons() {
        layer = Math.min(layer, blueprint().top());
        updateBlueprintButton();
        prev.visible = next.visible = blueprintButton.visible = !toolsOpen;
        bag.visible = ingots.visible = nurture.visible = trueFire.visible = toolsOpen;
        cancel.visible = menu.active();
        var required = IngotRecipes.refiningTier(menu.input());
        var p =
                AuxiliaryRefining.prepare(
                        menu.input(),
                        menu.fire(),
                        ForgeMark.TRAITS.get(menu.traitIndex()),
                        menu.qualityCap());
        start.active =
                !menu.active()
                        && menu.tier().atLeast(required)
                        && menu.output().isEmpty()
                        && p.valid();
        cancel.active = menu.active();
        nurture.active =
                !menu.active() && menu.formed() && AuxiliaryRefining.validSeed(menu.fire());
        trueFire.active = !menu.active() && menu.formed() && menu.fire().isEmpty();
        if (AuxiliaryRefining.validSeed(menu.fire())) {
            var seed = menu.fire().get(com.example.yuanxian.item.ModDataComponents.FIRE_SEED.get());
            var cfg = FoundryRules.get();
            nurture.setTooltip(
                    Tooltip.create(
                            Component.literal("消耗 ")
                                    .append(
                                            ForgingIngredients.description(
                                                    cfg.flame(seed.kind()).nurture_item()))
                                    .append(
                                            " ×1 与 "
                                                    + cfg.fire().nurture_qi()
                                                    + " 灵力，提高 "
                                                    + cfg.fire().nurture_gain()
                                                    + " 成熟度。")));
        }
        trueFire.setTooltip(
                Tooltip.create(
                        Component.literal(
                                "需要炼器熟练度 "
                                        + FoundryRules.get().fire().samadhi_skill_level()
                                        + " 级、"
                                        + FoundryRules.get().fire().samadhi_creation_qi()
                                        + " 灵力及烈焰棒、灵石。")));
        var costs = Component.literal("材料从当前操作者背包或灵石袋转入鼎内，完成后消耗。\n");
        if (!menu.tier().atLeast(required))
            costs.append("需要").append(required.label()).append("成型。\n");
        if (p.valid())
            p.costs()
                    .forEach(
                            (key, n) ->
                                    costs.append(ForgingIngredients.description(key))
                                            .append(" ×" + n + "\n"));
        start.setTooltip(Tooltip.create(costs));
        var choices = traitChoices();
        int pages = pages(choices);
        traitPage = Math.min(traitPage, pages - 1);
        nextTraits.visible = pages > 1;
        for (int i = 0; i < traits.size(); i++) {
            int index = traitPage * 3 + i;
            var b = traits.get(i);
            b.visible = index < choices.size();
            if (!b.visible) continue;
            String trait = choices.get(index);
            b.setMessage(
                    Component.literal(
                                    menu.traitIndex() == ForgeMark.TRAITS.indexOf(trait) ? "◆" : "")
                            .append(Component.translatable("forging.yuanxian.trait." + trait)));
            b.active =
                    !menu.active()
                            && (menu.input().isEmpty()
                                    || AuxiliaryRefining.prepare(
                                                    menu.input(),
                                                    menu.fire(),
                                                    trait,
                                                    Math.max(1, menu.qualityCap()))
                                            .valid());
            b.setTooltip(
                    Tooltip.create(
                            Component.translatable("screen.yuanxian.forging.trait." + trait)));
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateButtons();
    }

    @Override
    protected void renderStation(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        casing(g, Face.IRON);
        MachineArt.face(g, Face.PAPER, x + 6, y + 24, 130, 117);
        MachineArt.bevel(
                g, x + 166, y + 50, 102, 4, MachineArt.WELL, MachineArt.LIGHT, MachineArt.EDGE);
        MachineArt.trough(
                g, x + 171, y + 57, 91, 5, menu.progress(), menu.duration(), MachineArt.HEAT);
        sockets(g);
        if (toolsOpen) return;
        var layout = blueprint();
        int size = tileSize(layout) - 1;
        for (int i = 0; i < layout.cells().size(); i++) {
            var cell = layout.cells().get(i);
            if (cell.y() != layer) continue;
            int xx = x + tileX(cell, layout), yy = y + tileY(cell, layout);
            g.fill(xx, yy, xx + size, yy + size, COLORS[cell.role().ordinal()]);
            switch (cell.role()) {
                case AIR -> {}
                case FOUNDATION, CASING -> {
                    g.fill(xx, yy, xx + size, yy + 1, 0xFFB8B5A6);
                    g.fill(xx, yy + 1, xx + 1, yy + size, 0xFFA4A69A);
                }
                default -> MachineArt.item(g, planIcons.get(cell.role()), xx, yy, size);
            }
            if (planTier() == menu.tier().next() && i == menu.mismatchIndex()) {
                int red = 0xFFB44433;
                g.fill(xx, yy, xx + size, yy + 1, red);
                g.fill(xx, yy + size - 1, xx + size, yy + size, red);
                g.fill(xx, yy, xx + 1, yy + size, red);
                g.fill(xx + size - 1, yy, xx + size, yy + size, red);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 10, 8, INK, false);
        g.drawString(font, "火种成熟度 " + menu.maturity(), 110, 8, MUTED, false);
        g.drawString(font, menu.tier().label(), 200, 8, menu.formed() ? JADE : 0xFF98452F, false);
        if (!toolsOpen) {
            String layerName = layer == -1 ? "底层阵基" : "第 " + (layer + 1) + " 层";
            g.drawString(font, layerName, 72 - font.width(layerName) / 2, 45, INK, false);
            if (planTier() == menu.tier().next() && menu.mismatchCount() > 0)
                g.drawString(
                        font,
                        menu.mismatchIndex() < 0 ? "炉阵范围重叠" : "还有 " + menu.mismatchCount() + " 格不符",
                        13,
                        130,
                        MachineArt.COPPER,
                        false);
        }
        g.drawString(font, "炼灵产物", 258, 29, INK, false);
        var shown = menu.input().isEmpty() ? menu.output() : menu.input();
        int quality = com.example.yuanxian.forging.ForgingQualityDisplay.quality(shown);
        String[] qualities = {"未定", "下品", "中品", "上品", "极品"};
        g.drawString(font, "入炉 " + qualities[Math.clamp(quality, 0, 4)], 145, 29, INK, false);
        g.drawString(font, "辅助火", 172, 63, JADE, false);
        g.drawString(font, "温养材料", 226, 63, INK, false);
        String status =
                !menu.formed() && !menu.active()
                        ? STATUS[2]
                        : STATUS[Math.max(0, Math.min(STATUS.length - 1, menu.status()))];
        var lines = font.split(Component.literal(status), menu.active() ? 126 : 162);
        for (int i = 0; i < Math.min(2, lines.size()); i++)
            g.drawString(font, lines.get(i), 144, 117 + i * 10, INK, false);
    }

    private net.minecraft.core.BlockPos worldPosition(ForgingArrayRules.Cell c) {
        return ForgingArrayPattern.worldPos(menu.origin(), menu.facing(), c);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        renderTooltip(g, mx, my);
        if (toolsOpen) return;
        int localX = mx - leftPos, localY = my - topPos;
        var layout = blueprint();
        int size = tileSize(layout) - 1;
        for (var cell : layout.cells())
            if (cell.y() == layer) {
                int x = tileX(cell, layout), y = tileY(cell, layout);
                if (localX >= x && localX < x + size && localY >= y && localY < y + size) {
                    var p = worldPosition(cell);
                    var role = cell.role();
                    long count = layout.cells().stream().filter(c -> c.role() == role).count();
                    g.renderTooltip(
                            font,
                            Component.literal(
                                    ROLE_NAMES[cell.role().ordinal()]
                                            + "（共 "
                                            + count
                                            + " 格）  "
                                            + p.getX()
                                            + ", "
                                            + p.getY()
                                            + ", "
                                            + p.getZ()),
                            mx,
                            my);
                    break;
                }
            }
    }
}
