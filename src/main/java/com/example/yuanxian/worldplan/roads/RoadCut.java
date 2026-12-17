package com.example.yuanxian.worldplan.roads;

import net.minecraft.core.Direction;

/**
 * 一列的两条对角线分别控制分带和坡向。每个三角形以它接触的方块侧边命名。
 * outer 指向外带占据的角，high 指向踏面较高的角。两者同时存在时必定垂直。
 */
public enum RoadCut {
    PLAIN, FLUSH,
    RISE_NE(null, Corner.NE), RISE_SE(null, Corner.SE), RISE_SW(null, Corner.SW), RISE_NW(null, Corner.NW),
    EDGE_NE(Corner.NE, null), EDGE_SE(Corner.SE, null), EDGE_SW(Corner.SW, null), EDGE_NW(Corner.NW, null),
    NE_SE(Corner.NE, Corner.SE), NE_NW(Corner.NE, Corner.NW),
    SE_SW(Corner.SE, Corner.SW), SE_NE(Corner.SE, Corner.NE),
    SW_NW(Corner.SW, Corner.NW), SW_SE(Corner.SW, Corner.SE),
    NW_NE(Corner.NW, Corner.NE), NW_SW(Corner.NW, Corner.SW),
    BANK_NE(Corner.NE, null, true), BANK_SE(Corner.SE, null, true),
    BANK_SW(Corner.SW, null, true), BANK_NW(Corner.NW, null, true);

    enum Corner {
        NE(1, -1), SE(1, 1), SW(-1, 1), NW(-1, -1);

        final int x, z;
        Corner(int x, int z) {
            this.x = x;
            this.z = z;
        }

        boolean contains(Direction side) {
            return side.getStepX() * x + side.getStepZ() * z > 0;
        }

        static Corner at(int x, int z) {
            if (x > 0) return z > 0 ? SE : NE;
            return z > 0 ? SW : NW;
        }
    }

    private static final RoadCut[] VALUES = values();
    private final Corner outer;
    private final Corner high;
    private final boolean bankUp;

    RoadCut() { this(null, null); }
    RoadCut(Corner outer, Corner high) { this(outer, high, false); }
    RoadCut(Corner outer, Corner high, boolean bankUp) {
        this.outer = outer;
        this.high = high;
        this.bankUp = bankUp;
    }

    static RoadCut of(Corner outer, Corner high, boolean bankUp) {
        for (var cut : VALUES) {
            if (cut.outer == outer && cut.high == high && cut.bankUp == bankUp) return cut;
        }
        throw new IllegalArgumentException("斜切分带和踏步朝向不合法");
    }

    static RoadCut decode(int id) {
        if (id < 0 || id >= VALUES.length) throw new IllegalArgumentException("官道断面编号无效");
        return VALUES[id];
    }

    boolean supports(int band, int feet2) {
        if (this == PLAIN) return true;
        if (this == FLUSH) return band == 2;
        return band < 3 && (!bankUp || band == 2 && (feet2 & 1) != 0);
    }

    public boolean split() { return outer != null || high != null; }

    public int band(int inner, Direction side) {
        return outer != null && outer.contains(side) ? inner + 1 : inner;
    }

    public int height2(int inner, int feet2, Direction side) {
        int height = high != null && !high.contains(side) ? feet2 - 1 : feet2;
        if (outer == null || !outer.contains(side)) return height;
        return switch (inner) {
            case 1 -> height + 1;  // 通行面外半格石缘
            case 2 -> bankUp ? feet2 + 1 : feet2 & ~1;  // 外侧地表收在完整方块高度
            default -> height;
        };
    }

    int upper2(int inner, int feet2) {
        return outer != null && inner == 1 || bankUp ? feet2 + 1 : feet2;
    }

    int lower2(int inner, int feet2) {
        if (high != null) return feet2 - 1;
        return inner == 2 && outer != null && !bankUp ? feet2 & ~1 : feet2;
    }
}
