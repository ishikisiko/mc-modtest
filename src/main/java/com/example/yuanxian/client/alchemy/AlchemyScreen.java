package com.example.yuanxian.client.alchemy;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.alchemy.*;
import com.example.yuanxian.client.story.ClientFirstCrafts;
import com.example.yuanxian.client.story.CraftCues;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.item.SpiritStoneTags;
import com.example.yuanxian.story.craft.CraftHint;
import com.example.yuanxian.story.craft.FirstCraft;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.client.workstation.WorkstationScreen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

import java.util.ArrayList;
import java.util.List;

/** 丹方册补料，炉腹显示火候；出丹格和背包始终可用。 */
public final class AlchemyScreen extends WorkstationScreen<AlchemyMenu> {
    private static final String KEY = "screen.yuanxian.alchemy.";
    private static final int PER_PAGE = 12;
    private final List<MachineControl> recipes = new ArrayList<>();
    private final List<ItemStack> icons =
            AlchemyRules.get().recipes().stream()
                    .map(
                            r ->
                                    BuiltInRegistries.ITEM
                                            .get(ResourceLocation.parse(r.output()))
                                            .getDefaultInstance())
                    .toList();
    private MachineControl fire, book, prev, next;
    private int page, knownCount, hintRecipe = Integer.MIN_VALUE, hintAptitude = -1;
    private boolean hintActive;
    private boolean browsing;

    public AlchemyScreen(AlchemyMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = AlchemyMenu.WIDTH;
        imageHeight = AlchemyMenu.HEIGHT;
    }

    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Override
    protected void init() {
        super.init();
        recipes.clear();
        hintRecipe = Integer.MIN_VALUE;
        book =
                control(
                        Part.BOOK,
                        11,
                        25,
                        82,
                        22,
                        Component.literal("丹方册"),
                        b -> {
                            browsing = !browsing;
                            refresh();
                        });
        var rules = AlchemyRules.get().recipes();
        for (int i = 0; i < rules.size(); i++) {
            int id = i;
            var part =
                    control(
                                    Part.SLIP,
                                    12,
                                    50,
                                    19,
                                    19,
                                    RecipeText.name(rules.get(i)),
                                    b -> {
                                        send(id + 1);
                                        browsing = false;
                                        refresh();
                                    })
                            .item(() -> icons.get(id));
            part.setTooltip(
                    Tooltip.create(
                            icons.get(i)
                                    .getHoverName()
                                    .copy()
                                    .append("\n")
                                    .append(RecipeText.tooltip(rules.get(i), false))));
            recipes.add(part);
        }
        prev =
                control(
                        Part.LEFT,
                        15,
                        108,
                        16,
                        17,
                        Component.literal("上一页"),
                        b -> {
                            page--;
                            refresh();
                        });
        next =
                control(
                        Part.RIGHT,
                        74,
                        108,
                        16,
                        17,
                        Component.literal("下一页"),
                        b -> {
                            page++;
                            refresh();
                        });
        fire = control(Part.FIRE, 179, 46, 48, 46, Component.literal("开炉炼丹"), b -> send(0));
        refresh();
    }

    private void refresh() {
        int known = 0;
        for (int i = 0; i < recipes.size(); i++) if (menu.knows(i)) known++;
        knownCount = known;
        page = Math.clamp(page, 0, Math.max(0, (known - 1) / PER_PAGE));
        int row = 0;
        for (int i = 0; i < recipes.size(); i++) {
            var part = recipes.get(i);
            part.visible = browsing && menu.knows(i) && row / PER_PAGE == page;
            part.active = !menu.active() && AlchemyRules.get().recipes().get(i).allowsSingle();
            if (part.visible)
                part.setPosition(
                        leftPos + 12 + row % 4 * 20, topPos + 48 + row % PER_PAGE / 4 * 19);
            if (menu.knows(i)) row++;
        }
        prev.visible = next.visible = browsing && known > PER_PAGE;
        prev.active = page > 0;
        next.active = (page + 1) * PER_PAGE < known;
        fire.active =
                !menu.active()
                        && (menu.status() == 5 || menu.status() == 6 || menu.status() == 7)
                        && menu.outputsEmpty()
                        && menu.knows(menu.selectedRecipe())
                        && AlchemyRules.get().recipes().get(menu.selectedRecipe()).allowsSingle();
        book.setMessage(Component.literal(browsing ? "合上丹方" : "丹方册"));
        int selected = menu.selectedRecipe();
        if (selected != hintRecipe
                || menu.aptitude() != hintAptitude
                || menu.active() != hintActive) {
            hintRecipe = selected;
            hintAptitude = menu.aptitude();
            hintActive = menu.active();
            if (selected < 0 || selected >= icons.size())
                fire.setTooltip(Tooltip.create(Component.literal("先从册中选取丹方")));
            else {
                var recipe = AlchemyRules.get().recipes().get(selected);
                fire.setTooltip(
                        Tooltip.create(
                                Component.literal(
                                        (hintActive ? "正在炼制" : "开炉炼丹")
                                                + "\n每炉 "
                                                + recipe.outputCount()
                                                + " 颗 · 灵石 "
                                                + recipe.fuelCount()
                                                + " 枚 · "
                                                + recipe.durationTicks() / 20.0
                                                + " 秒"
                                                + "\n炼丹资质 "
                                                + hintAptitude
                                                + " · 难度 "
                                                + recipe.difficulty())));
            }
        }
    }

    @Override
    protected void renderStation(GuiGraphics g, float dt, int mx, int my) {
        int x = leftPos, y = topPos;
        casing(g, Face.BRONZE);
        MachineArt.face(g, Face.PAPER, x + 7, y + 24, 89, workHeight() - 28);
        if (!browsing && menu.selectedRecipe() >= 0)
            MachineArt.item(g, icons.get(menu.selectedRecipe()), x + 35, y + 52, 31);
        MachineArt.bevel(g, x + 174, y + 64, 63, 6, 0xFFA38A69, MachineArt.LIGHT, MachineArt.EDGE);
        MachineArt.trough(
                g, x + 177, y + 94, 57, 6, menu.progress(), menu.duration(), MachineArt.HEAT);
        sockets(g);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 11, 8, MachineArt.INK, false);
        g.drawString(font, "药材", 108, 25, MachineArt.MUTED, false);
        g.drawString(font, "灵石", 124, 73, MachineArt.MUTED, false);
        g.drawString(font, "出丹", 249, 27, MachineArt.MUTED, false);
        int sel = menu.selectedRecipe();
        boolean selected = sel >= 0 && menu.knows(sel);
        if (!browsing && selected) {
            g.drawString(
                    font,
                    font.plainSubstrByWidth(icons.get(sel).getHoverName().getString(), 81),
                    12,
                    88,
                    MachineArt.INK,
                    false);
            g.drawString(
                    font,
                    "难度 " + AlchemyRules.get().recipes().get(sel).difficulty(),
                    12,
                    104,
                    MachineArt.MUTED,
                    false);
        } else if (!selected && !ClientFirstCrafts.tracking(FirstCraft.PILL)
                && (!browsing || recipes.stream().noneMatch(b -> b.visible))) {
            g.drawWordWrap(
                    font,
                    Component.literal(knownCount == 0 ? "使用丹方可学会炼法" : "从册中选取丹方"),
                    13,
                    53,
                    75,
                    MachineArt.MUTED);
        }
        if (browsing && (prev.visible || next.visible))
            g.drawCenteredString(font, Integer.toString(page + 1), 51, 113, MachineArt.INK);
        if (ClientFirstCrafts.tracking(FirstCraft.PILL) && !menu.active() && menu.status() < 6) return;
        Component status =
                menu.status() == 6 || menu.status() == 7
                        ? Component.literal(
                                "炼成 " + menu.successes() + " 颗，失败 " + menu.failures() + " 颗")
                        : Component.translatable(KEY + "status." + menu.status());
        if (sel >= 0 && !menu.knows(sel) && !menu.active())
            status = Component.translatable(KEY + "not_learned");
        g.drawString(
                font,
                font.plainSubstrByWidth(status.getString(), 188),
                104,
                114,
                MachineArt.INK,
                false);
        if (menu.active() && menu.duration() > 0)
            g.drawString(
                    font,
                    (100 * menu.progress() / menu.duration()) + "%",
                    199,
                    102,
                    MachineArt.MUTED,
                    false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        refresh();
        super.render(g, mx, my, dt);
        if (ClientFirstCrafts.tracking(FirstCraft.PILL) && !menu.active()) guidePill(g);
        renderTooltip(g, mx, my);
    }

    private void guidePill(GuiGraphics g) {
        for (int i = 4; i < 8; i++) {
            var output = menu.getSlot(i).getItem();
            if (output.isEmpty()) continue;
            guideSlot(g, i);
            guide(g, menu.myResult() && FirstCraft.PILL.matches(output) ? "取走回灵丹" : "先取出原来的丹药", output);
            return;
        }
        var recipe = AlchemyRules.get().recipe(FirstCraft.FORMULA).orElseThrow();
        int index = AlchemyRules.get().recipes().indexOf(recipe);
        var cue = ClientFirstCrafts.hint().step();
        if (cue.needsStele()) {
            guide(g, cue.text, ModItems.SPIRIT_TESTING_STELE_ITEM.get().getDefaultInstance());
        } else if (!menu.knows(index)) {
            var step = cue == CraftHint.Step.LEARN ? CraftHint.Step.LEARN : CraftHint.Step.FORMULA;
            guide(g, step.text, ModItems.FORMULA_HUILING.get().getDefaultInstance());
        } else if (browsing) {
            int before = 0;
            for (int i = 0; i < index; i++) if (menu.knows(i)) before++;
            int targetPage = before / PER_PAGE;
            CraftCues.mark(g, targetPage == page ? recipes.get(index) : targetPage < page ? prev : next);
            guide(g, targetPage == page ? "点回灵丹，从背包补料" : "翻到回灵丹那一页", icons.get(index));
        } else if (menu.selectedRecipe() != index || menu.status() == 7) {
            CraftCues.mark(g, book);
            guide(g, menu.status() == 7 ? "再选一次回灵丹补料" : "打开丹方册", Items.BOOK.getDefaultInstance());
        } else if (!guideMaterials(g, recipe)) {
            CraftCues.mark(g, fire);
            guide(g, "点炉身开始炼丹", ModItems.ALCHEMY_FURNACE.get().getDefaultInstance());
        }
    }

    private boolean guideMaterials(GuiGraphics g, AlchemyRules.Recipe recipe) {
        // Two-herb recipes also accept reversed inputs.
        var first = menu.getSlot(0).getItem();
        var second = menu.getSlot(1).getItem();
        var herbs = recipe.ingredients().stream().map(id -> BuiltInRegistries.ITEM.get(ResourceLocation.parse(id))).toList();
        boolean reversed = first.is(herbs.get(1)) || second.is(herbs.getFirst());
        for (int slot = 0; slot < 3; slot++) {
            int index = reversed && slot < 2 ? 1 - slot : slot;
            var stack = menu.getSlot(slot).getItem();
            if (!stack.isEmpty() && (index >= herbs.size() || !stack.is(herbs.get(index)))) {
                guideSlot(g, slot);
                guide(g, "先取出" + stack.getHoverName().getString(), stack);
                return true;
            }
            if (stack.getCount() < recipe.count(index)) {
                var herb = herbs.get(index);
                guideIngredient(g, slot, herb.getDefaultInstance(), s -> s.is(herb),
                        recipe.count(index) - stack.getCount(), herb.getDescription().getString());
                return true;
            }
        }
        int fuel = recipe.fuelCount() - menu.getSlot(3).getItem().getCount();
        if (fuel <= 0) return false;
        guideIngredient(g, 3, ModItems.LOW_GRADE_SPIRIT_STONE.get().getDefaultInstance(),
                SpiritStoneTags::isLowGrade, fuel, "下品灵石");
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 256 && browsing) {
            browsing = false;
            refresh();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void screens(RegisterMenuScreensEvent event) {
            event.register(AlchemyMenus.FURNACE.get(), AlchemyScreen::new);
        }
    }
}
