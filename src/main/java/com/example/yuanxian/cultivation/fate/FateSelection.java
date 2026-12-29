package com.example.yuanxian.cultivation.fate;

import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** 每项至少花一点。协议和存档按服务器最大点数设防，不再另设玩家可选条数。 */
public final class FateSelection {
    public static final int MIN_POINTS = 3;
    public static final int MAX_POINTS = 18;
    public static final int ID_LENGTH = 128;

    private FateSelection() {}

    public static FateState transition(FateState current, long revision, List<String> selected,
                                       Map<String, FateDefinition> definitions, int budget) {
        if (current.confirmed()) throw new IllegalArgumentException("confirmed");
        if (current.revision() != revision) throw new IllegalArgumentException("stale");
        String error = validate(selected, definitions, budget);
        if (!error.isEmpty()) throw new IllegalArgumentException(error);
        return current.confirm(selected);
    }

    public static String validate(List<String> ids, Map<String, FateDefinition> definitions, int budget) {
        if (budget < MIN_POINTS || budget > MAX_POINTS) return "budget";
        if (new HashSet<>(ids).size() != ids.size()) return "count";
        int spent = 0;
        for (String id : ids) {
            var definition = definitions.get(id);
            if (definition == null || !definition.enabled()) return "unavailable";
            spent += definition.cost();
            if (spent > budget) return "budget";
        }
        return "";
    }
}
