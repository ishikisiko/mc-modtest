package com.example.yuanxian.client.boss;

/** GUI-space layout, including space reserved by the top-left Qi HUD. */
public record BossBarLayout(int x, int top, int width, int increment) {
    public static final int HEIGHT = 39;
    public static final int COMPACT_HEIGHT = 28;
    public static BossBarLayout at(int screenWidth, int eventY, boolean qiVisible, int qiRight, int qiBottom) {
        return at(screenWidth, eventY, qiVisible, qiRight, qiBottom, false);
    }
    public static BossBarLayout at(int screenWidth, int eventY, boolean qiVisible, int qiRight, int qiBottom,
                                   boolean compact) {
        int wanted = compact ? 208 : Math.max(200, Math.min(300, screenWidth * 3 / 5));
        int width = Math.min(Math.max(1, screenWidth - 32), wanted);
        int x = (screenWidth - width) / 2;
        int top = Math.max(4, eventY - 9);
        if (qiVisible && x - 10 < qiRight + 4 && top < qiBottom + 4) top = qiBottom + 4;
        int height = compact ? COMPACT_HEIGHT : HEIGHT;
        return new BossBarLayout(x, top, width, top + height + 6 - (eventY - 9));
    }
    public int barY() { return top + 20; }
    public int detailsY() { return top + 30; }
    public int fill(float progress) { return Math.round(width * fraction(progress)); }
    public static float fraction(float value) { return Float.isFinite(value) ? Math.clamp(value, 0, 1) : 0; }
}
