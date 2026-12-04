package com.example.yuanxian.client.workstation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * A tangible tool, selector or recipe entry. Its bounds also serve keyboard focus and narration.
 */
public class MachineControl extends Button {
    private final MachineArt.Part part;
    private final BooleanSupplier engaged;
    private Supplier<ItemStack> item;
    private Tooltip automatic;

    public MachineControl(
            int x,
            int y,
            int w,
            int h,
            MachineArt.Part part,
            Component label,
            OnPress action,
            BooleanSupplier engaged) {
        super(x, y, w, h, label, action, DEFAULT_NARRATION);
        this.part = part;
        this.engaged = engaged;
        setMessage(label);
    }

    public MachineControl(
            int x, int y, int w, int h, MachineArt.Part part, Component label, OnPress action) {
        this(x, y, w, h, part, label, action, () -> false);
    }

    public MachineControl item(Supplier<ItemStack> icon) {
        item = icon;
        return this;
    }

    @Override
    public void setMessage(Component label) {
        if (automatic != getTooltip()) {
            super.setMessage(label);
            return;
        }
        if (!label.equals(getMessage()) || automatic == null && !label.getString().isEmpty()) {
            automatic = label.getString().isEmpty() ? null : Tooltip.create(label);
            setTooltip(automatic);
        }
        super.setMessage(label);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        boolean selected = engaged.getAsBoolean();
        boolean hover =
                active
                        && (isHovered()
                                || isFocused()
                                        && Minecraft.getInstance().getLastInputType().isKeyboard());
        var font = Minecraft.getInstance().font;
        boolean iconOnly =
                w <= h + 8
                        || w <= 23
                        || w < 42
                                && (part == MachineArt.Part.LEFT
                                        || part == MachineArt.Part.RIGHT
                                        || part == MachineArt.Part.BACK);
        int size = Math.max(7, Math.min(Math.min(h, w) - 2, iconOnly ? 64 : 24));
        int px = iconOnly ? x + (w - size) / 2 : x + 2, py = y + (h - size) / 2;
        if (item != null) MachineArt.item(g, item.get(), px, py, size);
        else MachineArt.part(g, part, px, py, size, selected);
        if (!iconOnly) {
            int space = w - size - 6;
            String name = getMessage().getString();
            if (font.width(name) > space)
                name = font.plainSubstrByWidth(name, Math.max(0, space - font.width("…"))) + "…";
            g.drawString(
                    font,
                    name,
                    x + size + 4,
                    y + (h - 8) / 2,
                    active ? (selected ? MachineArt.COPPER : MachineArt.INK) : MachineArt.FAINT,
                    false);
        }
        if (hover || selected)
            MachineArt.mark(
                    g,
                    px - 1,
                    py - 1,
                    size + 2,
                    size + 2,
                    selected ? MachineArt.COPPER : MachineArt.EDGE);
    }
}
