package com.example.yuanxian.logistics;

import net.neoforged.neoforge.common.ModConfigSpec;

final class LogisticsConfig {
    static final ModConfigSpec SPEC;
    static final ModConfigSpec.IntValue INTERVAL, BATCH, SEARCH_LIMIT;

    static {
        var builder = new ModConfigSpec.Builder();
        INTERVAL = builder.comment("同一物流接口两次搬运之间的刻数。")
                .defineInRange("transfer_interval", 8, 1, 200);
        BATCH = builder.comment("一个抽取接口每次最多搬运的物品数。")
                .defineInRange("transfer_batch", 8, 1, 64);
        SEARCH_LIMIT = builder.comment("每次沿已加载的连通管网最多检查的方块数。扩大后更远的接口也可被找到。")
                .defineInRange("network_search_limit", 4096, 16, 65536);
        SPEC = builder.build();
    }

    private LogisticsConfig() {}
}
