package com.example.yuanxian.sim.commerce;

import com.example.yuanxian.sim.SimDataException;
import com.google.gson.JsonObject;
import java.util.*;

/** Authored offers; player payments are independent of the town's NPC life budget. */
public record CommerceRules(String currency, int stockLimit, int interactionRange, int stationRange,
        int restCooldownTicks, int restSafeTicks, int actionIntervalTicks, double restHealthFraction, double restQiFraction,
        int restPriceQuadratic, List<Offer> offers, List<Staff> staff) {
    public static final int MAX_OFFERS = 256;
    // stock_limit <= 20,000, so a bounded batch stays within signed int currency amounts.
    public static final int MAX_PRICE = 100_000;
    public static final Set<String> ROLES = Set.of("herbalist", "smith", "innkeeper");
    public record Offer(String id, String role, String kind, String item, int quantity, int price,
                        String pool, int units, int initialStock, int capacity, int medicineCost,
                        int pillQuality, int restockDays, int restockStock) {
        public Offer {
            if(pillQuality<0||pillQuality>4||restockDays<0||restockStock<0||restockStock>capacity
                    ||(restockDays==0)!=(restockStock==0))throw new IllegalArgumentException("Invalid quality or restock bounds");
        }
        public boolean unlimited() { return pool.equals("unlimited"); }
        public boolean recycling() { return pool.equals("recycle"); }
        public boolean availableIn(String region) {
            if (!kind.equals("buy") || pillQuality == 0) return true;
            var pill = ProductionOrderRules.get().pills().get(item);
            return pill != null && pill.kind().equals("regular") && pill.realm() <= ProductionOrderRules.realm(region);
        }
        public String stockKey() { return pillQuality > 1 ? item + "#" + pillQuality : item; }
        public Offer withPrice(int price) {
            return new Offer(id, role, kind, item, quantity, price, pool, units, initialStock, capacity,
                    medicineCost, pillQuality, restockDays, restockStock);
        }
    }
    public record Staff(String role, String home, String work) { }
    public CommerceRules { offers=List.copyOf(offers); staff=List.copyOf(staff); }
    /** Old pure simulation fixtures deliberately have no new economy. */
    public static CommerceRules disabled() { return new CommerceRules("yuanxian:low_grade_spirit_stone",1,4,3,1200,100,4,.25,.25,0,List.of(),List.of()); }
    public List<Offer> offers(String role) { return offers.stream().filter(o->o.role().equals(role)).toList(); }
    public Offer offer(String id) { return offers.stream().filter(o->o.id().equals(id)).findFirst().orElse(null); }
    public static String stockItem(String key) { int at=key.indexOf('#');return at<0?key:key.substring(0,at); }
    public static int stockQuality(String key) { int at=key.indexOf('#');return at<0?1:Integer.parseInt(key.substring(at+1)); }
    /** Herb offers share one warehouse; absent offers keep the legacy life limit. */
    public int herbCapacity(int fallback) {
        for (Offer offer : offers) if (offer.pool().equals("herbs")) return offer.capacity();
        return fallback;
    }
    public static CommerceRules parse(String file, JsonObject root) {
        return parse(file, root, ProductionOrderRules.get());
    }

    public static CommerceRules parse(String file, JsonObject root, ProductionOrderRules book) {
        try {
            fields(root,"schema","currency","stock_limit","interaction_range","station_range","rest_cooldown_ticks",
                    "rest_safe_ticks","action_interval_ticks","rest_health_fraction","rest_qi_fraction","offers","staff",
                    "pill_trading","herb_restock","starter_manual","rest_price_quadratic");
            integer(root,"schema",1,1);
            int limit=integer(root,"stock_limit",1,20_000);
            List<Offer> offers=new ArrayList<>(); Set<String> ids=new HashSet<>();
            JsonObject restock=root.getAsJsonObject("herb_restock");
            fields(restock,"interval_days","stock");
            int restockDays=integer(restock,"interval_days",1,365);
            Map<String,Integer> targets=new TreeMap<>();
            for(var entry:restock.getAsJsonObject("stock").entrySet()) {
                String item=resourceId(entry.getKey());
                targets.put(item,integer(restock.getAsJsonObject("stock"),item,1,limit));
            }
            if(targets.isEmpty()||targets.size()>CommerceState.MAX_ITEMS)throw new IllegalArgumentException("Restock item limit");
            JsonObject pills=root.getAsJsonObject("pill_trading");
            fields(pills,"base_sell_price","quality_multipliers","items");
            int sellPrice=integer(pills,"base_sell_price",1,10_000);
            var multipliers=pills.getAsJsonArray("quality_multipliers");
            if(multipliers.size()!=4)throw new IllegalArgumentException("Four pill quality prices required");
            Set<String> pillItems=new HashSet<>();
            for(var value:pills.getAsJsonArray("items")) {
                var pill=value.getAsJsonObject();fields(pill,"item","buy_price","initial_stock","capacity");
                String item=resource(pill,"item");
                if (!book.pills().containsKey(item) || !book.pills().get(item).kind().equals("regular"))
                    throw new IllegalArgumentException("Only regular pills may be resold " + item);
                if(!pillItems.add(item))throw new IllegalArgumentException("Duplicate pill item");
                int buyPrice=integer(pill,"buy_price",sellPrice+1,10_000);
                int capacity=integer(pill,"capacity",1,limit),initial=integer(pill,"initial_stock",0,capacity);
                java.math.BigDecimal previous=java.math.BigDecimal.ZERO;
                for(int quality=1;quality<=4;quality++) {
                    if(!multipliers.get(quality-1).isJsonPrimitive()||!multipliers.get(quality-1).getAsJsonPrimitive().isNumber())
                        throw new IllegalArgumentException("Pill quality multiplier must be numeric");
                    var multiplier=multipliers.get(quality-1).getAsBigDecimal();
                    if(multiplier.compareTo(previous)<=0||multiplier.compareTo(java.math.BigDecimal.TEN)>0
                            ||quality==1&&multiplier.compareTo(java.math.BigDecimal.ONE)!=0)
                        throw new IllegalArgumentException("Invalid pill quality multiplier");
                    previous=multiplier;
                    for(String kind:List.of("buy","sell")) {
                        String id=kind+"_"+item.substring(item.indexOf(':')+1)+(quality==1?"":"_q"+quality);
                        int price=multiplier.multiply(java.math.BigDecimal.valueOf(kind.equals("buy")?buyPrice:sellPrice)).intValueExact();
                        if (kind.equals("buy")) price = book.retail(item, quality);
                        if(!id.matches("[a-z0-9_]{1,96}")||!ids.add(id)||price<1||price>10_000)throw new IllegalArgumentException("Invalid pill price");
                        offers.add(new Offer(id,"herbalist",kind,item,1,price,"items",1,quality==1?initial:0,capacity,0,quality,0,0));
                    }
                }
            }
            if(pillItems.isEmpty())throw new IllegalArgumentException("Missing traded pills");
            Set<String> restocked=new HashSet<>();
            for(var value:root.getAsJsonArray("offers")) {
                JsonObject o=value.getAsJsonObject();
                fields(o,"id","role","kind","item","quantity","price","pool","units","initial_stock","capacity","medicine_cost");
                String id=identifier(o,"id"),role=text(o,"role"),kind=text(o,"kind"),pool=text(o,"pool");
                if(!ids.add(id)||!ROLES.contains(role)||!Set.of("buy","sell","rest").contains(kind)
                        ||!Set.of("items","herbs","service","unlimited").contains(pool)) throw new IllegalArgumentException("Invalid offer "+id);
                int quantity=integer(o,"quantity",0,64),units=integer(o,"units",0,64),
                        capacity=integer(o,"capacity",1,limit),initial=integer(o,"initial_stock",0,capacity),medicine=integer(o,"medicine_cost",0,64);
                String item=resource(o,"item");
                if(kind.equals("rest")) {
                    if(!pool.equals("service")||!role.equals("innkeeper")||quantity!=0||units!=0||initial!=0||medicine!=0||!item.equals("minecraft:air"))
                        throw new IllegalArgumentException("Invalid rest service");
                } else if(quantity<1||units!=quantity||pool.equals("service")||item.equals("minecraft:air")
                        ||pool.equals("herbs")&&(!kind.equals("sell")||!role.equals("herbalist")||initial!=0||medicine!=0)
                        ||pool.equals("unlimited")&&(!kind.equals("buy")||initial!=0||capacity!=1||medicine!=0)
                        ||medicine>0&&(!kind.equals("buy")||!role.equals("herbalist"))) throw new IllegalArgumentException("Invalid commodity");
                int target=kind.equals("buy")&&pool.equals("items")?targets.getOrDefault(item,0):0;
                if(target>capacity||target>0&&(!role.equals("herbalist")||!restocked.add(item)))throw new IllegalArgumentException("Invalid restock offer");
                int price = integer(o, "price", 1, 10_000);
                if (kind.equals("buy") && (book.pills().containsKey(item)
                        || role.equals("herbalist") && !targets.containsKey(item)))
                    throw new IllegalArgumentException("Non-herbal medicine belongs on a supply shelf " + item);
                offers.add(new Offer(id,role,kind,item,quantity,price,pool,units,initial,capacity,medicine,0,target>0?restockDays:0,target));
            }
            if(!restocked.equals(targets.keySet()))throw new IllegalArgumentException("Restock requires matching shop offers");
            // Only daily remedies have a recurring low-grade offer. Production orders also cover combat and breakthrough pills.
            for (var entry : book.pills().entrySet().stream().filter(e -> e.getValue().kind().equals("regular"))
                    .sorted(Map.Entry.comparingByKey()).toList()) {
                String item = entry.getKey();
                if (pillItems.contains(item)) continue;
                var terms = book.terms(entry.getValue());
                String id = "buy_" + item.substring(item.indexOf(':') + 1);
                if (!ids.add(id)) throw new IllegalArgumentException("Duplicate pill offer " + id);
                offers.add(new Offer(id, "herbalist", "buy", item, 1, book.retail(item, 1),
                        "items", 1, terms.retailLimit(), 16, 0, 1, 0, 0));
            }
            for(var material:com.example.yuanxian.drops.BeastMaterialRules.bundled().variants()) {
                String id="recycle_"+material.id().substring(material.id().indexOf(':')+1);
                if(!ids.add(id)||material.price()>MAX_PRICE)throw new IllegalArgumentException("Invalid recycling offer");
                offers.add(new Offer(id,"smith","sell",material.id(),1,material.price(),"recycle",1,0,1,0,0,0,0));
            }
            // Recurring starter supplies occupy the first pages of the purchase tab.
            offers.sort(Comparator.comparingInt(o->o.restockStock()>0?0:1));
            var manual=root.getAsJsonObject("starter_manual");
            fields(manual,"item","price");
            String manualItem=resource(manual,"item");
            if(manualItem.equals("minecraft:air"))throw new IllegalArgumentException("Invalid starter manual");
            int manualPrice=integer(manual,"price",1,10_000);
            for(String role:ROLES.stream().sorted().toList()) {
                String id="buy_starter_manual_"+role;
                if(!ids.add(id))throw new IllegalArgumentException("Duplicate starter offer "+id);
                offers.addFirst(new Offer(id,role,"buy",manualItem,1,manualPrice,"unlimited",1,0,1,0,0,0,0));
            }
            if(offers.size()>MAX_OFFERS)throw new IllegalArgumentException("Offer limit");
            for (Offer buy : offers) {
                if (!buy.kind().equals("buy")) continue;
                if (book.materials().containsKey(buy.item()) || book.pills().containsKey(buy.item())) {
                    int invoice = book.prices(buy.item()).get(Math.max(1, buy.pillQuality()) - 1);
                    if ((long) buy.price() * ProductionOrders.PRICE_SCALE <= (long) invoice * buy.quantity())
                        throw new IllegalArgumentException("Shop price below order floor " + buy.item());
                }
                for (Offer sell : offers) {
                    if (sell.kind().equals("sell") && buy.stockKey().equals(sell.stockKey())
                            && (long) buy.price() * sell.quantity() <= (long) sell.price() * buy.quantity())
                        throw new IllegalArgumentException("Shop price below resale floor " + buy.item());
                }
            }
            // One warehouse entry per item; buy/sell definitions must agree about its bounds and startup stock.
            Map<String,Offer> stocks=new HashMap<>();
            Integer herbCapacity=null;
            for(Offer o:offers) if(o.pool().equals("items")) {
                Offer old=stocks.putIfAbsent(o.stockKey(),o);
                if(old!=null&&(old.initialStock()!=o.initialStock()||old.capacity()!=o.capacity()))
                    throw new IllegalArgumentException("Inconsistent stock "+o.item());
            } else if(o.pool().equals("herbs")) {
                if(herbCapacity!=null&&herbCapacity!=o.capacity())
                    throw new IllegalArgumentException("Inconsistent herb capacity "+o.item());
                herbCapacity=o.capacity();
            }
            List<Staff> staff=new ArrayList<>(); Set<String> roles=new HashSet<>();
            for(var value:root.getAsJsonArray("staff")) {
                var o=value.getAsJsonObject();fields(o,"role","home","work");
                String role=text(o,"role");
                if(!ROLES.contains(role)||!roles.add(role)) throw new IllegalArgumentException("Invalid staff role");
                staff.add(new Staff(role,identifier(o,"home"),identifier(o,"work")));
            }
            String currency=resource(root,"currency");
            if(currency.equals("minecraft:air"))throw new IllegalArgumentException("Invalid currency");
            return new CommerceRules(currency,limit,integer(root,"interaction_range",2,8),
                    integer(root,"station_range",1,8),integer(root,"rest_cooldown_ticks",200,240_000),
                    integer(root,"rest_safe_ticks",0,2400),integer(root,"action_interval_ticks",1,40),
                    decimal(root,"rest_health_fraction",0,1),decimal(root,"rest_qi_fraction",0,1),
                    integer(root,"rest_price_quadratic",1,MAX_PRICE),offers,staff);
        } catch(RuntimeException e) { throw new SimDataException(file,"commerce",e.getMessage()); }
    }
    private static void fields(JsonObject o,String... keys) {
        if(!o.keySet().equals(Set.of(keys))) throw new IllegalArgumentException("Missing/unknown fields: "+o.keySet());
    }
    private static String text(JsonObject o,String k) {
        var v=o.get(k);if(v==null||!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isString())throw new IllegalArgumentException(k);
        return v.getAsString();
    }
    private static String identifier(JsonObject o,String k) {
        String s=text(o,k);if(!s.matches("[a-z0-9_]{1,96}"))throw new IllegalArgumentException(k);return s;
    }
    private static String resource(JsonObject o,String k) {
        return resourceId(text(o,k));
    }
    private static String resourceId(String s) {
        if(s.length()>160||!s.matches("[a-z0-9_.-]+:[a-z0-9_./-]{1,128}"))throw new IllegalArgumentException("resource");return s;
    }
    private static int integer(JsonObject o,String k,int lo,int hi) {
        var v=o.get(k);if(v==null||!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isNumber())throw new IllegalArgumentException(k);
        int n=v.getAsBigDecimal().intValueExact();if(n<lo||n>hi)throw new IllegalArgumentException(k);return n;
    }
    private static double decimal(JsonObject o,String k,double lo,double hi) {
        var v=o.get(k);if(v==null||!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isNumber())throw new IllegalArgumentException(k);
        double n=v.getAsDouble();if(!Double.isFinite(n)||n<lo||n>hi)throw new IllegalArgumentException(k);return n;
    }
}
