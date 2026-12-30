package com.example.yuanxian.sim.runtime.commerce;

import com.example.yuanxian.combat.foundation.HealingRuntime;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.entity.npc.NpcCombatRuntime;
import com.example.yuanxian.npc.NpcProfessionText;
import com.example.yuanxian.portrait.PortraitAssign;
import com.example.yuanxian.sim.WorldSim;
import com.example.yuanxian.sim.commerce.CommerceRules;
import com.example.yuanxian.sim.life.LifeResidentView;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.sim.runtime.WorldSimSavedData;
import com.example.yuanxian.sim.runtime.avatar.WorldSimAvatars;
import com.example.yuanxian.sim.runtime.life.NpcLifeSites;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;

/** Real-body authorization, independent of the client opening a screen or knowing a person ID. */
public final class NpcCommerce {
    private static final ResourceLocation INN_REST_HEAL = ResourceLocation.fromNamespaceAndPath("yuanxian", "commerce/inn_rest");

    private NpcCommerce() { }
    public static boolean open(ServerPlayer player,NpcEntity npc) {
        if(player.isShiftKeyDown())return false; // Preserve the existing conversation/sect interface.
        return openDialogue(player, npc);
    }
    /** Explicit selection in the shared dialogue, independent of held sneak input. */
    public static boolean openDialogue(ServerPlayer player,NpcEntity npc) {
        WorldSim sim=WorldSimRuntime.sim().orElse(null);
        LifeResidentView life=sim==null?null:sim.life(npc.ledgerPersonId()).orElse(null);
        if(life==null||!CommerceRules.ROLES.contains(life.role())||sim.commerce(life.siteId()).isEmpty())return false;
        if(!valid(player,npc,sim)) {
            player.displayClientMessage(Component.translatable("message.yuanxian.commerce.off_duty"),true);return true;
        }
        String region = sim.lifeSite(life.siteId()).orElseThrow().regionId();
        var rules = sim.commerceRules();
        var catalogue = rules.offers(life.role()).stream().filter(o -> o.availableIn(region)).toList();
        if(catalogue.isEmpty())return false;
        // Fail explicitly before opening a menu or mutating an inventory on invalid pack items.
        try {
            CommerceInventory.item(rules.currency());
            catalogue.forEach(o->{if(!o.kind().equals("rest"))CommerceInventory.item(o.item());});
        } catch (IllegalArgumentException invalidPack) {
            org.slf4j.LoggerFactory.getLogger(NpcCommerce.class).warn("NPC commerce item definition unavailable", invalidPack);
            player.displayClientMessage(Component.translatable("screen.yuanxian.commerce.status.unavailable"),true);
            return true;
        }
        sim.registerPlayerActor(player.getUUID().toString(),player.getGameProfile().getName());
        var offers = catalogue.stream().map(offer -> {
            if (!offer.kind().equals("rest")) return offer;
            var quote = sim.quoteCommerce(life.personId(), WorldSimAvatars.lifeEpoch(npc), offer.id(), player.getUUID().toString());
            return offer.withPrice(quote.price());
        }).toList();
        sim.refreshProductionOrders();
        var orders = sim.productionOrders(life.siteId(), life.role());
        var supply = com.example.yuanxian.sim.commerce.SupplyRules.get()
                .townOffers(region, life.role(), sim.townSupplyTier(player.getUUID().toString()));
        sim.rememberConversation(life.personId(),player.getUUID().toString());
        pause(player,npc,sim);dirty(player);
        long token=UUID.randomUUID().getLeastSignificantBits();
        var person=sim.person(life.personId()).orElseThrow();
        var merchant=new Merchant(person.name(),NpcProfessionText.role(life.role()),
                PortraitAssign.of(person,sim.day(),WorldSimRuntime.daysPerYear()));
        player.openMenu(new SimpleMenuProvider((id,inventory,viewer)->new CommerceMenu(id,inventory,npc,token,rules.currency(),rules.stockLimit(),offers,orders,supply),Component.translatable("screen.yuanxian.commerce.title",person.name())),
                buf -> {
                    CommerceMenu.writeOpening(buf, token, rules.currency(), rules.stockLimit(), offers);
                    CommerceMenu.writeOrders(buf, orders);
                    CommerceMenu.writeSupply(buf, supply);
                    merchant.write(buf);
                });
        return true;
    }
    public static boolean valid(ServerPlayer player,NpcEntity npc,WorldSim sim) {
        if(sim==null||!sim.commerceDaytime()||npc==null||player.isRemoved()||!player.isAlive()||player.isSpectator()
                ||npc.isRemoved()||!npc.isAlive()||!npc.isLedgerAvatar()||npc.combatEngaged()
                ||player.level()!=npc.level()||player.serverLevel().getEntity(npc.getUUID())!=npc
                ||!NpcCombatRuntime.managed(npc)||!NpcCombatRuntime.canTick(npc))return false;
        var life=sim.life(npc.ledgerPersonId()).orElse(null);var rules=sim.commerceRules();
        if(life==null||!life.embodied()||life.epoch()!=WorldSimAvatars.lifeEpoch(npc)
                ||!CommerceRules.ROLES.contains(life.role())||!life.activity().equals("work")
                ||!life.phase().equals("working")||!life.targetId().equals(life.workId())
                ||player.distanceToSqr(npc)>(double)rules.interactionRange()*rules.interactionRange()
                ||!player.hasLineOfSight(npc))return false;
        var site=sim.lifeSite(life.siteId()).orElse(null);
        if(site==null||!site.dimension().equals(player.level().dimension().location().toString()))return false;
        var work=site.place(life.workId()).orElse(null);
        if(work==null||NpcLifeSites.availability(player.serverLevel(),work)!=NpcLifeSites.Availability.AVAILABLE)return false;
        return npc.distanceToSqr(work.x()+.5,work.y(),work.z()+.5)<=(double)rules.stationRange()*rules.stationRange();
    }
    public static String restRefusal(ServerPlayer player,NpcEntity npc,WorldSim sim) {
        if(player.hurtTime>0||player.isOnFire()||player.getLastHurtByMob()!=null
                &&player.tickCount-player.getLastHurtByMobTimestamp()<sim.commerceRules().restSafeTicks())return "unavailable";
        var life=sim.life(npc.ledgerPersonId()).orElseThrow();var site=sim.lifeSite(life.siteId()).orElseThrow();
        boolean bed=site.places().stream().filter(p->p.kind().equals("rest")&&p.block().endsWith("_bed"))
                .anyMatch(p->NpcLifeSites.availability(player.serverLevel(),p)==NpcLifeSites.Availability.AVAILABLE
                        &&sim.lifeResidents().stream().noneMatch(r->r.siteId().equals(site.id())&&r.homeId().equals(p.id())));
        if(!bed)return "no_room";
        var profile=CultivationService.getProfile(player);var rules=sim.commerceRules();
        boolean health=rules.restHealthFraction()>0&&player.getHealth()<player.getMaxHealth();
        boolean qi=rules.restQiFraction()>0&&profile.awakened()&&profile.currentSpiritualPower()<CultivationService.spiritualPowerCap(player);
        return health||qi?"ok":"no_recovery";
    }
    public static void restore(ServerPlayer player,WorldSim sim) {
        var rules=sim.commerceRules();
        HealingRuntime.heal(player, (float) (player.getMaxHealth() * rules.restHealthFraction()), INN_REST_HEAL);
        if(CultivationService.getProfile(player).awakened())
            CultivationService.recoverSpiritualPower(player,(long)(CultivationService.spiritualPowerCap(player)*rules.restQiFraction()));
    }
    public static void pause(ServerPlayer player,NpcEntity npc,WorldSim sim) {
        sim.pauseLife(npc.ledgerPersonId(),sim.lifeRules().conversationPauseTicks());
        npc.getNavigation().stop();npc.getLookControl().setLookAt(player,30,30);
    }
    public static void dirty(ServerPlayer player){WorldSimSavedData.get(player.getServer().overworld()).setDirty();}
}
