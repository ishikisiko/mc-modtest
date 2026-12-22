package com.example.yuanxian.client.combat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * 长刃血条和对锋韧性条。坐标以韧性条中心为原点，一格是一个像素块，所有外形都落在整格上。
 * 样式稿见 docs/features/previews/poise-bar-20261222.html，两边的格数、配色和时长一致。
 */
final class EnemyBarPainter {
    private static final int INK = 0x110F12, TRIM = 0xD6BE91, WHITE = 0xFFFAE8, SCAR = 0xE2C486;
    private static final float[] GOLD_AT = {0, .3F, .66F, 1};
    private static final int[] GOLD = {0xFDE8A4, 0xF6B842, 0xE86022, 0xE82222};
    private static final float[] THIRDS = {0, .5F, 1};
    private static final int[] BLOOD = {0x681B24, 0xAC3430, 0xE67A58};
    private static final int[] STEEL = {0x4E5C66, 0x96AAB4, 0x5C6C78};
    private static final int HEALTH_WIDTH = 84, HEALTH_HEIGHT = 5, HEALTH_Y = -12;

    private final GuiGraphics g;
    private final float alpha;

    private EnemyBarPainter(GuiGraphics g, float alpha) {
        this.g = g;
        this.alpha = alpha;
    }

    static void paint(GuiGraphics g, EnemyBar bar, boolean health, boolean poise, float seconds) {
        if (health && !bar.boss && bar.healthAlpha * bar.sight > .01F)
            new EnemyBarPainter(g, bar.healthAlpha * bar.sight).health(bar);
        if (poise && bar.poiseAlpha * bar.sight > .01F)
            new EnemyBarPainter(g, bar.poiseAlpha * bar.sight).poise(bar, seconds);
    }

    private void health(EnemyBar bar) {
        int left = -HEALTH_WIDTH / 2;
        for (int i = 0; i < HEALTH_WIDTH; i++) outline(left + i, HEALTH_Y, healthHeight(i), INK);
        for (int i = 0; i < HEALTH_WIDTH; i++) {
            int x = left + i, h = healthHeight(i);
            float t = i / (HEALTH_WIDTH - 1F);
            boolean lit = bar.health > 0 && t <= bar.health, scar = !lit && bar.healthTrail > 0 && t <= bar.healthTrail;
            int color = lit ? ramp(THIRDS, BLOOD, t) : SCAR;
            for (int row = 0; row < h; row++) {
                float v = h < 2 ? .3F : row / (h - 1F);
                int c;
                if (lit || scar) {
                    c = row == 0 && h > 1 ? mix(color, WHITE, .36F) : mix(color, INK, v * .34F);
                    if (lit && bar.health < 1 && t > bar.health - 2F / HEALTH_WIDTH) c = mix(c, WHITE, .55F);
                } else c = mix(0x1E1A1E, 0x3E3638, v);
                rect(x, HEALTH_Y + row, 1, 1, c, 1);
            }
            if (!lit && !scar && h > 1) rect(x, HEALTH_Y, 1, 1, TRIM, .4F);
        }
    }

    /** 两头沿下缘收尖，上缘保持平直。 */
    private static int healthHeight(int i) {
        return Mth.clamp(1 + Math.round(Math.min(i, HEALTH_WIDTH - 1 - i) * .45F), 1, HEALTH_HEIGHT);
    }

    private void poise(EnemyBar bar, float seconds) {
        boolean broken = bar.phase == EnemyBar.Phase.BROKEN, guard = bar.phase == EnemyBar.Phase.GUARD;
        int length = Math.round((bar.boss ? 46 : 37) * bar.grow), gap = bar.boss ? 6 : 5, full = bar.boss ? 9 : 7;
        float apart = broken ? 1 - (float) Math.pow(1 - Mth.clamp(bar.time / .16F, 0, 1), 3)
                : guard ? 1 - Mth.clamp(bar.time / .12F, 0, 1) : 0;
        float flash = broken ? 1 - Mth.clamp(bar.time / .14F, 0, 1) : 0;
        float hot = broken || guard ? 0 : Mth.clamp((bar.poise - .72F) / .1F, 0, 1);
        float beat = .5F + .5F * Mth.sin(seconds * 11);
        int edge = bar.slow ? mix(TRIM, WHITE, beat * .35F) : guard ? 0x8096A2 : INK;
        int[] heights = new int[length];
        for (int i = 0; i < length; i++)
            heights[i] = Math.max(1, Math.round(full * Math.min(1, .4F + i * .12F) * (1 - (float) Math.pow(i / (length - 1F), 2.6))));

        for (int side = -1; side <= 1; side += 2) {
            int dx = Math.round(side * 4 * apart), dy = Math.round((side > 0 ? 3 : 1) * apart);
            if (hot > 0) {
                float glow = (.16F + .2F * beat) * hot;
                for (int i = 0; i < length; i++) {
                    int x = side * (gap + i) + dx, h = heights[i], y = dy - h / 2;
                    rect(x - 2, y - 1, 5, h + 2, GOLD[3], glow);
                    rect(x - 1, y - 2, 3, h + 4, GOLD[3], glow);
                }
            }
            if (bar.slow) for (int i = 0; i < length; i++) {
                int x = side * (gap + i) + dx, h = heights[i], y = dy - h / 2;
                rect(x - 2, y, 5, h, edge, 1);
                rect(x, y - 2, 1, h + 4, edge, 1);
            }
            for (int i = 0; i < length; i++)
                outline(side * (gap + i) + dx, dy - heights[i] / 2, heights[i], guard ? edge : INK);
            for (int i = 0; i < length; i++) column(bar, i, length, side * (gap + i) + dx, dy - heights[i] / 2, heights[i], hot * beat, flash);
        }
        gem(bar.boss ? 5 : 4, bar.slow ? edge : INK, guard ? 0x96AAB4 : broken ? mix(GOLD[1], WHITE, flash)
                : hot > 0 ? mix(GOLD[2], WHITE, beat) : bar.slow ? 0xFADC96 : 0xCEA65C, Math.max(flash, beat * hot));
        if (broken && bar.time < .5F) shards(bar.time);
    }

    private void column(EnemyBar bar, int i, int length, int x, int y, int h, float pulse, float flash) {
        float t = i / (length - 1F), opacity = 1;
        int color = -1;
        switch (bar.phase) {
            case BROKEN -> { if (t <= bar.remaining()) color = mix(ramp(GOLD_AT, GOLD, t * .7F), WHITE, .35F + .65F * flash); }
            case GUARD -> {
                color = ramp(THIRDS, STEEL, t);
                opacity = .95F - .55F * Mth.clamp((bar.guardProgress() - .8F) / .2F, 0, 1);
            }
            case HIT -> {
                if (bar.poiseTrail > 0 && t <= bar.poiseTrail) {
                    color = ramp(GOLD_AT, GOLD, t);
                    if (t > bar.poise) opacity = .75F;
                    else if (t > Math.min(bar.poise, bar.poiseTrail) - 2F / length) color = mix(color, WHITE, .7F);
                    color = mix(color, WHITE, .22F * pulse);
                } else if (bar.poise > 0 && t <= bar.poise) color = WHITE;
            }
        }
        if (bar.clink > 0) color = mix(color < 0 ? INK : color, WHITE, bar.clink * .8F);
        for (int row = 0; row < h; row++) {
            float v = h < 2 ? 0 : row / (h - 1F);
            rect(x, y + row, 1, 1, mix(0x1E1A1E, 0x423A3C, v), 1);
            if (color < 0) continue;
            int c = h < 2 ? color : row == 0 ? mix(color, WHITE, .42F) : row == h - 1 ? mix(color, INK, .42F)
                    : mix(mix(color, WHITE, .1F), mix(color, INK, .16F), v);
            rect(x, y + row, 1, 1, c, opacity);
        }
        if (color < 0 && h > 1) rect(x, y, 1, 1, TRIM, .4F);
    }

    private void gem(int radius, int edge, int core, float shine) {
        for (int y = -radius - 1; y <= radius + 1; y++) {
            int half = radius + 1 - Math.abs(y);
            rect(-half, y, 2 * half + 1, 1, edge, 1);
        }
        for (int y = -radius; y <= radius; y++) {
            int half = radius - Math.abs(y);
            rect(-half, y, 2 * half + 1, 1, mix(core, y < 0 ? WHITE : INK, Math.abs(y) / (float) radius * .45F), 1);
        }
        if (shine > 0) rect(-1, -1, 3, 3, WHITE, shine);
    }

    private void shards(float time) {
        for (int i = 0; i < 18; i++) {
            float angle = i * 2.399F, speed = 14 + i * 37 % 23;
            int size = i % 4 == 0 ? 2 : 1, tone = i % 3;
            rect(Math.round(Mth.cos(angle) * speed * time * 2.2F),
                    Math.round(Mth.sin(angle) * speed * time * 1.3F + 70 * time * time), size, size,
                    tone == 0 ? WHITE : ramp(GOLD_AT, GOLD, tone * .4F), 1 - Mth.clamp((time - .3F) / .2F, 0, 1));
        }
    }

    private void outline(int x, int y, int h, int color) {
        rect(x - 1, y, 3, h, INK, 1);
        rect(x, y - 1, 1, h + 2, color, 1);
    }

    private void rect(int x, int y, int width, int height, int rgb, float opacity) {
        int a = Math.round(255 * alpha * opacity);
        if (a > 0) g.fill(x, y, x + width, y + height, a << 24 | rgb);
    }

    private static int ramp(float[] stops, int[] colors, float t) {
        for (int i = 1; i < stops.length; i++)
            if (t <= stops[i]) return mix(colors[i - 1], colors[i], (t - stops[i - 1]) / (stops[i] - stops[i - 1]));
        return colors[colors.length - 1];
    }

    private static int mix(int from, int to, float t) {
        t = Mth.clamp(t, 0, 1);
        int r = Math.round(Mth.lerp(t, from >> 16 & 255, to >> 16 & 255));
        int green = Math.round(Mth.lerp(t, from >> 8 & 255, to >> 8 & 255));
        int b = Math.round(Mth.lerp(t, from & 255, to & 255));
        return r << 16 | green << 8 | b;
    }
}
