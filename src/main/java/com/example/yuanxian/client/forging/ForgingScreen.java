package com.example.yuanxian.client.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.forging.*;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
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

import java.util.*;

public final class ForgingScreen extends WorkstationScreen<ForgingMenu> {
    private static final String KEY = "screen.yuanxian.forging.";
    private final List<Button> recipes = new ArrayList<>(), traits = new ArrayList<>();
    private Button forge, repair;
    private int recipePage, traitPage;
    private boolean showingTraits;
    private Button selector, turn;

    public ForgingScreen(ForgingMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = ForgingMenu.WIDTH;
        imageHeight = ForgingMenu.HEIGHT;
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private Component itemName(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)).getDescription();
    }

    @Override
    protected void init() {
        super.init();
        recipes.clear();
        traits.clear();
        control(
                Part.COIL,
                204,
                3,
                90,
                18,
                Component.translatable("screen.yuanxian.infusion.title"),
                b -> send(ForgingMenu.INFUSE));
        selector =
                control(
                        Part.BOOK,
                        9,
                        26,
                        75,
                        20,
                        Component.literal("器谱"),
                        b -> {
                            showingTraits = !showingTraits;
                            updateButtons();
                        });
        turn =
                control(
                        Part.RIGHT,
                        84,
                        26,
                        17,
                        17,
                        Component.literal("翻页"),
                        b -> {
                            if (showingTraits)
                                traitPage = (traitPage + 1) % Math.max(1, (traits.size() + 2) / 3);
                            else
                                recipePage =
                                        (recipePage + 1) % Math.max(1, (recipes.size() + 2) / 3);
                        });
        for (int i = 0; i < ForgingRules.get().recipes().size(); i++) {
            int index = i;
            var r = ForgingRules.get().recipes().get(i);
            recipes.add(
                    control(
                                    Part.SLIP,
                                    10,
                                    50 + (i % 2) * 29,
                                    91,
                                    25,
                                    itemName(r.output()),
                                    b -> send(ForgingMenu.RECIPE_BASE + index))
                            .item(
                                    () ->
                                            BuiltInRegistries.ITEM
                                                    .get(ResourceLocation.parse(r.output()))
                                                    .getDefaultInstance()));
        }
        for (int i = 0; i < ForgeMark.TRAITS.size(); i++) {
            int index = i;
            String id = ForgeMark.TRAITS.get(i);
            traits.add(
                    control(
                            Part.RUNE,
                            10,
                            48 + (i % 3) * 23,
                            91,
                            21,
                            Component.translatable("forging.yuanxian.trait." + id),
                            b -> send(ForgingMenu.TRAIT_BASE + index)));
        }
        forge =
                control(
                        Part.FIRE,
                        118,
                        115,
                        80,
                        28,
                        Component.translatable(KEY + "forge"),
                        b -> send(ForgingMenu.FORGE));
        forge.setTooltip(Tooltip.create(Component.translatable(KEY + "forge_hint")));
        repair =
                control(
                        Part.HAMMER,
                        208,
                        115,
                        80,
                        28,
                        Component.translatable(KEY + "repair"),
                        b -> send(ForgingMenu.REPAIR));
        var hint = Component.translatable(KEY + "repair_hint");
        ForgingRules.get()
                .repairCosts()
                .forEach(
                        (id, n) ->
                                hint.append("\n")
                                        .append(ForgingIngredients.description(id))
                                        .append(" ×" + n));
        repair.setTooltip(Tooltip.create(hint));
        updateButtons();
    }

    private void updateButtons() {
        if (forge == null) return;
        selector.setMessage(Component.literal(showingTraits ? "专长" : "器谱"));
        turn.visible = showingTraits ? traits.size() > 3 : recipes.size() > 2;
        for (int i = 0; i < recipes.size(); i++) {
            var b = recipes.get(i);
            b.visible = !showingTraits && i / 2 == recipePage;
            b.active = menu.knows(i);
            b.setMessage(
                    Component.literal(menu.recipeIndex() == i ? "• " : "")
                            .append(itemName(ForgingRules.get().recipes().get(i).output())));
            b.setTooltip(
                    b.active ? null : Tooltip.create(Component.translatable(KEY + "learn_hint")));
        }
        for (int i = 0; i < traits.size(); i++) {
            String id = ForgeMark.TRAITS.get(i);
            var b = traits.get(i);
            b.visible = showingTraits && i / 3 == traitPage;
            b.active = menu.recipe().traits().contains(id);
            b.setMessage(
                    Component.literal(menu.traitIndex() == i ? "• " : "")
                            .append(Component.translatable("forging.yuanxian.trait." + id)));
            b.setTooltip(
                    Tooltip.create(
                            Component.translatable(
                                    KEY + (b.active ? "trait." + id : "unsupported"))));
        }
        forge.active = menu.canForge();
        repair.active = menu.canRepair();
    }

    @Override
    protected void renderStation(GuiGraphics g, float delta, int mx, int my) {
        int x = leftPos, y = topPos;
        casing(g, Face.BRONZE);
        MachineArt.face(g, Face.PAPER, x + 7, y + 25, 98, 105);
        MachineArt.bevel(
                g, x + 241, y + 103, 46, 3, MachineArt.WELL, MachineArt.LIGHT, MachineArt.EDGE);
        sockets(g);
        int i = 0;
        for (var e : ForgingRules.get().costs(menu.recipe(), menu.trait()).entrySet()) {
            var inventory =
                    com.example.yuanxian.spiritstone.SpiritStoneSources.open(minecraft.player)
                            .copies();
            ItemStack stack = ForgingIngredients.display(e.getKey(), inventory);
            int px = x + 116 + (i++) * 42;
            g.renderItem(stack, px, y + 52);
            var count = ForgingIngredients.available(e.getKey(), inventory);
            g.drawString(
                    font,
                    "×" + e.getValue(),
                    px,
                    y + 71,
                    count.compareTo(java.math.BigInteger.valueOf(e.getValue())) >= 0
                            ? MachineArt.INK
                            : MachineArt.COPPER,
                    false);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 10, 8, MachineArt.INK, false);
        Component cap =
                menu.qualityCap() > 0
                        ? Component.literal("按炼器资质随机判定成败与品质")
                        : Component.translatable(KEY + "awaken");
        g.drawString(font, cap, 112, 26, MachineArt.COPPER, false);
        g.drawString(font, Component.translatable(KEY + "costs"), 112, 40, MachineArt.MUTED, false);
        g.drawWordWrap(
                font,
                Component.translatable(KEY + "status." + menu.status()),
                112,
                86,
                116,
                MachineArt.INK);
        g.drawString(font, Component.translatable(KEY + "slots"), 240, 84, MachineArt.MUTED, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        updateButtons();
        super.render(g, mx, my, delta);
        renderTooltip(g, mx, my);
        int i = 0;
        for (var e : ForgingRules.get().costs(menu.recipe(), menu.trait()).entrySet()) {
            int x = leftPos + 116 + (i++) * 42, y = topPos + 52;
            if (mx >= x && mx < x + 32 && my >= y && my < y + 28)
                g.renderTooltip(
                        font,
                        ForgingIngredients.description(e.getKey())
                                .copy()
                                .append(" ×" + e.getValue()),
                        mx,
                        my);
        }
    }

    @EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void screens(RegisterMenuScreensEvent event) {
            event.register(ForgingMenus.TABLE.get(), ForgingScreen::new);
            event.register(ForgingMenus.WORKSHOP.get(), WorkshopScreen::new);
            event.register(ForgingMenus.EQUIPMENT_INFUSION.get(), EquipmentInfusionScreen::new);
            event.register(ForgingMenus.INFUSION.get(), CopperInfusionScreen::new);
            event.register(ForgingMenus.PREPARATION.get(), FoundryScreen::new);
            event.register(ForgingMenus.KILN.get(), FoundryScreen::new);
            event.register(ForgingMenus.ASSEMBLY.get(), FoundryScreen::new);
            event.register(ForgingMenus.INGOTS.get(), IngotForgeScreen::new);
            event.register(
                    com.example.yuanxian.storagebag.StorageBagContent.BAG_MENU.get(),
                    StorageBagScreen::new);
            event.register(
                    com.example.yuanxian.storagebag.StorageBagContent.FORGE_MENU.get(),
                    StorageBagForgeScreen::new);
        }
    }
}
