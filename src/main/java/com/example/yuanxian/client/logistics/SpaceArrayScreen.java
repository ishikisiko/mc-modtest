package com.example.yuanxian.client.logistics;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.logistics.array.SpaceArrayContent;
import com.example.yuanxian.logistics.array.SpaceArrayMenu;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class SpaceArrayScreen extends AbstractContainerScreen<SpaceArrayMenu> {
    private static final int INK = 0xfff0e8d5, DIM = 0xff9aa99d, JADE = 0xffa5d5bc, COPPER = 0xffe7c088;
    private static final int RIM = 0xffa18257, FRAME = 0xff3b3e36, PANEL = 0xff2b3830, FIELD = 0xff1a241f;
    private static final int EDGE = 0xff59685b, SHADOW = 0xff151d18;
    private final ItemStack stone = icon("space_array_stone"), cargo = icon("space_array_cargo_interface"),
            fuel = icon("spirit_stone_interface"), pillar = icon("space_array_pillar_base"), core = icon("space_array_core");
    private final CellButton[] cells = new CellButton[SpaceArrayMenu.CELL_COUNT];
    private final Button[] flow = new Button[3];
    private Button allow, deny;

    public SpaceArrayScreen(SpaceArrayMenu menu, Inventory player, Component title) {
        super(menu, player, title);
        imageWidth = SpaceArrayMenu.WIDTH;
        imageHeight = SpaceArrayMenu.HEIGHT;
    }

    @Override protected void init() {
        super.init();
        for (int i = 0; i < cells.length; i++) {
            var pos = SpaceArrayMenu.offset(i);
            int x = (pos.getY() == -1 ? 12 : 73) + 18 * (pos.getX() + 1);
            cells[i] = addRenderableWidget(new CellButton(i, x, 41 + 18 * (pos.getZ() + 1)));
        }
        button(172, 7, 40, text("warehouse"), () -> send(SpaceArrayMenu.WAREHOUSE), () -> false);
        for (int mode = 0; mode < flow.length; mode++) {
            int value = mode;
            flow[mode] = button(14 + mode * 64, 96, 61, text("mode_" + mode),
                    () -> configure(value), () -> menu.mode() == value);
        }
        allow = button(118, 112, 44, text("allow"), () -> configure(SpaceArrayMenu.ALLOW), () -> !menu.blacklist());
        deny = button(164, 112, 44, text("deny"), () -> configure(SpaceArrayMenu.DENY), menu::blacklist);
        refreshControls();
    }

    private Button button(int x, int y, int width, Component label, Runnable action, BooleanSupplier selected) {
        return addRenderableWidget(new PanelButton(leftPos + x, topPos + y, width, 14, label, action, selected));
    }

    private void configure(int action) {
        if (menu.selected() >= 0) send(SpaceArrayMenu.configAction(menu.selected(), action));
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private void refreshControls() {
        for (int i = 0; i < cells.length; i++) cells[i].refresh(menu.role(i));
        boolean cargoSelected = menu.role(menu.selected()) == SpaceArrayMenu.CARGO;
        for (Button button : flow) {
            button.visible = cargoSelected;
            button.active = cargoSelected && menu.configurable();
        }
        allow.visible = deny.visible = cargoSelected;
        allow.active = deny.active = cargoSelected && menu.configurable() && menu.filtered();
    }

    @Override public void render(GuiGraphics draw, int mouseX, int mouseY, float tick) {
        refreshControls();
        super.render(draw, mouseX, mouseY, tick);
        renderTooltip(draw, mouseX, mouseY);
        if (hoveredSlot != null && hoveredSlot.x == 18 && hoveredSlot.y == 110
                && !hoveredSlot.hasItem() && menu.getCarried().isEmpty())
            draw.renderTooltip(font, text("plugin_hint"), mouseX, mouseY);
    }

    @Override protected void renderBg(GuiGraphics draw, float tick, int mouseX, int mouseY) {
        box(draw, -1, -1, imageWidth + 1, imageHeight + 1, SHADOW);
        box(draw, 0, 0, imageWidth, imageHeight, RIM);
        box(draw, 1, 1, imageWidth - 1, imageHeight - 1, FRAME);
        box(draw, 4, 4, 216, 24, PANEL);
        box(draw, 8, 28, 129, 95, PANEL);
        box(draw, 133, 28, 212, 95, PANEL);
        box(draw, 8, 95, 212, 152, 0xff303e35);
        box(draw, 8, 155, 212, 235, 0xff343931);
        draw.renderFakeItem(core, leftPos + 9, topPos + 6);
        for (int z = 0; z < 3; z++) for (int x = 0; x < 3; x++) {
            if ((x + z) % 2 != 0) continue;
            int px = 73 + x * 18, py = 41 + z * 18;
            box(draw, px, py, px + 17, py + 17, EDGE);
            box(draw, px + 1, py + 1, px + 16, py + 16, FIELD);
            draw.renderFakeItem(x == 1 ? core : pillar, leftPos + px, topPos + py);
        }
        for (var slot : menu.slots) if (slot.isActive()) well(draw, slot.x, slot.y);
        if (menu.role(menu.selected()) == SpaceArrayMenu.CARGO && !menu.filtered()) {
            for (int column = 0; column < 9; column++) {
                int x = 30 + 18 * column;
                box(draw, x, 134, x + 16, 150, PANEL);
            }
        }
    }

    private void well(GuiGraphics draw, int x, int y) {
        box(draw, x - 1, y - 1, x + 17, y + 17, EDGE);
        box(draw, x - 1, y - 1, x + 16, y + 16, SHADOW);
        box(draw, x, y, x + 16, y + 16, FIELD);
    }

    private void box(GuiGraphics draw, int x, int y, int right, int bottom, int color) {
        draw.fill(leftPos + x, topPos + y, leftPos + right, topPos + bottom, color);
    }

    @Override protected void renderLabels(GuiGraphics draw, int mouseX, int mouseY) {
        draw.drawString(font, title, 29, 11, INK, false);
        draw.drawString(font, text(menu.formed() ? "formed" : "unformed"), 103, 11, menu.formed() ? JADE : COPPER, false);
        draw.drawString(font, text("lower"), 13, 31, DIM, false);
        draw.drawString(font, text("middle"), 74, 31, DIM, false);
        draw.drawString(font, text("reserve", menu.fuel()), 139, 31, JADE, false);
        int selection = menu.selected();
        int role = menu.role(selection);
        if (role == SpaceArrayMenu.CARGO || role == SpaceArrayMenu.FUEL) {
            var p = SpaceArrayMenu.offset(selection);
            draw.drawString(font, roleName(role), 139, 46, INK, false);
            draw.drawString(font, Component.literal(p.getX() + ", " + p.getY() + ", " + p.getZ()), 139, 59, DIM, false);
            if (menu.direction() != null) {
                draw.drawString(font, text("face", text("side_" + menu.direction().getName())), 139, 72, DIM, false);
            }
        } else {
            draw.drawString(font, text("choose"), 139, 49, DIM, false);
        }
        if (role == SpaceArrayMenu.CARGO) {
            draw.drawString(font, text(menu.filtered() ? "plugin_on" : "plugin_off"), 42, 114,
                    menu.filtered() ? JADE : DIM, false);
            if (menu.configurable() && menu.filtered()) {
                draw.drawString(font, text("rule_hint"), 30, 152, DIM, false);
            } else if (!menu.configurable()) {
                draw.drawString(font, text("locked"), 30, 136, COPPER, false);
            }
        } else if (role == SpaceArrayMenu.FUEL) {
            draw.drawString(font, text("fuel_input"), 16, 110, JADE, false);
            draw.drawString(font, text("port_reserve", menu.stored()), 16, 127, INK, false);
        }
    }

    private static ItemStack icon(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, id)));
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.yuanxian.space_array." + key, args);
    }

    private static Component roleName(int role) {
        return text(switch (role) {
            case SpaceArrayMenu.CARGO -> "cargo_port";
            case SpaceArrayMenu.FUEL -> "fuel_port";
            case SpaceArrayMenu.STONE -> "stone";
            default -> "empty";
        });
    }

    private class PanelButton extends Button {
        private final BooleanSupplier selected;

        PanelButton(int x, int y, int width, int height, Component title, Runnable action, BooleanSupplier selected) {
            super(x, y, width, height, title, ignored -> action.run(), DEFAULT_NARRATION);
            this.selected = selected;
        }

        @Override protected void renderWidget(GuiGraphics draw, int mouseX, int mouseY, float tick) {
            boolean lit = active && selected.getAsBoolean();
            boolean hovered = active && isHoveredOrFocused();
            int x = getX(), y = getY(), right = x + getWidth(), lower = y + getHeight();
            draw.fill(x, y, right, lower, hovered ? INK : lit ? JADE : EDGE);
            draw.fill(x + 1, y + 1, right - 1, lower - 1, lit ? 0xff40594c : hovered ? 0xff465448 : FIELD);
            label(draw, x, y, right, lit);
        }

        void label(GuiGraphics draw, int x, int y, int right, boolean lit) {
            draw.drawCenteredString(font, getMessage(), (x + right) / 2, y + 3, !active ? DIM : lit ? JADE : INK);
        }
    }

    private final class CellButton extends PanelButton {
        private int role = -1;

        CellButton(int id, int x, int y) {
            super(leftPos + x, topPos + y, 17, 17, text("empty"), () -> send(SpaceArrayMenu.SELECT + id),
                    () -> menu.selected() == id);
        }

        void refresh(int value) {
            if (role == value) return;
            role = value;
            active = role == SpaceArrayMenu.CARGO || role == SpaceArrayMenu.FUEL;
            setMessage(roleName(role));
            setTooltip(active ? Tooltip.create(getMessage()) : null);
        }

        @Override void label(GuiGraphics draw, int x, int y, int right, boolean lit) {
            var stack = switch (role) {
                case SpaceArrayMenu.CARGO -> cargo;
                case SpaceArrayMenu.FUEL -> fuel;
                case SpaceArrayMenu.STONE -> stone;
                default -> ItemStack.EMPTY;
            };
            if (!stack.isEmpty()) draw.renderFakeItem(stack, x, y);
            if (lit) draw.fill(x + 2, y + 14, right - 2, y + 16, role == SpaceArrayMenu.CARGO ? COPPER : JADE);
        }
    }

    @EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
    public static final class ClientEvents {
        @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
            event.register(SpaceArrayContent.MENU.get(), SpaceArrayScreen::new);
        }
    }
}
