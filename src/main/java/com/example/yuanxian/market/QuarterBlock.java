package com.example.yuanxian.market;

import com.example.yuanxian.manor.ManorCatalog;
import com.example.yuanxian.manor.ManorPresentation;
import com.example.yuanxian.qianji.QianjiCatalog;
import com.example.yuanxian.qianji.QianjiComponentBlock;
import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.worldplan.runtime.WorldPlanRuntime;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.MapCodec;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 街屋与殿院沿用水平旋转的单格雕构。只有实际营业点的柜身和商品格绑定货单。 */
final class QuarterBlock extends QianjiComponentBlock {
    private record Sale(int shape, MarketCatalog.Shop shop) {}
    private record Parts(String region, QianjiCatalog.Bank bank, List<String> names, Map<BlockPos, Sale> sales) {}

    private final Parts parts;
    private final MapCodec<QuarterBlock> codec;

    private QuarterBlock(Parts parts, Properties properties) {
        super(parts.bank(), properties);
        this.parts = parts;
        this.codec = simpleCodec(p -> new QuarterBlock(parts, p));
    }

    @Override
    protected MapCodec<QuarterBlock> codec() {
        return codec;
    }

    @Override
    public MutableComponent getName() {
        return Component.literal("州城营造构件");
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (parts.sales().isEmpty() || !(player instanceof ServerPlayer server)) return InteractionResult.PASS;
        var city = WorldPlanRuntime.generator(server.serverLevel())
                .flatMap(generator -> generator.plan().capitalOf(parts.region())).orElse(null);
        if (city == null) return InteractionResult.PASS;
        var local = pos.offset(-city.x(), -city.originY(), -city.z());
        var sale = parts.sales().get(local);
        // 拆下再放置的货架仍是普通方块。货单不跟着物品走，也不从客户端接收铺位编号。
        if (sale == null || sale.shape() != state.getValue(SHAPE)) return InteractionResult.PASS;
        MarketMenu.open(server, pos, this, sale.shop());
        return InteractionResult.CONSUME;
    }

    /** 州城原位的营业柜面返回铺名。挪动过的货架和别城的同款都不算。 */
    String shopAt(BlockState state, String region, BlockPos local) {
        if (!parts.region().equals(region)) return null;
        var sale = parts.sales().get(local);
        return sale == null || sale.shape() != state.getValue(SHAPE) ? null : sale.shop().name();
    }

    static JsonObject catalog() {
        try (var in = new InputStreamReader(BuiltinResources.open("data/yuanxian/quarters/catalog.json"),
                StandardCharsets.UTF_8)) {
            var entries = JsonParser.parseReader(in).getAsJsonObject();
            if (entries.get("schema").getAsInt() != 1) throw new IOException("州城单格构件目录格式无效");
            return entries;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private static Map<String, Map<BlockPos, Sale>> counters(JsonObject markets) {
        var result = new HashMap<String, Map<BlockPos, Sale>>();
        for (var city : markets.entrySet()) {
            for (var entry : city.getValue().getAsJsonArray()) {
                var row = entry.getAsJsonObject();
                var shop = MarketContent.CATALOG.shop(city.getKey(), row.get("name").getAsString(), row.get("menu").getAsString());
                for (var cell : row.getAsJsonArray("cells")) {
                    var data = cell.getAsJsonArray();
                    var pos = new BlockPos(data.get(0).getAsInt(), data.get(1).getAsInt(), data.get(2).getAsInt());
                    String block = data.get(3).getAsString();
                    int shape = data.get(4).getAsInt();
                    var positions = result.computeIfAbsent(block, key -> new HashMap<>());
                    if (shape < 0 || shape >= 32 || positions.put(pos, new Sale(shape, shop)) != null) {
                        throw new IllegalArgumentException("街铺柜面重复或形制越界：" + shop.name());
                    }
                }
            }
        }
        return result;
    }

    static void register(DeferredRegister.Blocks blocks, DeferredRegister.Items items) {
        var data = catalog();
        var trades = counters(data.getAsJsonObject("markets"));
        for (var row : data.getAsJsonArray("banks")) {
            var entry = row.getAsJsonObject();
            String id = entry.get("id").getAsString();
            var profiles = new ArrayList<ManorCatalog.Profile>();
            var lights = new ArrayList<Integer>();
            var names = new ArrayList<String>();
            for (var profile : entry.getAsJsonArray("profiles")) {
                var shape = profile.getAsJsonObject();
                profiles.add(ManorCatalog.Profile.fromJson(shape));
                lights.add(shape.get("light_level").getAsInt());
                names.add(shape.get("name").getAsString());
            }
            if (profiles.size() != 32 || lights.stream().anyMatch(n -> n < 0 || n > 15)) {
                throw new IllegalArgumentException("州城构件组无效：" + id);
            }
            var bank = new QianjiCatalog.Bank(id, List.copyOf(profiles), List.copyOf(lights), Map.of());
            var parts = new Parts(entry.get("region").getAsString(), bank, List.copyOf(names),
                    Map.copyOf(trades.getOrDefault(id, Map.of())));
            boolean full = entry.get("full").getAsBoolean();
            boolean wood = entry.get("sound").getAsString().equals("wood");
            var block = blocks.register(id, () -> {
                var properties = Properties.of().strength(2, 5).sound(wood ? SoundType.WOOD : SoundType.STONE)
                        .lightLevel(state -> bank.lights().get(state.getValue(SHAPE)));
                if (!full) properties.noOcclusion().dynamicShape();
                return new QuarterBlock(parts, properties);
            });
            items.registerItem(id, p -> new BlockItem(block.get(), p
                    .component(DataComponents.BLOCK_STATE, new BlockItemStateProperties(Map.of("shape", "0")))
                    .component(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(1))) {
                @Override
                public Component getName(ItemStack stack) {
                    return Component.literal(parts.names().get(ManorPresentation.shape(stack)));
                }
            });
        }
    }
}
