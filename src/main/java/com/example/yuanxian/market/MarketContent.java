package com.example.yuanxian.market;

import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.Gson;
import com.example.yuanxian.kitchen.KitchenRuntime;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import java.util.Locale;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import com.google.gson.JsonArray;

public final class MarketContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("yuanxian");
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("yuanxian");
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "yuanxian");
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, "yuanxian");
    private static final Map<String, Holder<MobEffect>> MEALS = new LinkedHashMap<>();

    private record Food(String name, int nutrition, String effect, int seconds, List<String> remove,
                        String tint, String kind, boolean thaw, String description, String attribute, double amount, String operation) { }
    record Shop(String name, List<JsonArray> offers) { }
    private record Catalog(Map<String, JsonArray> blocks, Map<String, Food> foods, Map<String, Shop> shops,
                           Map<String, List<JsonArray>> street_offers) { }
    private static final Catalog CATALOG = load();
    private static final Map<String, List<int[]>> SHAPES = loadShapes();

    static {
        StreetBlock.register(BLOCKS);
        CATALOG.blocks().forEach((id, spec) -> addBlock(id, spec.get(1).getAsString(), spec.get(3).getAsInt(), null));
        CATALOG.shops().forEach((id, shop) -> addBlock("market_trade_" + id, "counter", 0, shop));
        CATALOG.foods().forEach((id, food) -> {
            if (food.kind().equals("meal")) MEALS.put(id, EFFECTS.register(id, () -> {
                var attribute = BuiltInRegistries.ATTRIBUTE.getHolderOrThrow(
                        net.minecraft.resources.ResourceKey.create(Registries.ATTRIBUTE, ResourceLocation.parse(food.attribute())));
                return new MobEffect(MobEffectCategory.BENEFICIAL, Integer.parseInt(food.tint().substring(1), 16)) { }
                        .addAttributeModifier(attribute, ResourceLocation.fromNamespaceAndPath("yuanxian", id),
                                food.amount(), AttributeModifier.Operation.valueOf(food.operation().toUpperCase(Locale.ROOT)));
            }));
            ITEMS.registerItem(id, properties -> foodItem(id, food, properties));
        });
        TABS.register("market", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.yuanxian.market"))
                .icon(() -> new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("yuanxian:market_fish_lamp"))))
                .displayItems((params, output) -> ITEMS.getEntries().forEach(item -> output.accept(item.get()))).build());
    }

    static Shop streetShop(String name, String category) {
        Shop existing = CATALOG.shops().get(category);
        List<JsonArray> offers = existing == null ? CATALOG.street_offers().get(category) : existing.offers();
        if (offers == null || offers.isEmpty()) throw new IllegalArgumentException("街铺缺少商品：" + name);
        return new Shop(name, offers);
    }

    private static Item foodItem(String id, Food food, Item.Properties properties) {
        var spec = new FoodProperties.Builder().nutrition(food.nutrition()).saturationModifier(0.3F).alwaysEdible();
        if (food.kind().equals("meal")) spec.usingConvertsTo(Items.BOWL);
        if (food.kind().equals("tea")) spec.usingConvertsTo(Items.GLASS_BOTTLE);
        return new Item(properties.stacksTo(16).food(spec.build())) {
            @Override
            public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity eater) {
                ItemStack result = super.finishUsingItem(stack, level, eater);
                if (!level.isClientSide) {
                    if (MEALS.containsKey(id) && eater instanceof ServerPlayer player) KitchenRuntime.rememberMeal(player);
                    for (String effect : food.remove())
                        BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(effect)).ifPresent(eater::removeEffect);
                    if (!food.effect().isEmpty()) BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(food.effect()))
                            .ifPresent(effect -> eater.addEffect(new MobEffectInstance(effect, food.seconds() * 20)));
                    if (food.thaw()) eater.setTicksFrozen(0);
                }
                return result;
            }

            @Override
            public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                if (food.description() != null) lines.add(Component.translatable("tooltip.yuanxian." + id));
            }
        };
    }

    public static void clearMeals(ServerPlayer player) {
        for (var effect : MEALS.values()) if (player.hasEffect(effect)) player.removeEffect(effect);
    }

    private static Catalog load() {
        try (var stream = BuiltinResources.open("data/yuanxian/market/catalog.json");
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, Catalog.class);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read market catalogue", e);
        }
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

    private static void addBlock(String name, String shape, int light, Shop shop) {
        var holder = BLOCKS.register(name, () -> new MarketBlock(BlockBehaviour.Properties.of().noOcclusion()
                .strength(1.5F).sound(light > 0 ? SoundType.LANTERN : SoundType.WOOD).lightLevel(s -> light), SHAPES.get(shape), shop));
        ITEMS.registerSimpleBlockItem(holder);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TABS.register(bus);
        EFFECTS.register(bus);
    }

    private MarketContent() { }
}
