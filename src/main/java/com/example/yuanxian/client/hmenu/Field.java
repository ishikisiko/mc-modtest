package com.example.yuanxian.client.hmenu;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.StringUtil;
import org.lwjgl.glfw.GLFW;

/** 单行输入框。输入法上屏的字由 typed 收进来。 */
final class Field {
    private final int most;
    String text = "";
    boolean focused;
    private int caret;
    private long movedAt;

    Field(int most) { this.most = most; }

    void set(String value) {
        text = value;
        caret = value.length();
    }

    void focus(boolean yes) {
        focused = yes;
        movedAt = Util.getMillis();
    }

    boolean typed(char code) {
        if (!focused || !StringUtil.isAllowedChatCharacter(code)) return false;
        insert(String.valueOf(code));
        return true;
    }

    private void insert(String more) {
        String clean = StringUtil.filterText(more);
        clean = clean.substring(0, Math.min(clean.length(), most - text.length()));
        text = text.substring(0, caret) + clean + text.substring(caret);
        caret += clean.length();
        movedAt = Util.getMillis();
    }

    private void delete(int from, int to) {
        if (from < 0 || to > text.length()) return;
        text = text.substring(0, from) + text.substring(to);
        caret = from;
    }

    void key(int key) {
        movedAt = Util.getMillis();
        if (Screen.isPaste(key)) insert(Minecraft.getInstance().keyboardHandler.getClipboard());
        else switch (key) {
            case GLFW.GLFW_KEY_BACKSPACE -> delete(Screen.hasControlDown() ? 0 : caret - 1, caret);
            case GLFW.GLFW_KEY_DELETE -> delete(caret, caret + 1);
            case GLFW.GLFW_KEY_LEFT -> caret = Math.max(0, caret - 1);
            case GLFW.GLFW_KEY_RIGHT -> caret = Math.min(text.length(), caret + 1);
            case GLFW.GLFW_KEY_HOME -> caret = 0;
            case GLFW.GLFW_KEY_END -> caret = text.length();
            default -> { }
        }
    }

    /** 点在框里某处：光标落到最近的字缝。 */
    void place(Ui ui, double offset, double size) {
        int best = 0;
        double near = Double.MAX_VALUE;
        for (int i = 0; i <= text.length(); i++) {
            double gap = Math.abs(ui.measure(text.substring(0, i), size, false) - offset);
            if (gap < near) {
                near = gap;
                best = i;
            }
        }
        caret = best;
    }

    void draw(Ui ui, double x, double middle, double width, double size, String hint) {
        double base = Ui.baseline(middle, size, false);
        if (text.isEmpty() && !focused) {
            ui.text(hint, x, base, size, false, 0xff8d888c);
            return;
        }
        // 太长时跟着光标走。
        int from = 0;
        while (from < caret && ui.measure(text.substring(from, caret), size, false) > width - 4) from++;
        int to = text.length();
        while (to > caret && ui.measure(text.substring(from, to), size, false) > width) to--;
        ui.text(text.substring(from, to), x, base, size, false, 0xffece7df);
        if (focused && (Util.getMillis() - movedAt) / 500 % 2 == 0)
            ui.fill(x + ui.measure(text.substring(from, caret), size, false) + 1, middle - size * .56, 2, size * 1.12, Board.ACCENT);
    }
}
