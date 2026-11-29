package com.example.myvillage.block;

import java.util.List;

// 由 tools.gen_treasure_chests 从宝箱主体生成。
final class TreasureChestGeometry {
    record Band(double halfWidth, double halfDepth, double bottom, double top) {}

    static List<Band> bands(TreasureChestBlock.Tier tier) {
        return switch (tier) {
            case COMMON -> List.of(
                    new Band(6.93, 5.95, 0, 7.22),
                    new Band(7.1, 6.13, 0.12, 1.14),
                    new Band(7.19, 6.16, 7.22, 9.7),
                    new Band(6.95, 5.9, 9.68, 10));
            case RARE -> List.of(
                    new Band(7.08, 6.2, 0, 7.85),
                    new Band(7.33, 6.47, 0.06, 1.19),
                    new Band(7.07, 6.23, 1.19, 1.55),
                    new Band(7.48, 6.57, 7.85, 8.46),
                    new Band(6.12, 5.37, 8.46, 9.94),
                    new Band(6.06, 5.34, 9.41, 10.05),
                    new Band(5.36, 4.68, 10.04, 10.58),
                    new Band(5.12, 4.44, 10.54, 10.68));
            case LEGENDARY -> List.of(
                    new Band(7.18, 6.38, 0, 8.08),
                    new Band(7.53, 6.66, 0.07, 0.66),
                    new Band(7.31, 6.53, 0.66, 1.4),
                    new Band(7.13, 6.36, 1.4, 1.74),
                    new Band(7.63, 6.84, 8.08, 8.76),
                    new Band(7.16, 6.4, 8.76, 9.17),
                    new Band(6.13, 5.51, 9.17, 10.67),
                    new Band(6.04, 5.42, 10.27, 10.9),
                    new Band(5.23, 4.65, 10.9, 12.02),
                    new Band(5.17, 4.62, 11.86, 12.18),
                    new Band(4.91, 4.34, 12.11, 12.34),
                    new Band(2.6, 2.6, 12.32, 12.7),
                    new Band(2.37, 2.37, 12.68, 13.13),
                    new Band(2.19, 2.19, 13.12, 13.32),
                    new Band(1.93, 1.93, 13.31, 13.39));
        };
    }

    private TreasureChestGeometry() {}
}
