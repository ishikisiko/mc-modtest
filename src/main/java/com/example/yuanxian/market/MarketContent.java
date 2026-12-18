package com.example.yuanxian.market;

import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class MarketContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("yuanxian");
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("yuanxian");
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "yuanxian");
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, "yuanxian");
    private static final List<Holder<MobEffect>> MEALS = new ArrayList<>();
    private static final Map<ResourceLocation, List<Holder<MobEffect>>> PROTECTION = new LinkedHashMap<>();
    static final MarketCatalog CATALOG = MarketCatalog.load();
    private static final Map<String, List<int[]>> SHAPES = loadShapes();

    static {
        StreetBlock.register(BLOCKS);
        CATALOG.blocks().forEach((id, spec) -> addBlock(id, spec.get(1).getAsString(), spec.get(3).getAsInt(), null));
        CATALOG.shops().forEach((id, counter) -> {
            var shop = counter.menu() == null ? null : CATALOG.shop("donghuang", counter.name(), counter.menu());
            addBlock("market_trade_" + id, "counter", 0, shop);
        });
        CATALOG.foods().forEach((id, food) -> {
            if (food.effect().equals("yuanxian:" + id)) {
                var effect = EFFECTS.register(id, food::createEffect);
                if (food.meal()) MEALS.add(effect);
                for (var harm : food.remove()) {
                    PROTECTION.computeIfAbsent(ResourceLocation.parse(harm), key -> new ArrayList<>()).add(effect);
                }
            }
            ITEMS.registerItem(id, properties -> new MarketFoodItem(properties, food));
        });
        // 雕构随拆取、选取保留具体形制。街市物品栏只列货单物品，避免逐组显示默认的第一个构件。
        var marketItems = List.copyOf(ITEMS.getEntries());
        QuarterBlock.register(BLOCKS, ITEMS);
        TABS.register("market", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.yuanxian.market"))
                .icon(() -> new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("yuanxian:market_fish_lamp"))))
                .displayItems((params, output) -> marketItems.forEach(item -> output.accept(item.get()))).build());
    }

    private static void protect(MobEffectEvent.Applicable event) {
        if (event.getEntity().level().isClientSide()) return;
        var incoming = event.getEffectInstance().getEffect();
        for (var entry : PROTECTION.entrySet()) {
            if (incoming.is(entry.getKey()) && entry.getValue().stream().anyMatch(event.getEntity()::hasEffect)) {
                event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
                return;
            }
        }
    }

    public static void clearMeals(ServerPlayer player) {
        for (var effect : MEALS) if (player.hasEffect(effect)) player.removeEffect(effect);
    }

    private static Map<String, List<int[]>> loadShapes() {
        var shapes = new LinkedHashMap<String, List<int[]>>();
        try (var stream = BuiltinResources.open("data/yuanxian/market/shapes.json");
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var gson = new Gson();
            gson.fromJson(reader, com.google.gson.JsonObject.class).entrySet().forEach(entry ->
                    shapes.put(entry.getKey(), List.of(gson.fromJson(entry.getValue(), int[][].class))));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read market block shapes", e);
        }
        return shapes;
    }

    private static void addBlock(String name, String shape, int light, MarketCatalog.Shop shop) {
        var holder = BLOCKS.register(name, () -> new MarketBlock(BlockBehaviour.Properties.of().noOcclusion()
                .strength(1.5F).sound(light > 0 ? SoundType.LANTERN : SoundType.WOOD).lightLevel(s -> light), SHAPES.get(shape), shop));
        ITEMS.registerSimpleBlockItem(holder);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TABS.register(bus);
        EFFECTS.register(bus);
        NeoForge.EVENT_BUS.addListener(MarketContent::protect);
    }

    private MarketContent() { }
}
