package com.example.yuanxian.sim.runtime.economy;

import com.example.yuanxian.aptitude.AptitudeContent;
import com.example.yuanxian.drops.BeastMaterialRules;
import com.example.yuanxian.journey.JourneyTriggers;
import com.example.yuanxian.journey.MilestoneTrigger;
import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.tuning.GameplayTuning;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.data.TechniqueEffects;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.item.TechniqueManualItem;
import com.example.yuanxian.npc.NpcDialogueText;
import com.example.yuanxian.sim.commerce.CommerceRules;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.sim.commerce.SupplyRules;
import com.example.yuanxian.sim.commerce.ProductionOrderRules;
import com.example.yuanxian.sim.runtime.commerce.CommerceInventory;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Public stock follows the bundled region bands and the current technique registry. */
public final class TianhengMarkets {
    static final String STORE = "tianheng_store";
    static final String AUCTION = "tianheng_auction";
    static final int LOTS = 8;
    private static final int ART_SLOTS = 4;
    static final ResourceLocation BREATHING = ResourceLocation.parse("yuanxian:basic_breathing");
    private static final List<String> GRADES = List.of("凡品", "黄品", "玄品", "地品", "天品");

    record Band(int shopGrade, int openStockGrade, int fallback, List<String> herbs, List<String> metals, int materialPrice) {
        // Open stock can also appear at auction. Keep the existing auction and price boundary.
        boolean stocks(int grade) { return grade > 0 && grade <= Math.max(shopGrade, openStockGrade); }
    }
    public record Rules(Map<String, String> regions, Map<String, Band> bands, int aptitudeAuctionDays,
                 int perRealm, List<ResourceLocation> entry, int previewTicks,
                 int lotTicks, int stepPercent, int npcReactionMin, int npcReactionMax) {
        public void checkItems(java.util.function.Consumer<String> check) {
            bands.values().forEach(band -> {
                band.herbs().forEach(check);
                band.metals().forEach(check);
            });
        }
    }
    record Goods(String id, String title, String description, String kind, ItemStack stack, int price) {
        EconomyMenu.Row row(String rowId, int tier) {
            return new EconomyMenu.Row(rowId, title, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                    stack.getCount(), 0, price, description, tier,
                    kind.equals("manual") ? List.of(ResourceLocation.parse(id)) : List.of());
        }
    }
    record Manual(ResourceLocation id, TechniqueDefinition definition, ResourceLocation realm) {
        ResourceLocation school() { return TianhengNpcBidders.schoolOf(definition).orElse(null); }
        boolean art() { return definition.category() == TechniqueCategory.ACTIVE; }
    }

    /** 琳琅阁开场货单除去两个页签后还能放的行数。 */
    private static final int STOCK_ROWS = EconomyMenu.OPENING_ROWS - 2;

    private TianhengMarkets() { }

    private static final class Bundled { private static final Rules RULES = load(); }
    public static Rules bundled() { return Bundled.RULES; }
    static Rules rules() {
        var active = GameplayTuning.current();
        return active == null ? Bundled.RULES : active.market();
    }

    static List<Goods> stock(RegistryAccess registry, String region, long day, CommerceRules commerce) {
        var result = new ArrayList<Goods>();
        String ceiling = rules().regions().get(region);
        if (ceiling == null) return result;
        var manuals = catalogue(registry).stream().filter(m -> !legacy(m.id())).toList();
        var starter = commerce.offer("buy_starter_manual_innkeeper");
        if (starter != null) ModCultivationRegistries.technique(registry, BREATHING).ifPresent(definition ->
                result.add(new Goods(BREATHING.toString(), NpcDialogueText.of(Component.translatable(definition.translationKey())),
                        "凡品 · 心法", "manual", new ItemStack(ModItems.BASIC_BREATHING_MANUAL.get()),
                        starter.price())));
        var realmArts = ArtDefinition.all().stream().filter(art -> art.realmTimeline().isPresent())
                .collect(java.util.stream.Collectors.toMap(ArtDefinition::id, art -> art));
        var regionalBand = rules().bands().get(ceiling);
        var regionalRealm = ResourceLocation.parse("yuanxian:" + ceiling);
        for (var manual : manuals) {
            var art = realmArts.get(manual.id());
            if (art == null || !manual.realm().equals(regionalRealm) || !regionalBand.stocks(manual.definition().grade())) continue;
            int tier = art.realmTimeline().orElseThrow().realm();
            if (tier >= 1 && tier <= 3) result.add(goods(registry, manual, price(manual, regionalBand), false));
        }
        // 入门柜只开在功法本境界的州城，常年有货。别的城照旧轮换。
        var entry = new java.util.LinkedHashSet<ResourceLocation>();
        for (var id : rules().entry()) manuals.stream().filter(manual -> manual.id().equals(id) && manual.realm().equals(regionalRealm))
                .findFirst().ifPresent(manual -> {
                    var goods = goods(registry, manual, price(manual, regionalBand), true);
                    result.add(new Goods(goods.id(), goods.title(), goods.description() + " · 入门常备", goods.kind(), goods.stack(), goods.price()));
                    entry.add(id);
                });
        int limit = realmOrder(registry, ResourceLocation.parse("yuanxian:" + ceiling));
        for (var band : rules().bands().entrySet()) {
            ResourceLocation realm = ResourceLocation.parse("yuanxian:" + band.getKey());
            if (realmOrder(registry, realm) > limit) continue;
            var pool = spread(manuals.stream().filter(m -> m.realm().equals(realm) && !realmArts.containsKey(m.id()) && !entry.contains(m.id())
                    && band.getValue().stocks(m.definition().grade())).toList());
            if (pool.isEmpty()) continue;
            // 每天往后翻一整架，当天的书和前一天不重样。
            int offset = Math.floorMod(day * rules().perRealm() + region.hashCode(), pool.size());
            for (int i = 0; i < Math.min(rules().perRealm(), pool.size()) && result.size() < STOCK_ROWS; i++) {
                var manual = pool.get((i + offset) % pool.size());
                result.add(goods(registry, manual, price(manual, band.getValue()), false));
            }
        }
        return List.copyOf(result);
    }

    /** 同流派的书在一圈里等距排开。按编号直接排，名字相近的同系秘籍会挤在同一天。 */
    private static List<Manual> spread(List<Manual> pool) {
        var totals = new HashMap<ResourceLocation, Integer>();
        for (var manual : pool) totals.merge(manual.school(), 1, Integer::sum);
        var seen = new HashMap<ResourceLocation, Integer>();
        var places = new HashMap<ResourceLocation, Double>();
        for (var manual : pool) {
            int nth = seen.merge(manual.school(), 1, Integer::sum);
            places.put(manual.id(), (2 * nth - 1) / (2.0 * totals.get(manual.school())));
        }
        return pool.stream().sorted(Comparator.comparingDouble(manual -> places.get(manual.id()))).toList();
    }

    static String buy(ServerPlayer player, String site, long day, EconomyMenu.Row row) {
        if (EconomyRuntime.day(player) != day) return "stale";
        var sim = WorldSimRuntime.sim().orElseThrow();
        String region = sim.lifeSite(site).orElseThrow().regionId();
        var goods = stock(player.registryAccess(), region, day, sim.commerceRules()).stream()
                .filter(candidate -> candidate.id().equals(row.id()) && candidate.price() == row.cost()).findFirst().orElse(null);
        if (goods == null) return "stale";
        if (sim.townSupplyTier(player.getUUID().toString()) < stockRequired(player.registryAccess(), goods))
            return "supply_locked";
        var plan = EconomyInventory.tianhengPayment(player, goods.price(), goods.stack());
        if (!plan.ready()) return plan.result();
        if (!plan.commit()) return "stale";
        JourneyTriggers.manual(player, goods.stack(), MilestoneTrigger.Event.MANUAL_BOUGHT);
        return "purchased";
    }

    static List<Goods> lots(RegistryAccess registry, String region, long seed, long period, ResourceLocation school) {
        return lots(registry, region, seed, period, school, 0);
    }

    static List<Goods> lots(RegistryAccess registry, String region, long seed, long period, ResourceLocation school, int rareChance) {
        String ceiling = rules().regions().get(region);
        var band = rules().bands().get(ceiling);
        if (band == null) return List.of();
        var eligible = auctionManuals(catalogue(registry), ceiling, band, school);
        if (school != null && eligible.isEmpty()) return List.of();
        var random = new Random(seed ^ Long.rotateLeft(period, 17));
        var lots = new ArrayList<Goods>(LOTS);
        Optional<SupplyRules.Goods> training = school == null ? aptitudeLot(region, seed, period) : Optional.empty();
        // 轮到资质拍品时，留出一席，仍优先保留四个流派的绝技。
        int manualLimit = LOTS - 2 - (training.isPresent() ? 1 : 0);
        for (var manual : selectManuals(eligible, seed, period, school != null)) {
            if (lots.size() >= manualLimit) break;
            var goods = goods(registry, manual, price(manual, band), true);
            if (!goods.stack().isEmpty()) lots.add(goods);
        }
        if (rareChance > 0 && new Random(seed ^ Long.rotateLeft(period, 17) ^ 0xB35A7L).nextInt(100) < rareChance) eligible.stream()
                .filter(manual -> manual.definition().grade() >= 3)
                .filter(manual -> lots.stream().noneMatch(lot -> lot.id().equals(manual.id().toString())))
                .findFirst().ifPresent(manual -> {
                    var special = goods(registry, manual, price(manual, band), true);
                    if (!special.stack().isEmpty()) lots.add(special);
                });
        training.ifPresent(goods -> {
            var stack = AptitudeContent.create(goods.trainingKind(), goods.aptitude(), goods.aptitudeTier());
            String title = goods.aptitudeTier() + "阶" + NpcDialogueText.of(stack.getHoverName());
            lots.add(new Goods(goods.stockKey(), title, "资质培养", "aptitude", stack, goods.price()));
        });
        var herbs = new ArrayList<>(band.herbs());
        var metals = new ArrayList<>(band.metals());
        // Keep the established first material of each trade in the catalogue.
        Collections.shuffle(herbs.subList(1, herbs.size()), random);
        Collections.shuffle(metals.subList(1, metals.size()), random);
        for (int i = 0; lots.size() < LOTS; i++) {
            if (i < herbs.size()) lots.add(material("herb", herbs.get(i), band.materialPrice()));
            if (lots.size() < LOTS && i < metals.size()) lots.add(material("metal", metals.get(i), band.materialPrice()));
        }
        return List.copyOf(lots);
    }

    static List<ResourceLocation> schools(RegistryAccess registry, String region) {
        String ceiling = rules().regions().get(region);
        if (ceiling == null) return List.of();
        var schools = registry.registryOrThrow(ModCultivationRegistries.SCHOOLS);
        var realm = ResourceLocation.parse("yuanxian:" + ceiling);
        return catalogue(registry).stream().filter(manual -> auctionableIn(manual, realm))
                .map(Manual::school).filter(id -> id != null && schools.containsKey(id))
                .distinct().sorted().toList();
    }

    static String schoolName(RegistryAccess registry, ResourceLocation school) {
        var definition = registry.registryOrThrow(ModCultivationRegistries.SCHOOLS).get(school);
        return definition == null ? school.toString() : NpcDialogueText.of(Component.translatable(definition.translationKey()));
    }

    static List<Manual> auctionManuals(List<Manual> manuals, String ceiling, Band band, ResourceLocation school) {
        var realm = ResourceLocation.parse("yuanxian:" + ceiling);
        return manuals.stream().filter(manual -> auctionableIn(manual, realm))
                .filter(manual -> school == null ? manual.definition().grade() > band.shopGrade()
                        : school.equals(manual.school())).toList();
    }

    private static boolean auctionableIn(Manual manual, ResourceLocation realm) {
        return manual.realm().equals(realm) && !legacy(manual.id()) && ArtDefinition.find(manual.id()).flatMap(ArtDefinition::realmTimeline)
                .filter(spec -> spec.realm() == 4).isEmpty();
    }

    static List<Manual> selectManuals(List<Manual> eligible, long seed, long period, boolean themed) {
        var shuffled = new ArrayList<>(eligible);
        Collections.shuffle(shuffled, new Random(seed ^ Long.rotateLeft(period, 17)));
        if (themed) {
            shuffled.sort(Comparator.comparingInt((Manual m) -> m.definition().grade()).reversed());
            return shuffled.stream().limit(LOTS - 2).toList();
        }
        var artsBySchool = new TreeMap<ResourceLocation, Manual>();
        for (var manual : shuffled) {
            var school = manual.school();
            if (manual.art() && school != null) artsBySchool.putIfAbsent(school, manual);
        }
        var rotation = List.copyOf(artsBySchool.values());
        var selected = new ArrayList<Manual>();
        if (!rotation.isEmpty()) {
            int offset = Math.floorMod(period * ART_SLOTS + seed, rotation.size());
            for (int i = 0; i < Math.min(ART_SLOTS, rotation.size()); i++)
                selected.add(rotation.get((offset + i) % rotation.size()));
        }
        // Give the remaining slots to other technique types before repeating an art school.
        Stream.concat(shuffled.stream().filter(m -> !m.art()), shuffled.stream().filter(Manual::art))
                .filter(m -> !selected.contains(m)).limit(LOTS - 2L - selected.size()).toList()
                .forEach(selected::add);
        return List.copyOf(selected);
    }

    static boolean legacy(ResourceLocation id) { return SupplyRules.get().bookCommissions().legacyIds().contains(id.toString()); }

    static int manualRealm(Manual manual) { return SupplyRules.REALMS.indexOf(manual.realm().getPath()); }

    static boolean finalArt(ResourceLocation id) {
        return ArtDefinition.find(id).flatMap(ArtDefinition::realmTimeline).filter(spec -> spec.realm() == 4).isPresent();
    }

    static int manualTier(String realm, int grade, boolean ordinaryStock) {
        var band = rules().bands().get(realm);
        if (ordinaryStock && band != null && grade > 0 && grade <= band.openStockGrade()) return 0;
        return SupplyRules.tierOf(SupplyRules.REALMS.indexOf(realm), grade);
    }

    private static int manualRequired(RegistryAccess registry, Goods goods, boolean ordinaryStock) {
        if (goods.id().equals(BREATHING.toString())) return 0;
        return ModCultivationRegistries.technique(registry, ResourceLocation.parse(goods.id()))
                .flatMap(def -> def.requirements().minimumRealm()
                        .map(realm -> manualTier(realm.getPath(), def.grade(), ordinaryStock))).orElse(20);
    }

    static int stockRequired(RegistryAccess registry, Goods goods) {
        return manualRequired(registry, goods, true);
    }

    static int required(RegistryAccess registry, String region, Goods goods) {
        if (goods.kind().equals("manual")) return manualRequired(registry, goods, false);
        int realm = ProductionOrderRules.realm(region);
        if (realm < 0) return 20;
        if (goods.kind().equals("aptitude")) return SupplyRules.tierOf(realm, 3);
        int local = java.util.stream.Stream.of("herbalist", "smith").flatMap(role -> SupplyRules.get().townOffers(region, role, 0).stream())
                .filter(offer -> offer.goods().item().equals(goods.id())).mapToInt(SupplyRules.Offer::tier).min().orElse(-1);
        if (local >= 0) return local;
        var variant = com.example.yuanxian.drops.BeastMaterialRules.bundled().find(goods.id());
        if (variant.isPresent()) return SupplyRules.tierOf(realm, goods.id().endsWith("_rare") ? 3 : 2);
        if (goods.id().startsWith("yuanxian:formula_")) return SupplyRules.tierOf(realm, 1);
        return 0;
    }

    static int price(Manual manual, Band band) {
        return manual.definition().effects().flatMap(TechniqueEffects::core).map(TechniqueEffects.Core::manualPrice)
                .filter(price -> price > 0).orElse(band.fallback() * (manual.definition().grade() > band.shopGrade() ? 2 : 1));
    }

    static Goods goods(RegistryAccess registry, Manual manual, int price, boolean showSchool) {
        var stack = TechniqueManualItem.manualFor(registry, manual.id());
        var realm = registry.registryOrThrow(ModCultivationRegistries.REALMS).get(manual.realm());
        var type = switch (manual.definition().category()) {
            case CORE -> "心法";
            case ACTIVE -> "绝技";
            case MOVEMENT -> "身法";
            case BODY -> "炼体";
        };
        var school = showSchool ? manual.school() : null;
        return new Goods(manual.id().toString(), NpcDialogueText.of(Component.translatable(manual.definition().translationKey())),
                NpcDialogueText.of(Component.translatable(realm.translationKey())) + " · "
                        + GRADES.get(manual.definition().grade()) + " · " + type
                        + (school == null ? "" : " · " + schoolName(registry, school)),
                "manual", stack, price);
    }

    /** 普通场轮换本州地阶特供，按原价起拍，每场只备一件。 */
    static Optional<SupplyRules.Goods> aptitudeLot(String region, long seed, long day) {
        int realm = ProductionOrderRules.realm(region);
        int interval = rules().aptitudeAuctionDays();
        if (realm < 1 || Math.floorMod(day, interval) != Math.floorMod(seed, interval)) return Optional.empty();
        int required = SupplyRules.tierOf(realm, 3);
        var pool = Stream.of("herbalist", "smith").flatMap(role -> SupplyRules.get().townOffers(region, role, 0).stream())
                .filter(offer -> offer.tier() == required)
                .map(SupplyRules.Offer::goods)
                .filter(goods -> goods.aptitude() != null && goods.aptitudeTier() == Math.min(4, realm + 1))
                .toList();
        if (pool.isEmpty()) return Optional.empty();
        return Optional.of(pool.get(Math.floorMod(seed + day / interval, pool.size())));
    }

    private static Goods material(String kind, String id, int price) {
        var stack = new ItemStack(CommerceInventory.item(id));
        return new Goods(id, NpcDialogueText.of(stack.getHoverName()), kind.equals("herb") ? "药材或丹方" : "炼器材料",
                kind, stack, materialOpening(id, price));
    }

    static int materialOpening(String id, int price) {
        return BeastMaterialRules.bundled().find(id).map(v -> Math.max(price, v.price() + 1)).orElse(price);
    }

    static int realmOrder(RegistryAccess registry, ResourceLocation id) {
        var realm = registry.registryOrThrow(ModCultivationRegistries.REALMS).get(id);
        return realm == null ? Integer.MAX_VALUE : realm.sortOrder();
    }

    static List<Manual> catalogue(RegistryAccess registry) {
        var manuals = new ArrayList<Manual>();
        var exclusive = registry.registryOrThrow(ModCultivationRegistries.HERITAGES).stream()
                .filter(heritage -> heritage.exclusive()).flatMap(heritage -> heritage.techniques().stream())
                .collect(java.util.stream.Collectors.toSet());
        registry.registryOrThrow(ModCultivationRegistries.TECHNIQUES).entrySet().forEach(entry -> {
            var id = entry.getKey().location();
            var definition = entry.getValue();
            definition.requirements().minimumRealm().ifPresent(realm -> {
                if (!exclusive.contains(id) && !com.example.yuanxian.combat.definition.BasicCombat.manual(id) && definition.grade() > 0) {
                    manuals.add(new Manual(id, definition, realm));
                }
            });
        });
        manuals.sort(Comparator.comparing(Manual::id));
        return manuals;
    }

    private static Rules load() {
        try (var stream = BuiltinResources.open("/data/yuanxian/world_sim/tianheng_trade.json")) {
            if (stream == null) throw new IllegalStateException("天衡殿缺少交易规则");
            var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            return parse(json);
        } catch (IOException failure) {
            throw new IllegalStateException("无法读取天衡殿交易规则", failure);
        }
    }

    public static Rules parse(JsonObject json) {
        if (json.get("schema").getAsInt() != 2) throw new IllegalArgumentException("天衡殿交易规则格式无效");
        var bands = new LinkedHashMap<String, Band>();
        json.getAsJsonObject("realms").entrySet().forEach(entry -> {
            var value = entry.getValue().getAsJsonObject();
            int grade = value.get("shop_grade").getAsInt();
            int openGrade = value.has("open_stock_grade") ? value.get("open_stock_grade").getAsInt() : 0;
            int price = value.get("fallback_price").getAsInt();
            int material = value.get("material_price").getAsInt();
            var herbs = materialIds(value, "herbs");
            var metals = materialIds(value, "metals");
            long distinct = Stream.concat(herbs.stream(), metals.stream()).distinct().count();
            if (grade < 1 || grade > 3 || openGrade < 0 || openGrade > 3
                    || price <= 0 || material <= 0 || material > TianhengAuctionData.PRICE_LIMIT
                    || distinct != herbs.size() + metals.size() || distinct < LOTS)
                throw new IllegalArgumentException("天衡殿境界档位无效");
            bands.put(entry.getKey(), new Band(grade, openGrade, price, herbs, metals, material));
        });
        var regions = new LinkedHashMap<String, String>();
        json.getAsJsonObject("regions").entrySet().forEach(entry -> {
            String band = entry.getValue().getAsString();
            if (!bands.containsKey(band)) throw new IllegalArgumentException("天衡殿州城档位无效");
            regions.put(entry.getKey(), band);
        });
        int perRealm = json.get("shelf_per_realm").getAsInt();
        int aptitudeDays = json.get("aptitude_auction_days").getAsInt();
        List<ResourceLocation> entry = !json.has("entry_manuals") ? List.of() : json.getAsJsonArray("entry_manuals").asList().stream()
                .map(value -> ResourceLocation.parse(value.getAsString())).toList();
        int preview = json.get("preview_seconds").getAsInt();
        int lot = json.get("lot_seconds").getAsInt();
        int step = json.get("bid_step_percent").getAsInt();
        int reactionMin = json.get("npc_reaction_min_seconds").getAsInt();
        int reactionMax = json.get("npc_reaction_max_seconds").getAsInt();
        long dedicatedStock = com.example.yuanxian.combat.art.RealmArtTimeline.all().stream()
                .filter(spec -> spec.realm() >= 1 && spec.realm() <= 3)
                .collect(java.util.stream.Collectors.groupingBy(
                        com.example.yuanxian.combat.art.RealmArtTimeline::realm, java.util.stream.Collectors.counting()))
                .values().stream().mapToLong(Long::longValue).max().orElse(0);
        if (bands.size() != 5 || regions.size() != 8 || perRealm < 1 || aptitudeDays < 1
                || 1 + dedicatedStock > STOCK_ROWS || Set.copyOf(entry).size() != entry.size() || 1 + entry.size() + perRealm > STOCK_ROWS
                || preview < 1 || preview > 60 || lot < 10 || lot > 180 || step < 1 || step > 100
                || reactionMin < 1 || reactionMax < reactionMin || reactionMax >= lot)
            throw new IllegalArgumentException("天衡殿交易规则无效");
        return new Rules(Map.copyOf(regions), java.util.Collections.unmodifiableMap(bands), aptitudeDays,
                perRealm, entry, preview * 20, lot * 20, step, reactionMin, reactionMax);
    }

    private static List<String> materialIds(JsonObject band, String key) {
        var ids = new ArrayList<String>();
        band.getAsJsonArray(key).forEach(value -> {
            String id = value.getAsString();
            if (ResourceLocation.tryParse(id) == null) throw new IllegalArgumentException("天衡殿拍品物品 ID 无效");
            ids.add(id);
        });
        if (ids.isEmpty()) throw new IllegalArgumentException("天衡殿拍品材料为空");
        return List.copyOf(ids);
    }
}
