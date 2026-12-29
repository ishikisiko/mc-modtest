package com.example.yuanxian.market;

import com.example.yuanxian.manor.ArchitectureCatalog;
import com.example.yuanxian.manor.ManorPresentation;
import com.example.yuanxian.manor.ShapeGroup;
import com.example.yuanxian.manor.ShapeNames;
import com.example.yuanxian.qianji.QianjiCatalog;
import com.example.yuanxian.qianji.QianjiComponentBlock;
import com.example.yuanxian.worldplan.runtime.WorldPlanRuntime;
import com.google.gson.JsonObject;
import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 街屋与殿院沿用水平旋转的单格雕构。只有实际营业点的柜身和商品格绑定货单。 */
abstract class QuarterBlock extends QianjiComponentBlock implements ShapeNames {
    private record Sale(int shape, MarketCatalog.Shop shop) {}
    private record Parts(String region, QianjiCatalog.Bank bank, List<String> names, Map<BlockPos, Sale> sales) {}

    private final Parts parts;
    private final MapCodec<QuarterBlock> codec;

    private QuarterBlock(Parts parts, Properties properties) {
        super(parts.bank(), properties);
        this.parts = parts;
        this.codec = simpleCodec(p -> create(parts, p));
    }

    private static QuarterBlock create(Parts parts, Properties properties) {
        var variant = ShapeGroup.property(parts.bank().profiles().size());
        return new QuarterBlock(parts, properties) {
            @Override public IntegerProperty shapeProperty() { return variant; }
        };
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
    public Component shapeName(BlockState state) {
        return Component.literal(parts.names().get(ShapeGroup.shape(state)));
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
        if (sale == null || sale.shape() != ShapeGroup.shape(state)) return InteractionResult.PASS;
        MarketMenu.open(server, pos, this, sale.shop());
        return InteractionResult.CONSUME;
    }

    /** 州城原位的营业柜面返回铺名。挪动过的货架和别城的同款都不算。 */
    String shopAt(BlockState state, String region, BlockPos local) {
        if (!parts.region().equals(region)) return null;
        var sale = parts.sales().get(local);
        return sale == null || sale.shape() != ShapeGroup.shape(state) ? null : sale.shop().name();
    }

    static JsonObject catalog() {
        return ArchitectureCatalog.get().family("quarters");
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
                    if (shape < 0 || shape >= ArchitectureCatalog.get().profiles(block).size()
                            || positions.put(pos, new Sale(shape, shop)) != null) {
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
            var profiles = ArchitectureCatalog.get().profiles(id);
            var lights = new ArrayList<Integer>();
            var names = new ArrayList<String>();
            for (var profile : entry.getAsJsonArray("profiles")) {
                var shape = profile.getAsJsonObject();
                lights.add(shape.get("light_level").getAsInt());
                names.add(shape.get("name").getAsString());
            }
            if (profiles.size() != lights.size() || lights.stream().anyMatch(n -> n < 0 || n > 15)) {
                throw new IllegalArgumentException("州城构件组无效：" + id);
            }
            var bank = new QianjiCatalog.Bank(id, List.copyOf(profiles), List.copyOf(lights), Map.of());
            var parts = new Parts(entry.get("region").getAsString(), bank, List.copyOf(names),
                    Map.copyOf(trades.getOrDefault(id, Map.of())));
            boolean full = entry.get("full").getAsBoolean();
            boolean wood = entry.get("sound").getAsString().equals("wood");
            var block = blocks.register(id, () -> {
                var properties = Properties.of().strength(2, 5).sound(wood ? SoundType.WOOD : SoundType.STONE)
                        .lightLevel(state -> bank.lights().get(ShapeGroup.shape(state)));
                if (!full) properties.noOcclusion().dynamicShape();
                return create(parts, properties);
            });
            items.registerItem(id, p -> new BlockItem(block.get(), block.get().itemProperties(p)) {
                @Override
                public Component getName(ItemStack stack) {
                    return Component.literal(parts.names().get(ManorPresentation.shape(stack)));
                }
            });
        }
    }
}
