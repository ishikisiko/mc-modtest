package com.example.yuanxian.client.combat;

import com.example.yuanxian.quickuse.QuickSlots;

/** 按住时用 GUI 像素累计相对位移，松开后不把位移交给镜头。 */
final class QuickWheel {
    static final int HOLD_MS = 200;
    static final int CANCEL_RADIUS = 9, RADIUS = 40;
    private long pressedAt = -1;
    private double x, y;

    void press(long now) {
        if (pressedAt >= 0) return;
        pressedAt = now;
        x = y = 0;
    }

    boolean open(long now) {
        return pressedAt >= 0 && now - pressedAt >= HOLD_MS;
    }

    void cancel() { pressedAt = -1; }
    double x() { return x; }
    double y() { return y; }

    void move(double dx, double dy) {
        x += dx;
        y += dy;
        double length = Math.hypot(x, y);
        if (length > RADIUS) {
            x *= RADIUS / length;
            y *= RADIUS / length;
        }
    }

    int selected() {
        if (Math.hypot(x, y) < CANCEL_RADIUS) return -1;
        double angle = Math.atan2(x, -y);
        return Math.floorMod((int) Math.round(angle * QuickSlots.WHEEL_SIZE / Math.TAU), QuickSlots.WHEEL_SIZE);
    }

    int release(long now, int last) {
        if (pressedAt < 0) return -1;
        int choice = open(now) ? selected() : last;
        cancel();
        return choice;
    }
}
