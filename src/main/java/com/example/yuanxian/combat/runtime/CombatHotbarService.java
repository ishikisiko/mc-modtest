package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.*;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.network.CombatHotbarPayload;
import com.example.yuanxian.combat.network.CombatHotbarPayload.Slot;
import com.example.yuanxian.combat.session.*;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.fate.WindStepRuntime;
import com.example.yuanxian.cultivation.fate.ability.FateAbilityDefinition;
import com.example.yuanxian.cultivation.fate.ability.FateAbilityRuntime;
import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.cultivation.meditation.MeditationManager;
import com.example.yuanxian.cultivation.observation.ObservationRules;
import com.example.yuanxian.cultivation.observation.ObservationRuntime;
import com.example.yuanxian.forging.ForgedEquipment;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;
import static com.example.yuanxian.combat.network.CombatHotbarPayload.*;

/** Reuses actual server selectors/timers; no second combat executor or client-side cooldown guess. */
public final class CombatHotbarService {
    private static final Map<UUID,CombatHotbarPayload> LAST=new HashMap<>();
    private CombatHotbarService(){}
    public static void tick(MinecraftServer server) {
        if(server.getTickCount()%4!=0)return;
        for(var p:server.getPlayerList().getPlayers()) {
            // H is available in both combat modes, and a late level must receive its loadout.
            if(server.getTickCount()%20==0)SkillBindingService.sync(p);
            if(CombatService.getMode(p)!=CombatMode.CULTIVATION){forget(p.getUUID());continue;}
            var next=snapshot(p);
            if(!next.equals(LAST.put(p.getUUID(),next)) || server.getTickCount()%20==0)PacketDistributor.sendToPlayer(p,next);
        }
    }
    public static CombatHotbarPayload snapshot(ServerPlayer p) {
        List<Slot> slots=new ArrayList<>(Collections.nCopies(SLOT_COUNT,locked(Optional.empty())));
        for(int i=0;i<SkillBindings.SIZE;i++)slots.set(SkillBindings.hudIndex(i),readout(p,SkillBindingService.resolve(p,i)));
        slots.set(2,readout(p,CombatSkillActions.choice(p).map(c->c.technique())));
        slots.set(3,readout(p,CombatDodgeService.currentChoice(p).map(c->c.id())));
        slots.set(GUARD_SLOT,readout(p,CombatGuardService.currentChoice(p).map(CombatGuardService.Choice::id)));
        return new CombatHotbarPayload(p.getId(),p.level().dimension().location(),
                BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()),slots);
    }
    private static Slot readout(ServerPlayer p,Optional<ResourceLocation> technique) {
        if(technique.isEmpty())return locked(technique);
        var id=technique.get();if(!SkillBindingService.available(p,id))return locked(technique);
        long power=CultivationService.getProfile(p).currentSpiritualPower();
        boolean blocked=!p.isAlive() || p.isSpectator() || p.isSleeping() || p.isPassenger() || p.isUsingItem()
                || p.containerMenu!=p.inventoryMenu || MeditationManager.status(p).state().active();
        boolean busy=blocked || CombatSessionManager.hudBusy(p) || CombatDodgeService.isDodging(p);
        switch(SkillBindingService.kind(p,id)) {
            case UTILITY -> {
                int remaining=ObservationRuntime.cooldownRemaining(p);
                return slot(technique,state(true,remaining,ObservationRuntime.blocked(p)),true,
                        remaining,ObservationRules.bundled().cooldownTicks(),0);
            }
            case FATE -> {
                var definition=FateAbilityDefinition.find(id).orElseThrow();
                int remaining=FateAbilityRuntime.cooldownRemaining(p,id);
                boolean ready = com.example.yuanxian.cultivation.fate.MartialRuntime.equipmentReady(p, id);
                return slot(technique,state(true,remaining,!ready || FateAbilityRuntime.blocked(p)),
                        power>=FateAbilityRuntime.cost(p,id),remaining,definition.cooldownTicks(),0);
            }
            case ARMOR_SET -> {
                var definition = com.example.yuanxian.equipment.immortal.ArmorSetRules.skill(id).orElseThrow();
                int remaining = com.example.yuanxian.equipment.immortal.ArmorSetAbilities.displayCooldown(p, definition);
                return slot(technique, state(true, remaining,
                        com.example.yuanxian.equipment.immortal.ArmorSetAbilities.blocked(p)),
                        power >= com.example.yuanxian.equipment.immortal.ArmorSetAbilities.cost(p, definition),
                        remaining, definition.ticks("cooldown"), 0);
            }
            case ART -> {
                var a=ArtDefinition.find(id).orElseThrow();int remaining=CombatArtActions.cooldownRemaining(p,a);
                return slot(technique,state(CombatArtActions.authorized(p,a),remaining,
                                busy || AirMovement.castingBlocked(p) || !CombatArtActions.footingAllows(p,a)),
                        power>=CombatArtActions.cost(p,a),remaining,a.cooldownTicks(),0);
            }
            case WAVE -> {
                var choice=CombatSkillActions.choice(p,id);if(choice.isEmpty())return locked(technique);
                var view=CombatSkillActions.presentation(p,choice.get());
                int state = view.charge() >= 0 ? CHARGING : view.remaining() > 0 ? RECOVERING
                        : busy || AirMovement.castingBlocked(p) ? BLOCKED : READY;
                return slot(technique,state,power>=com.example.yuanxian.equipment.traits.InnateGearCombat.artCost(p,view.cost()),
                        view.remaining(),view.total(),Math.max(0,view.charge()));
            }
            case MOVEMENT -> {
                var choice=CombatDodgeService.currentChoice(p,id);if(choice.isEmpty())return locked(technique);
                var move=com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth.of(p,id).dodge(choice.get().movement());
                boolean sky = AirMovement.usesReserve(p);
                boolean ground = !sky && WindStepRuntime.grounded(p);
                int remaining=bounded(CombatDodgeService.cooldownRemaining(p));
                boolean rescue=CombatDodgeService.rescueReady(p,id) && (remaining>0 || CombatReactionService.isStunned(p));
                if (rescue || !ground && !sky && WindStepRuntime.airChargeAvailable(p)) remaining=0;
                boolean unavailable=blocked || ControlService.isRooted(p) || CombatDodgeService.isDodging(p)
                        || AirMovement.busy(p) || sky && !AirMovement.canDash(p)
                        || !rescue && CombatReactionService.isStunned(p)
                        || !ground && !sky && com.example.yuanxian.cultivation.fate.FateService.state(p).windStep().airSpent();
                int cost=(ground ? 0 : move.qiCost()) + (rescue ? DefenseRules.get().specials().get(id.getPath()).cost() : 0);
                return slot(technique,state(true,remaining,unavailable),power>=cost,
                        remaining,move.cooldownTicks(),specialProgress(p,id));
            }
            case GUARD -> {
                var choice = CombatGuardService.currentChoice(p).orElse(null);
                if (choice == null || !choice.usable(p)) return locked(technique);
                boolean body = choice.named("buhuai_shen");
                int remaining = body && !CombatGuardService.held(p) ? DefenseRules.remaining(p,id) : 0;
                var effect = DefenseRules.get().specials().get(id.getPath());
                int cost = body ? CombatGuardService.held(p) ? 0 : effect.cost() : 1;
                return slot(technique,state(true,remaining,blocked || AirMovement.busy(p) || CombatReactionService.isStunned(p)),
                        power >= cost,remaining,body ? effect.cooldown() : 0,specialProgress(p,id));
            }
            default -> {return locked(technique);}
        }
    }
    private static int specialProgress(ServerPlayer actor, ResourceLocation id) {
        var effect = DefenseRules.get().specials().get(id.getPath());
        if (effect == null) return 0;
        return Math.clamp(100 - DefenseRules.remaining(actor, id) * 100 / effect.cooldown(), 0, 100);
    }

    static int state(boolean learned,int remaining,boolean blocked) {
        return !learned?LOCKED:remaining>0?COOLDOWN:blocked?BLOCKED:READY;
    }
    private static Slot locked(Optional<ResourceLocation> id){return slot(id,LOCKED,false,0,0,0);}
    private static int bounded(long ticks){return (int)Math.clamp(ticks,0,MAX_TICKS);}
    private static Slot slot(Optional<ResourceLocation> id,int state,boolean power,int remaining,int total,int charge){
        int r=bounded(remaining);return new Slot(id,state,power,r,Math.max(r,bounded(total)),charge);
    }
    public static void forget(UUID id){LAST.remove(id);}
    public static void clear(){LAST.clear();}
}
