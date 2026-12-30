package com.example.yuanxian.sim.runtime.economy;

import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.item.TechniqueManualItem;
import com.example.yuanxian.journey.JourneyTriggers;
import com.example.yuanxian.journey.MilestoneTrigger;
import com.example.yuanxian.npc.NpcDialogueText;
import com.example.yuanxian.sim.WorldSim;
import com.example.yuanxian.sim.commerce.CommerceRules;
import com.example.yuanxian.sim.commerce.ProductionOrderRules;
import com.example.yuanxian.sim.commerce.SupplyRules;
import com.example.yuanxian.sim.commerce.TownSupplyEngine.BookOrder;
import com.example.yuanxian.sim.economy.SectSupplyEngine;
import com.example.yuanxian.sim.runtime.commerce.CommerceInventory;
import com.example.yuanxian.sim.runtime.commerce.CommerceMenu;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.HashSet;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

final class SupplyCounters {
    static final String NAV = "nav/";
    static final String PROCURE = "procure";
    static final String SHELF = "shelf";
    static final String GUEST = "guest";
    static final String BOOKS = "books";
    private static final Map<String, String> MODES = new LinkedHashMap<>();
    static {
        MODES.put("search", "品类寻访");
        MODES.put("named", "指名订购");
        MODES.put("heaven", "天品订购");
        MODES.put("legacy", "暗市遗迹寻访");
        MODES.put("art", "化神绝技特订");
    }

    private SupplyCounters() { }

    static List<EconomyMenu.Row> townRows(ServerPlayer player, WorldSim sim, String site, String view, long day) {
        String owner = player.getUUID().toString();
        var rows = new ArrayList<EconomyMenu.Row>();
        nav(rows, "store", "秘籍");
        nav(rows, BOOKS, "寻书订购");
        if (view.equals("store")) {
            String region = sim.lifeSite(site).orElseThrow().regionId();
            for (var goods : TianhengMarkets.stock(player.registryAccess(), region, day, sim.commerceRules())) {
                rows.add(goods.row(goods.id(), TianhengMarkets.stockRequired(player.registryAccess(), goods)));
            }
            return rows;
        }
        var order = sim.townBookOrder(owner).orElse(null);
        if (order != null) {
            bookReceipt(player, sim, site, day, rows, order);
            return rows;
        }
        if (view.equals(BOOKS)) {
            int realm = ProductionOrderRules.realm(sim.lifeSite(site).orElseThrow().regionId());
            MODES.forEach((mode, name) -> {
                if (mode.equals("legacy") && realm < 2 || mode.equals("art") && realm != 4) return;
                rows.add(row(NAV + BOOKS + "/" + mode, name, "minecraft:book", 1, 0, 0,
                        switch (mode) {
                            case "search" -> "选境界、流派、类别和品阶，支付定金。";
                            case "legacy" -> "所需档位 " + SupplyRules.townLabel(SupplyRules.tierOf(2, 4));
                            case "art" -> "所需档位 " + SupplyRules.townLabel(SupplyRules.tierOf(4, 4));
                            default -> "";
                        }, 0));
            });
            return rows;
        }
        var parts = view.split("/");
        if (parts.length != 2 || !MODES.containsKey(parts[1])) return rows;
        String mode = parts[1];
        String region = sim.lifeSite(site).orElseThrow().regionId();
        var choices = bookChoices(player, sim, region, mode);
        for (var choice : choices.values()) {
            if (rows.size() == EconomyMenu.MAX_ROWS) break;
            var first = choice.manuals().getFirst();
            var product = TianhengMarkets.goods(player.registryAccess(), first, choice.deposit(), true)
                    .row("book/" + choice.key(), choice.tier());
            var name = mode.equals("search") ? product.detail() : product.name();
            String detail = mode.equals("search") ? "先付定金，领书时补尾款。" : product.detail();
            rows.add(new EconomyMenu.Row(product.id(), name, product.item(), 1, 0, choice.deposit(),
                    detail + " " + choice.days() + " 日到货", choice.tier(),
                    choice.manuals().stream().map(TianhengMarkets.Manual::id).toList()));
        }
        return rows;
    }

    private static void bookReceipt(ServerPlayer player, WorldSim sim, String site, long day,
                                    List<EconomyMenu.Row> rows, BookOrder order) {
        String name = sim.lifeSite(order.site()).map(s -> s.name()).orElse(order.site());
        var registry = player.registryAccess();
        if (day < order.readyDay() || !site.equals(order.site())) {
            rows.add(row(site.equals(order.site()) ? NAV + BOOKS : "info", "提货州城 · " + name, "minecraft:book", 1, 0, 0,
                    day < order.readyDay() ? "还需 " + (order.readyDay() - day) + " 日" : "已到货", 0));
        } else {
            for (int i = 0; i < order.manuals().size(); i++) {
                var id = ResourceLocation.parse(order.manuals().get(i));
                if (order.mode().equals("search") && CultivationService.getProfile(player).learnedTechniques().containsKey(id))
                    continue;
                var definition = ModCultivationRegistries.technique(registry, id).orElse(null);
                if (definition == null) continue;
                var nameOfBook = NpcDialogueText.of(Component.translatable(definition.translationKey()));
                rows.add(new EconomyMenu.Row("claim/" + i, nameOfBook, "minecraft:book", 1, 0,
                        order.prices().get(i) - order.paid(), "已到货", 0, List.of(id)));
            }
        }
        if (order.mode().equals("search") && site.equals(order.site())) {
            rows.add(row("cancel", "取消寻访", "minecraft:air", 0, 0, 0,
                    "退回 " + order.paid() / 2 + " 下品灵石", 0));
        }
    }

    private record BookChoice(String key, List<TianhengMarkets.Manual> manuals, int tier,
                              int deposit, int days, List<Integer> prices) { }

    private static Map<String, BookChoice> bookChoices(ServerPlayer player, WorldSim sim, String region, String mode) {
        int ceiling = ProductionOrderRules.realm(region);
        String owner = player.getUUID().toString();
        var rules = SupplyRules.get().bookCommissions();
        var terms = rules.terms(mode);
        var groups = new LinkedHashMap<String, List<TianhengMarkets.Manual>>();
        var learned = CultivationService.getProfile(player).learnedTechniques();
        for (var manual : TianhengMarkets.catalogue(player.registryAccess())) {
            int realm = TianhengMarkets.manualRealm(manual);
            int grade = manual.definition().grade();
            if (realm < 0 || realm > ceiling) continue;
            boolean legacy = TianhengMarkets.legacy(manual.id());
            boolean finalArt = TianhengMarkets.finalArt(manual.id());
            boolean eligible = switch (mode) {
                case "search", "named" -> grade <= 3 && !legacy && !finalArt;
                case "heaven" -> grade == 4 && !legacy && !finalArt;
                case "legacy" -> legacy && ceiling >= 2;
                case "art" -> finalArt && ceiling == 4;
                default -> false;
            };
            if (!eligible || (mode.equals("search") ? learned.containsKey(manual.id())
                    : sim.supplyManualCommissioned(owner, manual.id().toString()))) continue;
            String key = mode.equals("search")
                    ? realm + "/" + grade + "/" + manual.definition().category().ordinal() + "/" + manual.school()
                    : manual.id().toString();
            groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(manual);
        }
        var result = new LinkedHashMap<String, BookChoice>();
        groups.forEach((key, manuals) -> {
            var first = manuals.getFirst();
            int realm = TianhengMarkets.manualRealm(first), grade = first.definition().grade();
            int tier = switch (mode) {
                case "search" -> SupplyRules.tierOf(realm, Math.max(2, grade));
                case "named" -> SupplyRules.tierOf(realm, 3);
                case "heaven" -> SupplyRules.tierOf(realm, 4);
                case "legacy" -> SupplyRules.tierOf(2, 4);
                case "art" -> SupplyRules.tierOf(4, 4);
                default -> throw new IllegalArgumentException("unavailable");
            };
            var band = TianhengMarkets.rules().bands().get(first.realm().getPath());
            var prices = manuals.stream().map(m -> price(TianhengMarkets.price(m, band), terms.getFirst())).toList();
            int minimum = prices.stream().mapToInt(Integer::intValue).min().orElseThrow();
            int deposit = mode.equals("search") ? price(minimum, rules.deposit()) : minimum;
            result.put(key, new BookChoice(key, manuals, tier, deposit, terms.get(grade == 3 ? 2 : 1), prices));
        });
        return result;
    }

    private static int price(int base, int percent) {
        return Math.toIntExact(((long) base * percent + 99) / 100);
    }

    static String townAct(ServerPlayer player, WorldSim sim, EconomyMenu menu, EconomyMenu.Row row) {
        String owner = player.getUUID().toString();
        long day = EconomyRuntime.day(player);
        if (row.id().startsWith("book/")) {
            String mode = menu.marketView.split("/")[1];
            String region = sim.lifeSite(menu.site).orElseThrow().regionId();
            var choice = bookChoices(player, sim, region, mode).get(row.id().substring(5));
            if (choice == null || row.cost() != choice.deposit()) return "stale";
            if (sim.townSupplyTier(owner) < choice.tier()) return "supply_locked";
            if (sim.townBookOrder(owner).isPresent()) return "stale";
            var indices = new ArrayList<Integer>();
            for (int i = 0; i < choice.manuals().size(); i++) indices.add(i);
            Collections.shuffle(indices, new Random(player.serverLevel().getSeed() ^ menu.site.hashCode()
                    ^ day ^ player.getUUID().getLeastSignificantBits() ^ choice.key().hashCode()));
            var picked = indices.stream().limit(3).toList();
            var order = new BookOrder(menu.site, day + choice.days(), mode, choice.deposit(),
                    picked.stream().map(i -> choice.manuals().get(i).id().toString()).toList(),
                    picked.stream().map(i -> choice.prices().get(i)).toList());
            var plan = EconomyInventory.tianhengPayment(player, order.paid(), ItemStack.EMPTY);
            if (!plan.ready()) return plan.result();
            return sim.placeTownBookOrder(owner, order, choice.tier(), plan::commit) ? "book_ordered" : "stale";
        }
        var order = sim.townBookOrder(owner).orElse(null);
        if (order == null || !order.site().equals(menu.site)) return "stale";
        if (row.id().equals("cancel")) {
            var plan = EconomyInventory.tianhengReceipt(player, order.paid() / 2, ItemStack.EMPTY);
            if (!plan.ready()) return plan.result();
            return sim.settleTownBookOrder(owner, menu.site, order, -1, day, plan::commit) ? "book_cancelled" : "stale";
        }
        if (!row.id().startsWith("claim/") || day < order.readyDay()) return "not_ready";
        int index = Integer.parseInt(row.id().substring(6));
        if (index >= order.manuals().size()) return "stale";
        var id = ResourceLocation.parse(order.manuals().get(index));
        if (order.mode().equals("search") && CultivationService.getProfile(player).learnedTechniques().containsKey(id))
            return "already_known";
        var stack = TechniqueManualItem.manualFor(player.registryAccess(), id);
        if (stack.isEmpty() || row.cost() != order.prices().get(index) - order.paid()) return "stale";
        var plan = EconomyInventory.tianhengPayment(player, row.cost(), stack);
        if (!plan.ready()) return plan.result();
        if (!sim.settleTownBookOrder(owner, menu.site, order, index, day, plan::commit)) return "stale";
        JourneyTriggers.milestone(player, order.mode().equals("search")
                ? MilestoneTrigger.Event.MANUAL_SEARCHED : MilestoneTrigger.Event.MANUAL_ORDERED);
        return "claimed";
    }

    static List<EconomyMenu.Row> sectRows(ServerPlayer player, WorldSim sim, int sect, String view, long day) {
        var rows = new ArrayList<EconomyMenu.Row>();
        nav(rows, PROCURE, "宗门采买");
        nav(rows, SHELF, "琳琅阁");
        nav(rows, GUEST, "客卿传法");
        String owner = player.getUUID().toString();
        var account = sim.sectSupplyAccount(owner, sect);
        if (account.hostile()) return rows;
        if (view.equals(PROCURE)) {
            var procurement = sim.sectProcurement(sect);
            if (procurement == null) return rows;
            for (int slot = 0; slot < procurement.orders().size(); slot++) {
                var order = procurement.orders().get(slot);
                var stack = new ItemStack(CommerceInventory.item(order.item()));
                int low = order.prices().getFirst(), high = order.prices().getLast();
                String detail = "宗门已收 " + order.filled() + "/" + order.total() + "，你已交 "
                        + order.delivered().getOrDefault(owner, 0) + "/" + order.personal()
                        + "，每件 " + stones(low) + (low == high ? "" : "–" + stones(high)) + "灵石";
                // 采买行的 cost 以万分之一下品灵石计。各成色价钱不同时为 0，界面只写范围，不算总价。
                rows.add(row("proc/" + procurement.month() + "/" + slot, NpcDialogueText.of(stack.getHoverName()), order.item(),
                        order.remaining(owner), 0, low == high ? low : 0, detail, 0));
            }
        } else if (view.equals(SHELF)) {
            var offers = sim.sectSupplyOffers(owner, sect);
            var sectView = sim.sect(sect).orElseThrow();
            for (int index = 0; index < offers.size(); index++) {
                var offer = offers.get(index);
                var entry = offer.goods();
                int remaining = sim.sectSupplyRemaining(owner, sect, offer, day);
                var stack = CommerceMenu.supplyStack(entry);
                var spec = SupplyRules.get().sectTiers().get(sectView.tierId()).get(offer.tier() - 1);
                String name = NpcDialogueText.of(stack.getHoverName());
                if (entry.aptitude() != null) name = entry.aptitudeTier() + "阶" + name;
                rows.add(row(shelfId(index, entry), name, entry.item(), remaining,
                        entry.quality(), account.member() ? entry.contribution() : entry.price(),
                        account.tier() < offer.tier() ? "需 " + offer.tier() + " 档 · " + spec.name()
                                : account.standing() < 0 ? "需交情达到 0" : "可购 " + remaining + " 份", offer.tier()));
            }
            sim.sectBarter(owner, sect).ifPresent(offer -> {
                var barter = SupplyRules.get().sectBarter();
                var stack = CommerceMenu.supplyStack(offer.goods());
                var required = new ItemStack(CommerceInventory.item(barter.item()));
                int remaining = sim.sectSupplyRemaining(owner, sect, offer, day);
                rows.add(row("barter", NpcDialogueText.of(stack.getHoverName()), offer.goods().item(), remaining, 0, 0,
                        "交 " + barter.count() + " 份" + NpcDialogueText.of(required.getHoverName()) + "，可换 " + remaining + " 份",
                        offer.tier()));
            });
        } else if (view.equals(GUEST)) {
            if (!account.member()) for (var guest : sim.sectGuestManuals(sect)) {
                var id = ResourceLocation.tryParse(guest.technique());
                var definition = id == null ? null : ModCultivationRegistries.technique(player.registryAccess(), id).orElse(null);
                if (definition == null || sim.guestManualClaimed(owner, guest.technique())) continue;
                int price = guestPrice(player, id, guest);
                var stack = TechniqueManualItem.manualFor(player.registryAccess(), id);
                if (stack.isEmpty()) continue;
                String notice = "需 " + guest.tier() + " 档，交情 " + guest.standing();
                if (guest.realmRequired()) notice += "，达到修炼境界并习得前置";
                if (guest.tribute()) notice += "，另交 " + tributeCount(definition) + " 颗极品"
                        + NpcDialogueText.of(new ItemStack(CommerceInventory.item(tributeItem(definition))).getHoverName());
                var qualification = qualifications(player, definition);
                boolean available = account.standing() >= guest.standing()
                        && (!guest.realmRequired() || qualification.realm() && qualification.previous());
                rows.add(new EconomyMenu.Row("guest/" + guest.technique(), NpcDialogueText.of(stack.getHoverName()), "minecraft:book",
                        available ? 1 : 0, 0, price, notice, guest.tier(), List.of(id)));
            }
        }
        return rows;
    }

    // 货架行携带预览所需的组件标识。成交仍按服务端最新货单构造实物。
    private static String shelfId(int index, SupplyRules.Goods goods) {
        String id = "shelf/" + index;
        return goods.aptitude() == null ? id
                : id + "/" + goods.trainingKind() + "/" + goods.aptitude() + "/" + goods.aptitudeTier();
    }

    static String sectAct(ServerPlayer player, WorldSim sim, EconomyMenu menu, EconomyMenu.Row row, int count) {
        String owner = player.getUUID().toString();
        var account = sim.sectSupplyAccount(owner, menu.sectId);
        if (account.hostile()) return "supply_hostile";
        if (row.id().startsWith("proc/")) {
            var parts = row.id().split("/");
            int slot = Integer.parseInt(parts[2]);
            var list = sim.sectProcurement(menu.sectId);
            if (list == null || list.month() != Long.parseLong(parts[1])) return "stale";
            var order = list.orders().get(slot);
            if (count < 1 || count > order.remaining(owner)) return "supply_limit";
            var access = SpiritStoneSources.open(player);
            var copies = access.copies();
            var received = take(copies, order.item(), ProductionOrderRules.get().pills().containsKey(order.item())
                    ? "pill" : order.kind(), count, 1, 4);
            if (received.isEmpty()) return "missing_items";
            if (!EconomyInventory.returnStones(copies, java.math.BigInteger.valueOf(SectSupplyEngine.payout(order, received))))
                return "inventory_full";
            return sim.deliverSectProcurement(owner, menu.sectId, list.month(), slot, received,
                    () -> access.commit(copies)) ? "completed" : "stale";
        }
        if (account.standing() < 0) return "supply_standing";
        if (account.tier() < row.requiredTier()) return "supply_locked";
        if (row.id().equals("barter")) {
            var offer = sim.sectBarter(owner, menu.sectId).orElseThrow();
            var barter = SupplyRules.get().sectBarter();
            long day = EconomyRuntime.day(player);
            if (sim.sectSupplyRemaining(owner, menu.sectId, offer, day) == 0) return "supply_limit";
            var access = SpiritStoneSources.open(player);
            var copies = access.copies();
            if (take(copies, barter.item(), "material", barter.count(), 1, 1).isEmpty()) return "missing_items";
            if (!EconomyInventory.insert(copies, CommerceMenu.supplyStack(offer.goods()), 1, false)) return "inventory_full";
            return sim.tradeSectBarter(owner, menu.sectId, day, () -> access.commit(copies)) ? "exchanged" : "stale";
        }
        if (row.id().startsWith("shelf/")) {
            int index = Integer.parseInt(row.id().split("/")[1]);
            var offers = sim.sectSupplyOffers(owner, menu.sectId);
            if (index >= offers.size()) return "stale";
            var offer = offers.get(index);
            var entry = offer.goods();
            if (!row.id().equals(shelfId(index, entry)) || !row.item().equals(entry.item())
                    || row.quality() != entry.quality() || row.requiredTier() != offer.tier()) return "stale";
            long day = EconomyRuntime.day(player);
            if (row.cost() != (account.member() ? entry.contribution() : entry.price())) return "stale";
            int wanted = Math.max(1, count);
            if (wanted > sim.sectSupplyRemaining(owner, menu.sectId, offer, day)) return "supply_limit";
            if (account.member() && account.contribution() < (long) entry.contribution() * wanted) return "insufficient_contribution";
            var item = CommerceMenu.supplyStack(entry).copyWithCount(wanted);
            var plan = account.member() ? EconomyInventory.goods(player, item, wanted)
                    : EconomyInventory.tianhengPayment(player, Math.multiplyExact(entry.price(), wanted), item);
            if (!plan.ready()) return plan.result();
            return sim.buySectSupply(owner, menu.sectId, index, day, wanted, plan::commit) ? "exchanged" : "stale";
        }
        if (!row.id().startsWith("guest/") || account.member()) return "unavailable";
        String manual = row.id().substring(6);
        var guest = sim.sectGuestManuals(menu.sectId).stream().filter(g -> g.technique().equals(manual)).findFirst().orElse(null);
        if (guest == null || sim.guestManualClaimed(owner, manual)) return "supply_limit";
        if (account.standing() < guest.standing()) return "supply_standing";
        var id = ResourceLocation.parse(manual);
        var definition = ModCultivationRegistries.technique(player.registryAccess(), id).orElseThrow();
        var qualification = qualifications(player, definition);
        if (guest.realmRequired() && (!qualification.realm() || !qualification.previous())) return "manual_requirements";
        int price = guestPrice(player, id, guest);
        if (price != row.cost()) return "stale";
        var access = SpiritStoneSources.open(player);
        var copies = access.copies();
        if (guest.tribute() && take(copies, tributeItem(definition), "pill", tributeCount(definition), 4, 4).isEmpty())
            return "tribute_missing";
        String payment = EconomyInventory.collectStones(copies, price);
        if (!payment.equals("ok")) return payment;
        var book = TechniqueManualItem.manualFor(player.registryAccess(), id);
        if (book.isEmpty() || !EconomyInventory.insert(copies, book, 1, false)) return "inventory_full";
        var proof = new SectSupplyEngine.Qualifications(qualification.realm(), qualification.previous(), true);
        if (!sim.claimGuestManual(owner, menu.sectId, guest, proof, () -> access.commit(copies))) return "stale";
        JourneyTriggers.milestone(player, MilestoneTrigger.Event.MANUAL_TAUGHT);
        return "claimed";
    }

    private static Map<String, Integer> take(List<ItemStack> copies, String itemId, String kind, int count, int min, int max) {
        var item = CommerceInventory.item(itemId);
        var delivered = new TreeMap<String, Integer>();
        for (int quality = min; quality <= max && count > 0; quality++) {
            for (int slot = 0; slot < 36 && count > 0; slot++) {
                var stack = copies.get(slot);
                if (!stack.is(item) || CommerceInventory.orderGrade(stack, kind) != quality) continue;
                int take = Math.min(count, stack.getCount());
                stack.shrink(take);
                count -= take;
                delivered.merge(itemId + "#" + quality, take, Integer::sum);
            }
        }
        return count == 0 ? delivered : Map.of();
    }

    private static String stones(int tenThousandths) {
        return java.math.BigDecimal.valueOf(tenThousandths, 4).setScale(1, java.math.RoundingMode.DOWN)
                .stripTrailingZeros().toPlainString();
    }

    private static int guestPrice(ServerPlayer player, ResourceLocation id, SectSupplyEngine.Guest guest) {
        var definition = ModCultivationRegistries.technique(player.registryAccess(), id).orElseThrow();
        var realm = definition.requirements().minimumRealm().orElse(ResourceLocation.parse("yuanxian:qi_refining"));
        var band = TianhengMarkets.rules().bands().getOrDefault(realm.getPath(), TianhengMarkets.rules().bands().get("qi_refining"));
        return price(TianhengMarkets.price(new TianhengMarkets.Manual(id, definition, realm), band), guest.percent());
    }

    private record ManualQualification(boolean realm, boolean previous) { }

    private static ManualQualification qualifications(ServerPlayer player,
            com.example.yuanxian.cultivation.data.TechniqueDefinition definition) {
        var profile = CultivationService.getProfile(player);
        var registry = player.registryAccess();
        boolean realm = definition.requirements().minimumRealm().filter(required ->
                TianhengMarkets.realmOrder(registry, profile.realmId()) < TianhengMarkets.realmOrder(registry, required)).isEmpty();
        var seen = new HashSet<ResourceLocation>();
        for (var previous = definition.previous(); previous.isPresent(); ) {
            var id = previous.orElseThrow();
            if (!seen.add(id) || !profile.learnedTechniques().containsKey(id))
                return new ManualQualification(realm, false);
            var parent = ModCultivationRegistries.technique(registry, id).orElse(null);
            if (parent == null) return new ManualQualification(realm, false);
            previous = parent.previous();
        }
        return new ManualQualification(realm, true);
    }

    private static String tributeBand(com.example.yuanxian.cultivation.data.TechniqueDefinition definition) {
        return definition.requirements().minimumRealm().filter(r -> r.getPath().equals("spirit_transformation"))
                .isPresent() ? "spirit" : "nascent";
    }

    private static String tributeItem(com.example.yuanxian.cultivation.data.TechniqueDefinition definition) {
        return SupplyRules.get().tribute().get(tributeBand(definition)).getFirst();
    }

    private static int tributeCount(com.example.yuanxian.cultivation.data.TechniqueDefinition definition) {
        return Integer.parseInt(SupplyRules.get().tribute().get(tributeBand(definition)).get(1));
    }

    private static void nav(List<EconomyMenu.Row> rows, String view, String name) {
        rows.add(row(NAV + view, name, "minecraft:air", 0, 0, 0, "", 0));
    }

    private static EconomyMenu.Row row(String id, String name, String item, int count, int quality,
                                       int cost, String detail, int tier) {
        return new EconomyMenu.Row(id, name, item, count, quality, cost, detail, tier);
    }
}
