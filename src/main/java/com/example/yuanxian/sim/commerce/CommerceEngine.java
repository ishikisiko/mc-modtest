package com.example.yuanxian.sim.commerce;

import com.example.yuanxian.region.runtime.RungLadder;
import com.example.yuanxian.sim.engine.SimContext;
import com.example.yuanxian.sim.life.*;
import com.example.yuanxian.sim.profession.ProfessionEngine;
import java.util.*;

/** Ledger half of a server-thread transaction. No ItemStacks, networking or second NPC identity. */
public final class CommerceEngine {
    public record Quote(String result,String siteId,int personId,long epoch,String offerId,
                        long revision,int available,int price,String playerId,int quantity) {
        public boolean ready() { return result.equals("ok"); }
    }
    private CommerceEngine() { }
    /** Add newly configured goods on load; a saved zero remains sold out. */
    public static void reconcileOffers(SimContext ctx) {
        for(var entry:ctx.state.commerce.markets.entrySet()) {
            var market = entry.getValue();
            String region = ctx.state.life.sites.get(entry.getKey()).regionId();
            Map<String,Integer> additions=new TreeMap<>();
            for(var offer:ctx.data.commerceRules().offers())
                if(offer.pool().equals("items") && offer.availableIn(region) && !market.items.containsKey(offer.stockKey()))
                    additions.putIfAbsent(offer.stockKey(),offer.initialStock());
            if(additions.isEmpty())continue;
            if(market.items.size()+additions.size()>CommerceState.MAX_ITEMS||market.revision==Long.MAX_VALUE)
                throw new com.example.yuanxian.sim.SimFormatException("commerce: cannot add new catalogue goods");
            market.items.putAll(additions);
            market.revision++;
        }
    }
    public static boolean initialize(SimContext ctx,String site) {
        if(!ctx.state.life.sites.containsKey(site)) throw new IllegalArgumentException("unknown_site");
        if(ctx.state.commerce.markets.containsKey(site)) return false;
        if(ctx.state.commerce.markets.size()>=CommerceState.MAX_MARKETS) throw new IllegalArgumentException("market_limit");
        var market=new CommerceState.Market();
        String region = ctx.state.life.sites.get(site).regionId();
        for(var o:ctx.data.commerceRules().offers()) if(o.pool().equals("items") && o.availableIn(region)) {
            market.items.putIfAbsent(o.stockKey(),o.restockStock()>0?o.restockStock():o.initialStock());
        }
        long interval=restockInterval(ctx,ctx.state.life.ticksPerDay);
        if(interval>0)market.nextRestockAt=add(Math.max(0,ctx.state.life.clockTicks),interval);
        ctx.state.commerce.markets.put(site,market);return true;
    }
    private static long restockInterval(SimContext ctx,int ticksPerDay) {
        return ctx.data.commerceRules().offers().stream().filter(o->o.restockDays()>0)
                .mapToLong(o->(long)o.restockDays()*ticksPerDay).findFirst().orElse(0);
    }
    private static long add(long a,long b) { return a>Long.MAX_VALUE-b?Long.MAX_VALUE:a+b; }
    /** One bounded delivery per market, independent of bodies, menus, or daylight commands. */
    public static boolean advanceClock(SimContext ctx,long previous,long now,int oldDayTicks,int dayTicks,boolean paused) {
        long interval=restockInterval(ctx,dayTicks);
        boolean changed = !paused && (previous < 0 || previous / oldDayTicks != now / dayTicks)
                && ProductionOrders.refresh(ctx);
        if(interval==0)return changed;
        for(var entry:ctx.state.commerce.markets.entrySet()) {
            var market = entry.getValue();
            if(market.nextRestockAt==0||previous<0) {
                market.nextRestockAt=add(now,interval);changed=true;continue;
            }
            if(dayTicks!=oldDayTicks) {
                long remaining=Math.max(0,market.nextRestockAt-Math.max(0,previous));
                long scaled=java.math.BigInteger.valueOf(remaining).multiply(java.math.BigInteger.valueOf(dayTicks))
                        .add(java.math.BigInteger.valueOf(oldDayTicks-1)).divide(java.math.BigInteger.valueOf(oldDayTicks))
                        .min(java.math.BigInteger.valueOf(Long.MAX_VALUE)).longValueExact();
                market.nextRestockAt=add(Math.max(0,previous),scaled);changed=true;
            }
            if(paused) {
                if(now>previous){market.nextRestockAt=add(market.nextRestockAt,now-Math.max(0,previous));changed=true;}
                continue;
            }
            if(now<=previous||now<market.nextRestockAt||market.revision==Long.MAX_VALUE)continue;
            boolean delivered=false;
            for(var offer:ctx.data.commerceRules().offers())if(offer.restockStock()>0) {
                int count=market.items.getOrDefault(offer.stockKey(),0);
                int target = market.prosperity.retail(offer.restockStock(), ProductionOrders.day(ctx));
                if(count<target) {market.items.put(offer.stockKey(),target);delivered=true;}
            }
            var book = ProductionOrderRules.get();
            String region = ctx.state.life.sites.get(entry.getKey()).regionId();
            for (var offer : ctx.data.commerceRules().offers()) {
                var pill = book.pills().get(offer.item());
                if (pill == null || !offer.kind().equals("buy") || offer.pillQuality() > 1 || !offer.availableIn(region)) continue;
                int target = market.prosperity.retail(book.terms(pill).retailLimit(), ProductionOrders.day(ctx));
                if (market.items.getOrDefault(offer.stockKey(), 0) < target) {
                    market.items.put(offer.stockKey(), target);
                    delivered = true;
                }
            }
            // Missed weeks do not accumulate goods. Keep the original delivery cadence.
            long untilNext=interval-Math.floorMod(now-market.nextRestockAt,interval);
            market.nextRestockAt=add(now,untilNext);
            if(delivered)market.revision++;
            changed=true;
        }
        return changed;
    }
    public static Optional<CommerceView> view(SimContext ctx,String site) {
        var market=ctx.state.commerce.markets.get(site);var supplies=ctx.state.life.supplies.get(site);
        return market==null||supplies==null?Optional.empty():Optional.of(new CommerceView(site,market.revision,
                market.transactions,supplies.treasury,market.items,market.staffedRoles));
    }
    /** Bounded, deterministic recruitment from existing LOCAL eligible people; never synthesize people. */
    public static List<Integer> staff(SimContext ctx,String siteId) {
        var market=ctx.state.commerce.markets.get(siteId);var site=ctx.state.life.sites.get(siteId);
        if(market==null||site==null||market.revision>Long.MAX_VALUE-CommerceRules.ROLES.size())return List.of();
        List<Integer> added=new ArrayList<>();
        for(var job:ctx.data.commerceRules().staff()) {
            if(market.staffedRoles.contains(job.role()))continue;
            var existing=ctx.state.life.residents.values().stream().filter(r->r.siteId.equals(siteId)&&r.role.equals(job.role())).findFirst();
            if(existing.isPresent()){market.staffedRoles.add(job.role());market.revision++;continue;}
            LifePlace home=site.place(job.home()).orElse(null),work=site.place(job.work()).orElse(null);
            if(home==null||work==null||!home.kind().equals("rest")||!work.kind().equals("work")
                    ||!available(ctx,siteId,home.id())||!available(ctx,siteId,work.id()))continue;
            long dx=(long)home.x()-work.x(),dy=(long)home.y()-work.y(),dz=(long)home.z()-work.z();
            if(dx*dx+dy*dy+dz*dz>(long)ctx.data.lifeRules().maxPathDistance()*ctx.data.lifeRules().maxPathDistance())continue;
            if(ctx.state.life.residents.values().stream().filter(r->r.siteId.equals(siteId)).count()>=ctx.data.lifeRules().maxResidentsPerSite()
                    ||ctx.state.life.residents.values().stream().filter(r->r.siteId.equals(siteId)&&r.homeId.equals(home.id())).count()>=home.capacity())continue;
            var person=ctx.state.persons.values().stream().filter(p->p.regionId.equals(site.regionId())&&p.sectId<0
                    &&!p.awaitingCapitalHome&&!p.status.equals("travelling")&&!p.status.equals("secluded")&&!ctx.state.life.residents.containsKey(p.id)
                    &&!ctx.state.combat.leases.containsKey(p.id)
                    &&(ctx.state.combat.profiles.get(p.id)==null || ctx.state.combat.profiles.get(p.id).body()==null
                    ||!ctx.state.combat.profiles.get(p.id).body().unresolved())).findFirst();
            if(person.isEmpty())continue;
            if(LifeEngine.assign(ctx,person.get().id,siteId,job.role(),job.home(),job.work())) {
                market.staffedRoles.add(job.role());market.revision++;added.add(person.get().id);
            }
        }
        return List.copyOf(added);
    }
    public static Quote quote(SimContext ctx,int person,long epoch,String offerId,String player) {
        return quote(ctx,person,epoch,offerId,player,1);
    }
    public static Quote quote(SimContext ctx,int person,long epoch,String offerId,String player,int quantity) {
        var o=ctx.data.commerceRules().offer(offerId);var r=ctx.state.life.residents.get(person);
        String site=r==null?"":r.siteId;var m=ctx.state.commerce.markets.get(site);
        String reason="ok";int count=0;
        boolean playerKnown=com.example.yuanxian.sim.social.SocialEngine.actor(ctx.state.social,ctx.state,
                com.example.yuanxian.sim.social.ActorRef.player(player)).isPresent();
        if(quantity<1||quantity>ctx.data.commerceRules().stockLimit()||o!=null&&o.kind().equals("rest")&&quantity!=1)reason="invalid_quantity";
        else if(!playerKnown)reason="unavailable";
        else if(ctx.state.scheduler.paused())reason="paused";
        else if(o==null||r==null||m==null||!ctx.state.persons.containsKey(person))reason="unavailable";
        else if(!o.availableIn(ctx.state.life.sites.get(site).regionId()))reason="unavailable";
        else if(!r.embodied||r.epoch!=epoch||ctx.state.combat.engaged.contains(person))reason="unavailable";
        else if(hostile(ctx,person,player))reason="hostile";
        else if(com.example.yuanxian.sim.economy.PlayerEconomy.reputation(ctx,player)<ctx.data.playerEconomy().reputationFor(o))reason="reputation_low";
        else if(!LifeEngine.merchantDaytime(ctx)||!r.role.equals(o.role())||!r.activity.equals("work")||!r.phase.equals("working")
                ||!r.targetId.equals(r.workId)||!available(ctx,site,r.workId))reason="off_duty";
        else if(o.kind().equals("rest")) {
            long now=Math.max(0,ctx.state.life.clockTicks);
            if(ctx.state.commerce.restUntil.getOrDefault(player,0L)>now) reason="rest_cooldown";
            else if(!ctx.state.commerce.restUntil.containsKey(player)&&ctx.state.commerce.restUntil.entrySet().stream()
                    .filter(e->e.getValue()>now).count()>=CommerceState.MAX_COOLDOWNS)reason="unavailable";
            else count=1;
        } else {
            var s=ctx.state.life.supplies.get(site);
            if(o.kind().equals("buy")) {
                count = o.unlimited() ? ctx.data.commerceRules().stockLimit() : m.items.getOrDefault(o.stockKey(), 0) / o.units();
                int remaining = pillRemaining(ctx, o, player, m.prosperity);
                if (remaining < quantity && count >= quantity) reason = "purchase_limit";
                count = Math.min(count, remaining);
            }
            else count=o.recycling()?ctx.data.commerceRules().stockLimit():o.pool().equals("herbs")
                    ?Math.min(ProfessionEngine.stockCapacity(ctx,site)-s.stock,
                            o.capacity()-s.herbStock.getOrDefault(o.item(),0))/o.units()
                    :(o.capacity()-m.items.getOrDefault(o.stockKey(),0))/o.units();
            if(count<quantity && reason.equals("ok"))reason=o.kind().equals("sell")?"cannot_buy":"out_of_stock";
        }
        return new Quote(reason,site,person,epoch,offerId,m==null?-1:m.revision,Math.max(0,count),
                o==null||quantity<1||quantity>ctx.data.commerceRules().stockLimit()?0:unitPrice(ctx,site,o)*quantity,
                player,quantity);
    }

    private static int unitPrice(SimContext ctx, String siteId, CommerceRules.Offer offer) {
        if (!offer.kind().equals("rest")) return offer.price();
        var site = ctx.state.life.sites.get(siteId);
        if (site == null) return offer.price();
        int tier = ctx.region(site.regionId()).tier();
        int rung = RungLadder.ladder(ctx.graph).indexOf(tier);
        if (rung <= 0) return offer.price();
        int rungNumber = rung + 1;
        long price = offer.price() + (long) ctx.data.commerceRules().restPriceQuadratic() * rungNumber * rungNumber;
        return (int) Math.min(price, CommerceRules.MAX_PRICE);
    }
    /** Caller first prepares a complete inventory replacement, then commits this receipt once. */
    public static boolean commit(SimContext ctx,Quote expected,String player) {
        Quote fresh=quote(ctx,expected.personId(),expected.epoch(),expected.offerId(),player,expected.quantity());
        if(!expected.equals(fresh)||!expected.playerId().equals(player)||!expected.ready())return false;
        var o=ctx.data.commerceRules().offer(expected.offerId());var m=ctx.state.commerce.markets.get(expected.siteId());
        var s=ctx.state.life.supplies.get(expected.siteId());
        if(m.revision==Long.MAX_VALUE||m.transactions==Long.MAX_VALUE||s.services==Long.MAX_VALUE)return false;
        int units=o.units()*fresh.quantity();
        if(o.kind().equals("sell")) {
            if(o.pool().equals("herbs")) {
                s.stock+=units;
                s.herbStock.merge(o.item(),units,Integer::sum);
            }
            else if(!o.recycling())m.items.put(o.stockKey(),m.items.getOrDefault(o.stockKey(),0)+units);
        } else {
            if(o.kind().equals("rest")) {
                long now=Math.max(0,ctx.state.life.clockTicks);
                ctx.state.commerce.restUntil.entrySet().removeIf(e->e.getValue()<=now);
                ctx.state.commerce.restUntil.put(player,now>Long.MAX_VALUE-ctx.data.commerceRules().restCooldownTicks()
                        ?Long.MAX_VALUE:now+ctx.data.commerceRules().restCooldownTicks());
                s.services++;
            } else {
                if (!o.unlimited()) m.items.put(o.stockKey(), m.items.get(o.stockKey()) - units);
                recordPillPurchase(ctx, o, player, units);
            }
            if (ctx.data.commerceRules().currency().equals("yuanxian:low_grade_spirit_stone"))
                m.shopStones.merge(o.role(), java.math.BigInteger.valueOf(fresh.price()), java.math.BigInteger::add);
        }
        m.revision++;m.transactions++;return true;
    }
    /** Compatibility hook: a shop clerk never prepares medicine or refills stock. */
    public static void restock(SimContext ctx,LifeResident r) { }
    private static int pillRemaining(SimContext ctx, CommerceRules.Offer offer, String player, TownProsperity prosperity) {
        var book = ProductionOrderRules.get();
        var pill = book.pills().get(offer.item());
        if (pill == null) return Integer.MAX_VALUE;
        var receipt = ctx.state.commerce.pillPurchases.get(player + "/" + offer.item());
        int used = receipt == null ? 0 : receipt.used(ProductionOrders.day(ctx));
        return Math.max(0, Math.min(64, prosperity.retail(book.terms(pill).retailLimit(), ProductionOrders.day(ctx))) - used) / offer.units();
    }
    private static void recordPillPurchase(SimContext ctx, CommerceRules.Offer offer, String player, int count) {
        var book = ProductionOrderRules.get();
        var pill = book.pills().get(offer.item());
        if (pill == null) return;
        String key = player + "/" + offer.item();
        long day = ProductionOrders.day(ctx);
        var old = ctx.state.commerce.pillPurchases.get(key);
        var active = new ArrayList<Long>();
        if (old != null) old.expiries().stream().filter(until -> until > day).forEach(active::add);
        for (int i = 0; i < count; i++) active.add(day + book.terms(pill).retailDays());
        ctx.state.commerce.pillPurchases.put(key, new ProductionOrders.Purchase(active));
    }
    public static boolean hostile(SimContext ctx,int person,String player) {
        var p=ctx.state.persons.get(person);
        var personal=ctx.state.combat.grievances.get(person);
        var sect=p==null?null:ctx.state.combat.sectGrievances.get(p.sectId);
        String actor="player:"+player;
        return personal!=null&&personal.containsKey(actor)||sect!=null&&sect.containsKey(actor);
    }
    private static boolean available(SimContext ctx,String site,String place) {
        return "available".equals(ctx.state.life.availability.get(LifeState.placeKey(site,place)));
    }
}
