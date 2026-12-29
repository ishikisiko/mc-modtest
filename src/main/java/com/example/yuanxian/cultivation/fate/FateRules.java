package com.example.yuanxian.cultivation.fate;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** 玩家提交天命选择的请求间隔。点数上限由服务器实例配置。 */
public record FateRules(int requestTicks) {
    public FateRules {
        if (requestTicks < 1) throw new IllegalArgumentException("无效的天命请求间隔");
    }

    private static final class Holder { static final FateRules VALUE = load(); }
    public static FateRules bundled() { return Holder.VALUE; }

    private static FateRules load() {
        try (var in = FateRules.class.getResourceAsStream("/data/yuanxian/fates/rules.json")) {
            if (in == null) throw new IllegalStateException("Missing fate rules");
            var json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            return new FateRules(json.get("request_ticks").getAsInt());
        } catch (java.io.IOException e) { throw new IllegalStateException(e); }
    }
}
