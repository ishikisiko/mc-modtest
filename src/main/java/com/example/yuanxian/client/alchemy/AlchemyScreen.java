package com.example.yuanxian.client.alchemy;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.alchemy.*;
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
                                    .append(RecipeText.tooltip(rules.get(i)))));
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
            part.active = !menu.active();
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
                        && menu.knows(menu.selectedRecipe());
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
        } else if (!selected && (!browsing || recipes.stream().noneMatch(b -> b.visible))) {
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
        renderTooltip(g, mx, my);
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
