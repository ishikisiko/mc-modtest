package com.example.yuanxian.worldplan.atlas;

import java.awt.image.BufferedImage;

/** 舆图像素图标。# 用主色，o 用纸色，r 用朱色；四周自动加一圈纸色描边。 */
public enum AtlasIcon {
    CITY(0x9f4e38,
            "...rrrrr...",
            "..rrrrrrr..",
            ".rrrrrrrrr.",
            "...r.o.r...",
            ".rrrrrrrrr.",
            "rrrrrrrrrrr",
            ".r#######r.",
            ".###ooo###.",
            ".###ooo###.",
            ".###ooo###."),
    SECT(0x405e70,
            ".#########.",
            "###########",
            "..#.....#..",
            "..#######..",
            "..#.....#..",
            "..#.....#..",
            "..#.....#..",
            "..#.....#..",
            ".###...###."),
    PAGODA(0x343e37,
            ".....#.....",
            "....###....",
            "..#######..",
            "....#o#....",
            ".#########.",
            "...##o##...",
            "###########",
            "..###o###..",
            "..###o###..",
            ".#########."),
    TOMB(0x343e37,
            "...#####...",
            "..##ooo##..",
            ".##ooooo##.",
            "##oo###oo##",
            "#ooo#o#ooo#",
            "##oo###oo##",
            ".##ooooo##.",
            "..##ooo##..",
            "...#####...",
            ".#########.",
            "###########"),
    FORT(0x343e37,
            "....#rrr...",
            "....#rrrr..",
            "....#rrr...",
            "....#......",
            "#.#.#.#.#.#",
            "###########",
            "#.#.#.#.#.#",
            "###########",
            "#.#.#.#.#.#",
            "#.#.#.#.#.#"),
    VILLAGE(0x6a5a41,
            "....###....",
            "..#######..",
            ".#########.",
            "###########",
            "..#ooooo#..",
            "..#oo#oo#..",
            "..#oo#oo#..",
            "..#######.."),
    MINE(0x59615a,
            "..#####....",
            ".##..###...",
            ".......##..",
            "......#.##.",
            ".....#...#.",
            "....#....#.",
            "...#.......",
            "..#........",
            ".#........."),
    CAVERN(0x5b4a2f,
            ".....#.....",
            "....###....",
            "...#####...",
            "..#######..",
            ".#########.",
            "##.#...#.##",
            "##.#ooo#.##",
            "##.#ooo#.##",
            "####ooo####",
            "####ooo####"),
    STAIR(0x4d6570,
            "......r....",
            ".....rrr...",
            "......#....",
            ".....###...",
            "....#oo##..",
            "....##oo#..",
            "...##oo###.",
            "...#oo####.",
            "..###oo####",
            ".####oo####",
            "###########"),
    ROAD(0x8a6a3c,
            "...........",
            "..........#",
            "........###",
            "......###..",
            "....####...",
            "...###.....",
            "...##......",
            "..###......",
            "####.......",
            "##........."),
    SITE(0x343e37,
            "...#####...",
            "..##ooo##..",
            ".##ooooo##.",
            "##oo###oo##",
            "#ooo#o#ooo#",
            "##oo###oo##",
            ".##ooooo##.",
            "..##ooo##..",
            "...#####..."),
    FLAG(0x343e37,
            ".#.......",
            ".#rrrr...",
            ".#rrrrrr.",
            ".#rrrrrr.",
            ".#rrrr...",
            ".#.......",
            ".#.......",
            "###......"),
    CAMP(0x343e37,
            "....r....",
            "...rr....",
            "...rrr...",
            "..rrorr..",
            "..roorr..",
            "...ror...",
            ".##...##.",
            "...###...",
            ".##...##."),
    HERB(0x4f6b45,
            "....#....",
            ".##.#.##.",
            ".####.###",
            "..##.###.",
            "....##...",
            "....#....",
            "...##....",
            "...#....."),
    ORE(0x59615a,
            "...###...",
            "..#o####.",
            ".#oo#####",
            ".#o##o###",
            ".####oo##",
            "..###o##.",
            "...####.."),
    RISK(0x343e37,
            "..#####..",
            ".#######.",
            ".#oo#oo#.",
            ".#oo#oo#.",
            ".###o###.",
            "..#####..",
            "..#o#o#..",
            ".........",
            "rrrrrrrrr"),
    STAR(0x9f4e38,
            "....r....",
            "....r....",
            "...rrr...",
            "rrrrrrrrr",
            "..rrrrr..",
            "..rrrrr..",
            ".rrr.rrr.",
            ".r.....r.");

    public static final int CELL = 16;
    private static final int PAPER = 0xfff1ead6, RED = 0xff9f4e38;
    private final int tone;
    private final String[] art;

    AtlasIcon(int tone, String... art) {
        this.tone = 0xff000000 | tone;
        this.art = art;
    }

    /** 含描边的宽高。 */
    public int width() { return art[0].length() + 2; }
    public int height() { return art.length + 2; }

    public static AtlasIcon of(String name) { return valueOf(name.toUpperCase(java.util.Locale.ROOT)); }

    private boolean filled(int x, int y) {
        return y >= 0 && y < art.length && x >= 0 && x < art[y].length() && art[y].charAt(x) != '.';
    }

    private boolean hole(int x, int y) { return filled(x, y) && art[y].charAt(x) == 'o'; }

    private int pixel(int x, int y, boolean lead) {
        if (!filled(x, y)) {
            for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) if (filled(x + dx, y + dy)) return PAPER;
            return 0;
        }
        int color = switch (art[y].charAt(x)) { case 'o' -> PAPER; case 'r' -> RED; default -> tone; };
        if (!lead || color == PAPER) return color;
        boolean edge = !filled(x - 1, y) || !filled(x + 1, y) || !filled(x, y - 1) || !filled(x, y + 1)
                || hole(x - 1, y) || hole(x + 1, y) || hole(x, y - 1) || hole(x, y + 1);
        return edge ? RED : PAPER;
    }

    /** 每个图标占一列。第一行是实心，第二行是罗盘标出但还没到过的空心朱线。 */
    public static BufferedImage sheet() {
        var image = new BufferedImage(CELL * values().length, CELL * 2, BufferedImage.TYPE_INT_ARGB);
        for (var icon : values()) for (int row = 0; row < 2; row++)
            for (int y = 0; y < icon.height(); y++) for (int x = 0; x < icon.width(); x++)
                image.setRGB(icon.ordinal() * CELL + x, row * CELL + y, icon.pixel(x - 1, y - 1, row == 1));
        return image;
    }
}
