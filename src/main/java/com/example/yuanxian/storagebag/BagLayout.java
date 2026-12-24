package com.example.yuanxian.storagebag;

/** 窗口尺寸使用缩放后的 GUI 像素。下方给原版背包留 87 像素，面板之间留 3 像素。 */
public record BagLayout(int columns, int rows, int width, int height) {
    public static final int SLOT = 18;
    public static final int LEDGER_COLUMN = 260;
    public static final int LEDGER_ROW = 22;
    private static final int INVENTORY = 87 + 3;
    private static final int GRID_FRAME = 14;
    private static final int GRID_HEADER = 27;
    private static final int GRID_BOTTOM = 5;
    private static final int PAGER = 18;
    private static final int LEDGER_FRAME = 38;

    public static BagLayout storage(int capacity, int width, int height) {
        int base = INVENTORY + GRID_HEADER + GRID_BOTTOM;
        int maxRows = Math.max(1, (height - base) / SLOT);
        int maxColumns = Math.max(StorageBagRules.COLUMNS, (width - GRID_FRAME) / SLOT);
        int columns = Math.max(StorageBagRules.COLUMNS, Math.ceilDiv(capacity, maxRows));
        int rows = Math.ceilDiv(capacity, columns);
        if (columns > maxColumns) {
            // 翻页栏只在确实放不下时占一行。用能达到最少页数的最窄布局。
            base += PAGER;
            rows = Math.max(1, (height - base) / SLOT);
            int pages = Math.ceilDiv(capacity, maxColumns * rows);
            columns = Math.max(StorageBagRules.COLUMNS, Math.ceilDiv(capacity, pages * rows));
        }
        return new BagLayout(columns, rows, GRID_FRAME + columns * SLOT, base + rows * SLOT);
    }

    public static BagLayout stones(int entries, int width, int height) {
        int base = INVENTORY + LEDGER_FRAME;
        int maxRows = Math.max(1, (height - base) / LEDGER_ROW);
        int maxColumns = Math.max(1, width / LEDGER_COLUMN);
        int columns = Math.clamp(Math.ceilDiv(entries, maxRows), 1, maxColumns);
        int rows = Math.min(maxRows, Math.max(3, Math.ceilDiv(entries, columns)));
        return new BagLayout(columns, rows, columns * LEDGER_COLUMN, base + rows * LEDGER_ROW);
    }

    public int pageSize() { return columns * rows; }
    public int inventoryX() { return (width - 162) / 2 + 1; }
    public int inventoryY() { return height - 82; }
    public int gridX(int cell) { return GRID_FRAME / 2 + 1 + cell % columns * SLOT; }
    public int gridY(int cell) { return height - INVENTORY - GRID_BOTTOM - rows * SLOT + cell / columns * SLOT; }
    public int ledgerX(int cell) { return cell / rows * LEDGER_COLUMN; }
    public int ledgerY(int cell) { return 27 + cell % rows * LEDGER_ROW; }
}
