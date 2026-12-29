package com.example.yuanxian.client.cultivation;

/** 六列依次对应 1 至 6 点。按当前最长一列分配行高，保留底部操作区。 */
public record AwakeningLayout(Rect frame, Rect roots, Rect grid, Rect summary,
                              Rect back, Rect confirm, Rect close) {
    public static final int TIERS = 6;

    public record Rect(int x, int y, int width, int height) {
        public int right() { return x + width; }
        public int bottom() { return y + height; }
        public boolean contains(double px, double py) {
            return px >= x && px < right() && py >= y && py < bottom();
        }
    }

    public static AwakeningLayout at(int width, int height) {
        return fit(width, height, 568, 342);
    }

    public static AwakeningLayout forOptions(int width, int height, int count) {
        int rows = Math.max(1, Math.ceilDiv(count, 3));
        return fit(width, height, 380, 88 + rows * 34);
    }

    private static AwakeningLayout fit(int width, int height, int maxWidth, int maxHeight) {
        int w = Math.min(maxWidth, width - 16), h = Math.min(maxHeight, height - 16);
        int x = (width - w) / 2, y = (height - h) / 2;
        int inner = w - 16, footer = y + h - 27;
        int button = Math.clamp(inner / 5, 58, 94);
        int actionX = x + w - 8 - button;
        return new AwakeningLayout(new Rect(x, y, w, h),
                new Rect(x + 8, y + 24, inner, 13),
                new Rect(x + 8, y + 55, inner, h - 88),
                new Rect(x + 8, footer + 5, inner - 2 * button - 12, 10),
                new Rect(actionX - button - 5, footer, button, 19),
                new Rect(actionX, footer, button, 19),
                new Rect(x + w - 22, y + 5, 15, 15));
    }

    public int capacity() { return Math.max(1, (grid.height + 2) / 14); }

    public Rect card(int column, int row, int rows) {
        return cell(column, row, TIERS, rows);
    }

    public Rect option(int index, int count) {
        if (count < 1 || index < 0 || index >= count) throw new IllegalArgumentException("选择项越界");
        int columns = Math.min(3, count);
        int rows = Math.ceilDiv(count, columns);
        int stride = Math.min(34, grid.height / rows);
        int cell = Math.min(144, grid.width / columns);
        int left = grid.x + (grid.width - columns * cell) / 2;
        int top = grid.y + (grid.height - rows * stride) / 2;
        return new Rect(left + index % columns * cell, top + index / columns * stride, cell - 4, stride - 4);
    }

    private Rect cell(int column, int row, int columns, int rows) {
        if (column < 0 || column >= columns || row < 0 || row >= rows)
            throw new IllegalArgumentException("天命卡片位置越界");
        int gap = grid.width < 380 ? 2 : 4;
        int left = grid.x + column * (grid.width + gap) / columns;
        int right = grid.x + (column + 1) * (grid.width + gap) / columns - gap;
        int top = grid.y + row * (grid.height + 2) / rows;
        int bottom = grid.y + (row + 1) * (grid.height + 2) / rows - 2;
        return new Rect(left, top, right - left, bottom - top);
    }
}
