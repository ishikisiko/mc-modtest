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
import net.minecraft.world.item.ItemStack;

import java.util.*;

/** The ding controls both direct crafting and its installed chamber views. */
public final class ForgingArrayScreen extends WorkstationScreen<ForgingArrayMenu> {
    private static final int PAPER = 0xFFE0D6BB,
            INK = 0xFF343C35,
            GOLD = 0xFF82643B,
            JADE = 0xFF905838,
            MUTED = 0xFF716E60;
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
        "本炉需要更高档的鼎，扩建成型后可继续",
        "尚未研习此器谱",
        "请装配进料舱与出料舱",
        "蕴灵舱中品灵石不足",
        "锻造失败",
        "修为还没达到此兵器补铸后的境界"
    };
    private Button start, cancel, nurture, trueFire, nextTraits;
    private final List<Button> traits = new ArrayList<>();
    private int traitPage, recipePage;
    private boolean recipePicker;
    private final com.example.yuanxian.client.machine.ChamberStrip chambers = new com.example.yuanxian.client.machine.ChamberStrip(5, 3);
    private Button picker, directStart, directCancel, recipePrev, recipeNext, viewSwitch;
    private final List<Button> methods = new ArrayList<>();
    private final List<Button> recipeButtons = new ArrayList<>();
    private List<Integer> knownRecipes = List.of();
    private static final int RECIPE_PAGE_SIZE = 14;
    private boolean toolsOpen;
    private Button bag, ingots;

    public ForgingArrayScreen(ForgingArrayMenu menu, Inventory player, Component title) {
        super(menu, player, title);
        imageWidth = ForgingArrayMenu.WIDTH;
        imageHeight = ForgingArrayMenu.HEIGHT;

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
        viewSwitch = button(Part.WHEEL, 252, 3, 33, "", b -> send(ForgingArrayMenu.VIEW_BUTTON));
        picker = button(Part.BOOK, 142, 24, 45, "器谱", b -> recipePicker = !recipePicker);
        directStart = control(Part.FIRE, 195, 24, 48, 24, Component.literal("开炉锻造"),
                b -> send(DingCrafting.START_BUTTON));
        directCancel = button(Part.BACK, 268, 113, 33, "撤炉", b -> send(DingCrafting.CANCEL_BUTTON));
        methods.clear();
        for (int i = 0; i < 3; i++) {
            final int process = i;
            methods.add(button(Part.RUNE, 141 + i * 54, 84, 51, DingCrafting.process(i).label(),
                    b -> send(DingCrafting.PROCESS_BUTTON + process)));
        }
        recipeButtons.clear();
        for (int i = 0; i < RECIPE_PAGE_SIZE; i++) {
            final int index = i;
            var choice = control(Part.SLIP, 143 + i % 7 * 22, 70 + i / 7 * 22, 20, 19, Component.empty(), b -> {
                int at = recipePage * RECIPE_PAGE_SIZE + index;
                if (at < knownRecipes.size()) {
                    send(DingCrafting.RECIPE_BUTTON + knownRecipes.get(at));
                    recipePicker = false;
                }
            }).item(() -> {
                int at = recipePage * RECIPE_PAGE_SIZE + index;
                return at < knownRecipes.size() ? DingCrafting.recipes().get(knownRecipes.get(at)).icon() : ItemStack.EMPTY;
            });
            recipeButtons.add(choice);
        }
        recipePrev = button(Part.LEFT, 144, 116, 21, "‹", b -> recipePage--);
        recipeNext = button(Part.RIGHT, 272, 116, 21, "›", b -> recipePage++);
        updateButtons();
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
        updateDirectButtons();
        boolean legacy = !menu.showsDirect();
        start.visible = legacy;
        cancel.visible = legacy && menu.active();
        bag.visible = ingots.visible = nurture.visible = trueFire.visible = toolsOpen;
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
        nextTraits.visible = legacy && pages > 1;
        for (int i = 0; i < traits.size(); i++) {
            int index = traitPage * 3 + i;
            var b = traits.get(i);
            b.visible = legacy && index < choices.size();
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

    private void updateDirectButtons() {
        boolean show = menu.showsDirect();
        viewSwitch.visible = menu.formed();
        viewSwitch.active = !menu.active();
        viewSwitch.setMessage(Component.literal(show ? "炼灵" : "锻造"));
        if (!show || menu.active()) recipePicker = false;
        var spec = DingCrafting.recipes().get(menu.directRecipe());
        picker.visible = directStart.visible = show;
        picker.active = !menu.active();
        directStart.active = !menu.active() && !recipePicker && menu.knowsDirect(menu.directRecipe()) && menu.tier().atLeast(spec.tier());
        var startTip = spec.icon().getHoverName().copy();
        spec.ingredients().forEach((key, amount) -> startTip.append("\n").append(ForgingIngredients.description(key)).append(" ×" + amount));
        directStart.setTooltip(Tooltip.create(startTip));
        directCancel.visible = show && menu.directBusy();
        for (int i = 0; i < methods.size(); i++) {
            var button = methods.get(i);
            button.visible = show && !recipePicker && spec.supportsInfusion();
            button.active = !menu.active() && menu.directProcess() != i;
            int stones = DingCrafting.cost(menu.directRecipe(), i);
            button.setTooltip(Tooltip.create(Component.literal(stones == 0 ? "常规锻造" : "中品灵石 ×" + stones)));
        }
        knownRecipes = java.util.stream.IntStream.range(0, DingCrafting.recipes().size())
                .filter(menu::knowsDirect).boxed().toList();
        recipePage = Math.clamp(recipePage, 0, Math.max(0, (knownRecipes.size() - 1) / RECIPE_PAGE_SIZE));
        recipePrev.visible = recipeNext.visible = show && recipePicker && knownRecipes.size() > RECIPE_PAGE_SIZE;
        recipePrev.active = recipePage > 0;
        recipeNext.active = (recipePage + 1) * RECIPE_PAGE_SIZE < knownRecipes.size();
        for (int i = 0; i < recipeButtons.size(); i++) {
            int at = recipePage * RECIPE_PAGE_SIZE + i;
            var button = recipeButtons.get(i);
            button.visible = show && recipePicker && at < knownRecipes.size();
            if (button.visible) {
                var entry = DingCrafting.recipes().get(knownRecipes.get(at));
                button.setTooltip(Tooltip.create(entry.icon().getHoverName().copy().append("\n需要").append(entry.tier().label())));
            }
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
        if (!toolsOpen) {
            chambers.refresh(menu.origin());
            chambers.render(g, x + 10, y + 32, mouseX, mouseY);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 10, 8, INK, false);
        g.drawString(font, "火种成熟度 " + menu.maturity(), 110, 8, MUTED, false);
        g.drawString(font, menu.tier().label(), 200, 8, menu.formed() ? JADE : 0xFF98452F, false);
        if (menu.showsDirect()) {
            var spec = DingCrafting.recipes().get(menu.directRecipe());
            g.drawString(font, "成品", 268, 31, INK, false);
            if (!recipePicker) {
                g.drawString(font, font.plainSubstrByWidth(spec.icon().getHoverName().getString(), 150), 144, 67, INK, false);
                int materialY = spec.supportsInfusion() ? 105 : 93;
                for (var material : spec.ingredients().entrySet()) {
                    String count = ForgingIngredients.description(material.getKey()).getString() + " ×" + material.getValue();
                    g.drawString(font, font.plainSubstrByWidth(count, 147), 144, materialY, MUTED, false);
                    materialY += 11;
                }
                int code = menu.status();
                String status = switch (code) {
                    case 0 -> "";
                    case 1 -> "炉内锻造中";
                    case 4 -> "锻造完成";
                    case 7 -> "进料舱缺少配方材料";
                    default -> code >= 0 && code < STATUS.length ? STATUS[code] : "";
                };
                g.drawString(font, font.plainSubstrByWidth(status, 160), 144, 128, INK, false);
            } else if (knownRecipes.isEmpty()) {
                g.drawString(font, "用器谱解锁锻造配方", 144, 80, MUTED, false);
            }
            return;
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

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (!toolsOpen && chambers.click(leftPos + 10, topPos + 32, x, y, button, this::send)) return true;
        return super.mouseClicked(x, y, button);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        renderTooltip(g, mx, my);
        if (!toolsOpen) chambers.tooltip(g, leftPos + 10, topPos + 32, mx, my);
    }
}
