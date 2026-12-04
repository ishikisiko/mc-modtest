package com.example.yuanxian.client.talisman.array;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** Keyboard focus, narration and input for a part drawn on the machine. */
final class TalismanArrayButton extends Button {
    interface Painter {
        void draw(GuiGraphics g, int x, int y, boolean hover);
    }

    private final Painter painter;
    private String description = "";

    TalismanArrayButton(int x, int y, int w, int h, Runnable action, Painter painter) {
        super(x, y, w, h, Component.empty(), ignored -> action.run(), DEFAULT_NARRATION);
        this.painter = painter;
    }

    void describe(String hint) {
        describe(hint, true);
    }

    void describe(String hint, boolean showTooltip) {
        if (description.equals(hint)) return;
        description = hint;
        Component text = Component.literal(hint);
        setMessage(text);
        setTooltip(showTooltip ? Tooltip.create(text) : null);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        painter.draw(g, getX(), getY(), active && isHoveredOrFocused());
    }
}
