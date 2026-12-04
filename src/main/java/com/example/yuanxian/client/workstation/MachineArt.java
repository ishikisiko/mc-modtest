package com.example.yuanxian.client.workstation;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/**
 * Work surfaces and movable parts use GUI pixels. Player inventory artwork is drawn by
 * WorkstationScreen.
 */
public final class MachineArt {
    public static final int INK = 0xFF342E2B, MUTED = 0xFF655A51, FAINT = 0xFF81776B;
    public static final int COPPER = 0xFF92563C, HEAT = 0xFFD27B42, RUNE = 0xFF786381;
    public static final int EDGE = 0xFF73675F, WELL = 0xFF9D958B, LIGHT = 0xFFE7DAC2;

    public enum Face {
        IRON,
        BRONZE,
        CLAY,
        WOOD,
        SLATE,
        PAPER;
        private final ResourceLocation texture = sprite(name().toLowerCase(Locale.ROOT));
    }

    public enum Part {
        FIRE,
        POT,
        RETORT,
        CRUCIBLE,
        HAMMER,
        ANVIL,
        BELLOWS,
        CLAMP,
        SPOOL,
        BRUSH,
        RUNE,
        SEAL,
        DRILL,
        CONDENSER,
        COIL,
        SHUTTLE,
        BOOK,
        GEAR,
        LEVER,
        WHEEL,
        SLIP,
        LEFT,
        RIGHT,
        BACK,
        MARK;
        private final ResourceLocation texture = sprite(name().toLowerCase(Locale.ROOT) + "_part");
    }

    private static final ResourceLocation LEVER_UP =
            ResourceLocation.fromNamespaceAndPath("yuanxian", "talisman/lever_up");
    private static final ResourceLocation LEVER_DOWN =
            ResourceLocation.fromNamespaceAndPath("yuanxian", "talisman/lever_down");

    private static final ResourceLocation SHEET = sprite("drawing_sheet");
    private static final ResourceLocation FIREBOX = sprite("firebox");
    private static final ResourceLocation FIREBOX_LOW = sprite("firebox_low");
    private static final ResourceLocation FIREBOX_HIGH = sprite("firebox_high");

    private MachineArt() {}

    private static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath("yuanxian", "workstation/" + name);
    }

    public static void face(GuiGraphics g, Face face, int x, int y, int w, int h) {
        g.blitSprite(face.texture, x, y, w, h);
    }

    public static void casework(GuiGraphics g, Face face, int x, int y, int w, int h) {
        face(g, face, x, y, w, h);
        g.fill(x + 5, y + 21, x + w - 5, y + 22, 0x88766658);
        g.fill(x + 5, y + 22, x + w - 5, y + 23, 0x88EEE3CD);
    }

    public static void bevel(
            GuiGraphics g, int x, int y, int w, int h, int face, int top, int shadow) {
        g.fill(x, y, x + w, y + h, shadow);
        g.fill(x, y, x + w - 1, y + h - 1, top);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, face);
    }

    public static void socket(GuiGraphics g, int x, int y) {
        bevel(g, x - 1, y - 1, 18, 18, WELL, 0xFF605B5A, LIGHT);
    }

    public static void trough(
            GuiGraphics g, int x, int y, int w, int h, int value, int max, int ink) {
        bevel(g, x, y, w, h, 0xFF918A80, 0xFF605951, LIGHT);
        if (max <= 0 || value <= 0) return;
        int filled = (int) Math.min(w - 2, (long) (w - 2) * value / max);
        if (filled > 0) g.fill(x + 1, y + 1, x + 1 + filled, y + h - 1, ink);
    }

    public static void item(GuiGraphics g, ItemStack stack, int x, int y, int size) {
        if (stack.isEmpty()) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(size / 16f, size / 16f, 1);
        g.renderFakeItem(stack, 0, 0);
        g.pose().popPose();
    }

    public static void mark(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + 4, y + 1, color);
        g.fill(x, y, x + 1, y + 4, color);
        g.fill(x + w - 4, y + h - 1, x + w, y + h, color);
        g.fill(x + w - 1, y + h - 4, x + w, y + h, color);
    }

    public static void drawingSheet(GuiGraphics g, int x, int y, int width, int height) {
        g.blitSprite(SHEET, x, y, width, height);
    }

    public static void firebox(GuiGraphics g, int x, int y, boolean burning, int progress) {
        var texture = !burning ? FIREBOX : progress % 4 < 2 ? FIREBOX_LOW : FIREBOX_HIGH;
        g.blitSprite(texture, x, y, 49, 24);
    }

    public static void part(GuiGraphics g, Part part, int x, int y, int size, boolean engaged) {
        switch (part) {
            case LEVER -> {
                int width = Math.max(1, size * 22 / 34);
                g.blitSprite(
                        engaged ? LEVER_UP : LEVER_DOWN, x + (size - width) / 2, y, width, size);
            }
            case MARK -> {
                int cy = y + size / 2;
                g.fill(x + 3, cy - 1, x + size - 3, cy + 1, engaged ? COPPER : FAINT);
                if (engaged) g.fill(x + size / 2 - 1, cy - 3, x + size / 2 + 1, cy + 3, COPPER);
            }
            default -> g.blitSprite(part.texture, x, y, size, size);
        }
    }
}
