package com.example.yuanxian.client.forging;

import static com.example.yuanxian.client.forging.StorageBagScreen.TEXT;

import com.example.yuanxian.client.workstation.MachineArt;
import com.example.yuanxian.client.workstation.MachineArt.Face;
import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.MachineControl;
import com.example.yuanxian.client.workstation.WorkstationScreen;
import com.example.yuanxian.forging.ForgingIngredients;
import com.example.yuanxian.storagebag.StorageBagForgeMenu;
import com.example.yuanxian.storagebag.StorageBagRules.Kind;
import com.example.yuanxian.storagebag.StorageBagRules.Station;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;

public final class StorageBagForgeScreen extends WorkstationScreen<StorageBagForgeMenu> {
    private static final int INK = 0xff353b32;
    private final List<Button> kinds = new ArrayList<>();
    private Button start;

    public StorageBagForgeScreen(StorageBagForgeMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = StorageBagForgeMenu.WIDTH;
        imageHeight = StorageBagForgeMenu.HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        kinds.clear();
        for (var kind : Kind.values()) {
            kinds.add(
                    button(
                                    Part.SLIP,
                                    11 + kind.ordinal() * 70,
                                    24,
                                    68,
                                    19,
                                    Component.translatable(TEXT + "kind." + kind.id()),
                                    StorageBagForgeMenu.SELECT_KIND + kind.ordinal(),
                                    () -> menu.selectedKind() == kind)
                            .item(
                                    () ->
                                            net.minecraft.core.registries.BuiltInRegistries.ITEM
                                                    .get(
                                                            net.minecraft.resources.ResourceLocation
                                                                    .fromNamespaceAndPath(
                                                                            "yuanxian",
                                                                            com.example.yuanxian
                                                                                    .storagebag
                                                                                    .StorageBagRules
                                                                                    .tiers()
                                                                                    .getFirst()
                                                                                    .itemId(kind)))
                                                    .getDefaultInstance()));
        }
        start =
                button(
                        Part.SHUTTLE,
                        91,
                        48,
                        41,
                        37,
                        Component.translatable(TEXT + "forge_start"),
                        StorageBagForgeMenu.START,
                        () -> false);
        updateButtons();
    }

    private MachineControl button(
            Part tool,
            int x,
            int y,
            int width,
            int h,
            Component label,
            int action,
            java.util.function.BooleanSupplier chosen) {
        return addRenderableWidget(
                new MachineControl(
                        leftPos + x,
                        topPos + y,
                        width,
                        h,
                        tool,
                        label,
                        ignored -> {
                            if (minecraft != null && minecraft.gameMode != null) {
                                minecraft.gameMode.handleInventoryButtonClick(
                                        menu.containerId, action);
                            }
                        },
                        chosen));
    }

    private void updateButtons() {
        for (var button : kinds) {
            button.visible = menu.stationKind() == Station.DING && menu.input().isEmpty();
            button.active = menu.output().isEmpty();
        }
        start.active = menu.output().isEmpty() && menu.recipe().isPresent();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateButtons();
    }

    @Override
    protected void renderStation(GuiGraphics g, float partial, int mouseX, int mouseY) {
        casing(g, Face.WOOD);
        MachineArt.bevel(
                g,
                leftPos + 46,
                topPos + 66,
                138,
                4,
                0xFF92785D,
                MachineArt.LIGHT,
                MachineArt.EDGE);
        sockets(g);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 10, 8, INK, false);
        g.drawString(
                font,
                Component.translatable(TEXT + "original"),
                StorageBagForgeMenu.INPUT_X - 1,
                46,
                INK,
                false);
        g.drawString(
                font,
                Component.translatable(TEXT + "result"),
                StorageBagForgeMenu.OUTPUT_X - 1,
                46,
                INK,
                false);
        var recipe = menu.recipe().orElse(null);
        if (recipe == null || !menu.output().isEmpty()) start.setTooltip(null);
        if (recipe != null && menu.output().isEmpty()) {
            var tier = recipe.tier();
            var name = Component.translatable("item.yuanxian." + tier.itemId(recipe.kind()));
            g.drawCenteredString(
                    font,
                    Component.translatable(TEXT + "recipe_result", name, tier.capacity()),
                    115,
                    88,
                    INK);
            g.drawCenteredString(
                    font, Component.translatable(TEXT + "requirement", tier.name()), 115, 100, INK);
            var requirements = Component.literal("所需材料");
            for (var cost : tier.costs().entrySet())
                requirements
                        .append("\n")
                        .append(ForgingIngredients.description(cost.getKey()))
                        .append(" ×" + cost.getValue());
            start.setTooltip(net.minecraft.client.gui.components.Tooltip.create(requirements));
        } else if (recipe == null && !menu.input().isEmpty() && menu.output().isEmpty()) {
            g.drawCenteredString(font, Component.translatable(TEXT + "max"), 115, 95, INK);
        }
        int status = menu.status();
        if (status == 0 && recipe == null && menu.input().isEmpty()) status = 6;
        g.drawString(font, Component.translatable(TEXT + "status." + status), 14, 121, INK, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
    }
}
