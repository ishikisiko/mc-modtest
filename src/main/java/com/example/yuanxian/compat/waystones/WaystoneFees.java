package com.example.yuanxian.compat.waystones;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** 两端解析同一套有效规则，不写入 Waystones 的全局配置文件。 */
public final class WaystoneFees {
    private static final String STONE =
            "[source_is_waystone] scaled_add_item_cost(yuanxian:waystone_spirit_stone_cost, yuanxian:low_grade_spirit_stone, 1)";
    private static final Pattern EXPERIENCE = Pattern.compile(
            "(?<![\\w:])(?:waystones:)?(?:(?:scaled_)?(?:add|multiply)|min|max)_(?:xp|level)(?:_cost)?\\([^()]*\\)");
    private static final Pattern SPIRIT = Pattern.compile(
            "(?:scaled_)?add_item_cost\\([^()]*\\byuanxian:(?:low|medium|high)_grade_spirit_stone\\b");

    private WaystoneFees() {}

    public static List<String> effective(List<String> configured) {
        List<String> result = new ArrayList<>(configured.size() + 1);
        boolean priced = false;
        for (String line : configured) {
            String kept = EXPERIENCE.matcher(line).replaceAll("").strip();
            // 一条规则可以同时写费用和冷却；空下来的条件不能单独送给解析器。
            if (kept.isEmpty() || kept.endsWith("]")) continue;
            if (SPIRIT.matcher(kept).find()) priced = true;
            result.add(kept);
        }
        if (!priced) result.add(STONE);
        return result;
    }
}
