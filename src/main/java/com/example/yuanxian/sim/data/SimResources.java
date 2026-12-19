package com.example.yuanxian.sim.data;

import com.example.yuanxian.sim.SimData;
import com.example.yuanxian.sim.commerce.CommerceRules;
import com.example.yuanxian.sim.commerce.ProductionOrderRules;
import com.example.yuanxian.sim.commerce.SupplyRules;
import com.example.yuanxian.sim.profession.ProfessionRules;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/** 独立命簿命令行只需 JDK 和 Gson；游戏在加载分包后提供同样的资源接口。 */
public final class SimResources {
    private static SimData.ResourceOpener source = SimResources.class.getClassLoader()::getResourceAsStream;
    private static Function<String, Iterable<String>> external = prefix -> List.of();
    private static Supplier<Trade> trading = () -> null;

    public record Trade(ProductionOrderRules orders, SupplyRules supply, CommerceRules commerce, ProfessionRules professions) {}

    public static void bindTrade(Supplier<Trade> provider) {
        trading = provider;
    }

    public static Trade trade() {
        return trading.get();
    }

    public static void bind(SimData.ResourceOpener opener, Function<String, Iterable<String>> paths) {
        source = opener;
        external = paths;
    }

    public static InputStream open(String path) throws IOException {
        return source.open(path.startsWith("/") ? path.substring(1) : path);
    }

    public static Iterable<String> externalPaths(String prefix) {
        return external.apply(prefix);
    }

    private SimResources() {}
}
