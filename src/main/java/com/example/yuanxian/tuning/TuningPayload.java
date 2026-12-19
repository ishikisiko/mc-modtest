package com.example.yuanxian.tuning;

import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.forging.ForgingRules;
import com.example.yuanxian.forging.WorkshopRules;
import com.example.yuanxian.kitchen.KitchenRules;
import com.example.yuanxian.sim.SimData;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 固定文件顺序，共用总长度限制。客户端不会收到或指定任何磁盘路径。 */
public record TuningPayload(Map<String, String> documents) implements CustomPacketPayload {
    static final String ORDERS = "/data/yuanxian/world_sim/production_orders.json";
    static final String SUPPLY = "/data/yuanxian/world_sim/supply_unlocks.json";
    static final String MARKET = "/data/yuanxian/world_sim/tianheng_trade.json";
    static final String COMMERCE = "/data/yuanxian/world_sim/commerce_rules.json";
    static final String PROFESSIONS = "/data/yuanxian/world_sim/herbal_profession_rules.json";
    static final List<String> FILES = List.of(AlchemyRules.RESOURCE, ForgingRules.RESOURCE, WorkshopRules.RESOURCE,
            KitchenRules.RESOURCE, ORDERS, SUPPLY, MARKET, COMMERCE, PROFESSIONS);
    private static final int MAX_BYTES = 1024 * 1024;
    public static final Type<TuningPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("yuanxian", "gameplay_tuning"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TuningPayload> CODEC = new StreamCodec<>() {
        @Override public TuningPayload decode(RegistryFriendlyByteBuf input) {
            var docs = new LinkedHashMap<String, String>();
            int left = MAX_BYTES;
            for (String name : FILES) {
                byte[] bytes = input.readByteArray(left);
                left -= bytes.length;
                docs.put(name, new String(bytes, StandardCharsets.UTF_8));
            }
            return new TuningPayload(docs);
        }

        @Override public void encode(RegistryFriendlyByteBuf output, TuningPayload payload) {
            for (String name : FILES) output.writeByteArray(payload.bytes(name));
        }
    };

    public TuningPayload {
        documents = Map.copyOf(documents);
        if (documents.size() != FILES.size() || !documents.keySet().containsAll(FILES)) {
            throw new IllegalArgumentException("制作和交易规则文件不完整");
        }
        long total = documents.values().stream().mapToLong(text -> text.getBytes(StandardCharsets.UTF_8).length).sum();
        if (total > MAX_BYTES) throw new IllegalArgumentException("制作和交易规则超过 1 MiB");
    }

    static TuningPayload read(SimData.ResourceOpener resources) throws IOException {
        int left = MAX_BYTES;
        var docs = new LinkedHashMap<String, String>();
        for (String name : FILES) {
            try (var stream = resources.open(name.substring(1))) {
                if (stream == null) throw new IOException("缺少制作或交易规则：" + name);
                byte[] bytes = stream.readNBytes(left + 1);
                if (bytes.length > left) throw new IOException("制作和交易规则超过 1 MiB：" + name);
                left -= bytes.length;
                docs.put(name, new String(bytes, StandardCharsets.UTF_8));
            }
        }
        return new TuningPayload(docs);
    }

    byte[] bytes(String name) {
        return documents.get(name).getBytes(StandardCharsets.UTF_8);
    }

    StringReader reader(String name) {
        return new StringReader(documents.get(name));
    }

    @Override public Type<TuningPayload> type() { return TYPE; }
}
