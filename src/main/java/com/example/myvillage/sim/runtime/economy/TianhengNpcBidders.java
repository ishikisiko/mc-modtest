package com.example.myvillage.sim.runtime.economy;

import com.example.myvillage.cultivation.CultivationProfile;
import com.example.myvillage.cultivation.SpiritualRoot;
import com.example.myvillage.cultivation.data.ModCultivationRegistries;
import com.example.myvillage.cultivation.data.TechniqueDefinition;
import com.example.myvillage.cultivation.technique.TechniqueRequirementEvaluator;
import com.example.myvillage.entity.npc.NpcSkillRuntime;
import com.example.myvillage.sim.PersonView;
import com.example.myvillage.sim.WorldSim;
import com.example.myvillage.sim.commerce.AuctionPurchases;
import com.example.myvillage.sim.cultivation.NpcHeartLoadout;
import com.example.myvillage.sim.model.Person;
import com.example.myvillage.spiritstone.SpiritStoneDenominations;
import java.math.BigInteger;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;

/** Applies the game's technique definitions to existing ledger people and shop accounts. */
final class TianhengNpcBidders {
    private static final Map<String, String> GRADES = Map.of("low", "low_grade", "middle", "medium_grade", "high", "high_grade");

    private static final class Currency {
        static final List<AuctionPurchases.Denomination> DENOMINATIONS = GRADES.entrySet().stream()
                .map(entry -> new AuctionPurchases.Denomination(entry.getKey(), SpiritStoneDenominations.get()
                        .units(ResourceLocation.fromNamespaceAndPath("yuanxian", entry.getValue()))))
                .sorted(Comparator.comparing(AuctionPurchases.Denomination::units)).toList();
    }

    private TianhengNpcBidders() { }

    static AuctionPurchases.Purchase purchase(String site, int person, TianhengMarkets.Goods goods) {
        var kind = switch (goods.kind()) {
            case "manual" -> AuctionPurchases.Kind.MANUAL;
            case "herb" -> AuctionPurchases.Kind.HERB;
            case "metal" -> AuctionPurchases.Kind.METAL;
            default -> throw new IllegalArgumentException("未知拍品种类 " + goods.kind());
        };
        return new AuctionPurchases.Purchase(site, person, kind, goods.id(), goods.stack().getCount());
    }

    static boolean eligible(WorldSim sim, RegistryAccess registry, AuctionPurchases.Purchase purchase, int price) {
        if (price < 1 || !sim.canBidAtAuction(purchase) || !affords(sim.auctionBalance(purchase), price)) return false;
        return purchase.kind() != AuctionPurchases.Kind.MANUAL || matchesManual(sim, registry, purchase);
    }

    static boolean hold(WorldSim sim, AuctionPurchases.Purchase purchase, int price) {
        return sim.holdAuctionFunds(purchase, price, Currency.DENOMINATIONS);
    }

    private static boolean affords(Map<String, BigInteger> balance, int price) {
        BigInteger total = BigInteger.ZERO;
        for (var tier : Currency.DENOMINATIONS)
            total = total.add(balance.getOrDefault(tier.grade(), BigInteger.ZERO).multiply(tier.units()));
        return total.compareTo(BigInteger.valueOf(price)) >= 0;
    }

    private static boolean matchesManual(WorldSim sim, RegistryAccess registry, AuctionPurchases.Purchase purchase) {
        var person = sim.person(purchase.person()).filter(PersonView::alive).orElse(null);
        if (person == null) return false;
        var id = ResourceLocation.parse(purchase.item());
        var book = ModCultivationRegistries.technique(registry, id).orElse(null);
        if (book == null || !NpcSkillRuntime.executable(id, book)
                || book.isCore() && (!id.getNamespace().equals("yuanxian") || !sim.npcHeartManual(id.getPath()))) return false;

        var hearts = sim.npcHearts(person.id()).orElse(NpcHeartLoadout.EMPTY);
        var school = schoolOf(book);
        if (school.isEmpty() || !school.equals(school(registry, person, hearts)) || known(sim, person, hearts, id)
                || id.getNamespace().equals("yuanxian") && hearts.found().contains(id.getPath())
                || book.previous().filter(previous -> !known(sim, person, hearts, previous)).isPresent()) return false;

        var realmId = ResourceLocation.fromNamespaceAndPath("yuanxian", person.realmId());
        var realm = registry.registryOrThrow(ModCultivationRegistries.REALMS).get(realmId);
        if (realm == null || person.stage() < 0 || person.stage() >= realm.stages().size()) return false;
        var roots = new LinkedHashMap<ResourceLocation, Integer>();
        for (int index = 0; index < Person.ELEMENTS.size(); index++)
            roots.put(ResourceLocation.fromNamespaceAndPath("yuanxian", Person.ELEMENTS.get(index)), person.root().get(index));
        var profile = CultivationProfile.DEFAULT.withRealmAndStage(realmId, realm.stages().get(person.stage()).id())
                .withSpiritualRoot(new SpiritualRoot(roots));
        return TechniqueRequirementEvaluator.evaluate(registry, profile, book).satisfied();
    }

    private static Optional<ResourceLocation> school(RegistryAccess registry, PersonView person, NpcHeartLoadout hearts) {
        for (String id : List.of(person.techniqueId(), hearts.spirit(), hearts.attack(), hearts.defense())) {
            if (id.isEmpty()) continue;
            var definition = ModCultivationRegistries.technique(registry, ResourceLocation.fromNamespaceAndPath("yuanxian", id));
            var school = definition.flatMap(TianhengNpcBidders::schoolOf);
            if (school.isPresent()) return school;
        }
        return Optional.empty();
    }

    static Optional<ResourceLocation> schoolOf(TechniqueDefinition book) {
        if (book.school().isPresent()) return book.school();
        if (book.elements().size() != 1) return Optional.empty();
        var element = book.elements().getFirst();
        if (!element.getNamespace().equals("yuanxian") || !Person.ELEMENTS.contains(element.getPath())) return Optional.empty();
        return Optional.of(ResourceLocation.fromNamespaceAndPath("yuanxian", element.getPath() + "_arts"));
    }

    private static boolean known(WorldSim sim, PersonView person, NpcHeartLoadout hearts, ResourceLocation id) {
        return id.getNamespace().equals("yuanxian")
                        && (person.techniqueId().equals(id.getPath()) || hearts.learned().contains(id.getPath()))
                || Boolean.TRUE.equals(sim.npcPurchasedManuals(person.id()).get(id.toString()));
    }
}
