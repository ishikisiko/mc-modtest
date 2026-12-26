package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.*;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.definition.BasicCombat;
import com.example.yuanxian.combat.network.*;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.fate.FateService;
import com.example.yuanxian.cultivation.fate.ability.FateAbilityRuntime;
import com.example.yuanxian.cultivation.observation.ObservationRules;
import com.example.yuanxian.cultivation.observation.ObservationRuntime;
import com.example.yuanxian.equipment.immortal.ArmorSetAbilities;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

/** Saved loadout edits and casts are both resolved against current server-owned learning. */
public final class SkillBindingService {
    private static final Map<UUID,Long> LAST_EDIT=new HashMap<>();
    private SkillBindingService(){}
    public static SkillBindingRules.Kind kind(ServerPlayer p,ResourceLocation id) {
        return SkillBindingRules.kind(id,ModCultivationRegistries.technique(p.registryAccess(),id).orElse(null));
    }
    public static boolean learned(ServerPlayer p,ResourceLocation id){return CultivationService.getProfile(p).learnedTechniques().containsKey(id);}
    public static boolean available(ServerPlayer p,ResourceLocation id) {
        return switch(kind(p,id)) {
            case FATE -> FateAbilityRuntime.available(p,id);
            case UTILITY -> ObservationRuntime.available(p);
            case ARMOR_SET -> ArmorSetAbilities.available(p,id);
            default -> learned(p,id);
        };
    }
    public static void edit(ServerPlayer p,SkillBindingPayload request) {
        long now=p.serverLevel().getServer().overworld().getGameTime();Long last=LAST_EDIT.get(p.getUUID());
        if(last!=null && now-last<2)return;
        LAST_EDIT.put(p.getUUID(),now);
        var id=request.technique();var old=CombatService.getPreference(p);
        if(!p.isAlive() || p.isSpectator()) {sync(p);return;}
        if (request.slot() == SkillBindingPayload.BASIC_FORM) {
            if (!CombatSessionManager.hudBusy(p) && BasicCombat.choices(CultivationService.getProfile(p)).contains(id)) {
                p.setData(CombatAttachments.PREFERENCE.get(), new CombatPreference(old.combatMode(),
                        old.skillBindings(), old.handArt(), old.dodge(), old.guard(), id));
                CombatSessionManager.resetBasicCombo(p);
            }
            sync(p);
            return;
        }
        var kind = kind(p,id);
        if(!id.equals(SkillBindings.AUTO) && !id.equals(SkillBindings.EMPTY)
                && kind != SkillBindingRules.Kind.ARMOR_SET && !SkillBindingRules.assignable(id,CultivationService.getProfile(p).learnedTechniques().keySet(),
                        ModCultivationRegistries.technique(p.registryAccess(),id).orElse(null),FateService.state(p),
                        FateService.definitions(p.registryAccess()),ObservationRules.profileRealm(CultivationService.getProfile(p)).orElse(null))){sync(p);return;}
        if ((kind == SkillBindingRules.Kind.FATE || kind == SkillBindingRules.Kind.ARMOR_SET)
                && !available(p,id)) { sync(p); return; }
        boolean hand = request.slot() == SkillBindingPayload.HAND;
        boolean dodge = request.slot() == SkillBindingPayload.DODGE;
        boolean guard = request.slot() == SkillBindingPayload.GUARD;
        if (!id.equals(SkillBindings.AUTO) && !id.equals(SkillBindings.EMPTY)
                && (dodge != (kind == SkillBindingRules.Kind.MOVEMENT) || guard != (kind == SkillBindingRules.Kind.GUARD))) {
            sync(p);
            return;
        }
        if ((dodge || guard) && (CombatDodgeService.isDodging(p) || CombatGuardService.held(p))) {
            sync(p);
            return;
        }
        var next = hand || dodge || guard ? old.skillBindings() : request.slot() == SkillBindings.SIZE
                ? SkillBindings.defaults() : old.skillBindings().with(request.slot(),id);
        p.setData(CombatAttachments.PREFERENCE.get(),new CombatPreference(old.combatMode(), next,
                hand ? id : old.handArt(), dodge ? id : old.dodge(), guard ? id : old.guard(), old.basicForm()));
        CombatHotbarService.forget(p.getUUID());sync(p);
    }
    public static Optional<ResourceLocation> resolve(ServerPlayer p,int slot) {
        if(slot<0 || slot>=SkillBindings.SIZE)return Optional.empty();
        var id=CombatService.getPreference(p).skillBindings().slots().get(slot);
        if(id.equals(SkillBindings.EMPTY))return Optional.empty();
        if(id.equals(SkillBindings.AUTO))return CombatStyles.bundled().weapon(p.getMainHandItem()).flatMap(w->w.family())
                .flatMap(f->ArtDefinition.forSlot(f,slot)).map(ArtDefinition::id);
        return Optional.of(id);
    }
    public static boolean cast(ServerPlayer p,BoundSkillIntentPayload intent) {
        var selected=resolve(p,intent.slot());if(selected.isEmpty() || !available(p,selected.get()))return false;
        var id=selected.get();
        return switch(kind(p,id)) {
            case ART -> ArtDefinition.find(id).filter(a->a.elementType().isPresent() || a.family().equals("legacy") || CombatStyles.bundled().weapon(p.getMainHandItem()).flatMap(w->w.family())
                    .equals(Optional.of(a.family()))).map(a->CombatSessionManager.handleArtIntent(p,a.id())).orElse(false);
            case WAVE -> CombatSessionManager.handleChargeIntent(p,id);
            case MOVEMENT, GUARD -> false;
            case FATE -> FateAbilityRuntime.cast(p,id);
            case UTILITY -> ObservationRuntime.cast(p);
            case ARMOR_SET -> ArmorSetAbilities.cast(p,id);
            default -> false;
        };
    }
    public static void sync(ServerPlayer p) {
        var preference = CombatService.getPreference(p);
        PacketDistributor.sendToPlayer(p, new SkillBindingsSnapshotPayload(p.getId(), p.level().dimension().location(),
                preference.skillBindings(), preference.handArt(), preference.dodge(), preference.guard(), preference.basicForm()));
    }
    public static void forget(UUID id){LAST_EDIT.remove(id);}
    public static void clear(){LAST_EDIT.clear();}
}
