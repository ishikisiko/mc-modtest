package com.example.yuanxian.client.combat;

import com.example.yuanxian.combat.*;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.network.*;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

/** Physical keys are client options. The saved skill choices come only from the server. */
public final class ClientSkillBindings {
    private static SkillBindingsSnapshotPayload snapshot;
    private static SkillBindingsSnapshotPayload pending;
    private static long requestedAt;
    private static int waveKey=-1;
    private static String feedback="";
    private ClientSkillBindings(){}
    private static boolean seventhPressed;
    private static boolean primaryPressed;

    static void install() {
        SkillBindingsReceiver.install(ClientSkillBindings::receive);
        NeoForge.EVENT_BUS.addListener((InputEvent.Key event) ->
                press(InputConstants.getKey(event.getKey(), event.getScanCode()), event.getAction()));
        NeoForge.EVENT_BUS.addListener((InputEvent.MouseButton.Post event) ->
                press(InputConstants.Type.MOUSE.getOrCreate(event.getButton()), event.getAction()));
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Opening event) -> seventhPressed = false);
    }

    private static boolean inGame(Minecraft mc) {
        return mc.player != null && mc.level != null && mc.player.isAlive() && !mc.player.isSpectator()
                && mc.screen == null && mc.getOverlay() == null && mc.player.containerMenu == mc.player.inventoryMenu
                && !mc.isPaused() && mc.isWindowActive();
    }

    /** 背包里的 R 留给配方查询。关界面后仍按住按键产生的重复事件不算新按下。 */
    private static void press(InputConstants.Key key, int action) {
        if (action == InputConstants.PRESS && key.equals(ClientCombatKeyMappings.ART_PRIMARY.getKey())) {
            primaryPressed = inGame(Minecraft.getInstance());
        }
        if (action == InputConstants.PRESS && key.equals(ClientCombatKeyMappings.SKILL_SEVENTH.getKey())) {
            seventhPressed = inGame(Minecraft.getInstance());
        }
    }
    private static void receive(SkillBindingsSnapshotPayload value) {
        var mc=Minecraft.getInstance();
        if(mc.player==null || mc.level==null || value.entityId()!=mc.player.getId()
                || !value.dimension().equals(mc.level.dimension().location()))return;
        snapshot=value;
        if(value.equals(pending)){pending=null;feedback="";}
    }
    public static SkillBindings current() {
        var mc=Minecraft.getInstance();
        return snapshot!=null && mc.player!=null && mc.level!=null && snapshot.entityId()==mc.player.getId()
                && snapshot.dimension().equals(mc.level.dimension().location())?snapshot.bindings():null;
    }
    public static boolean pending(){
        if(pending!=null && System.currentTimeMillis()-requestedAt>2500){pending=null;feedback="未能保存，请重试";}
        return pending!=null;
    }
    public static String feedback(){return pending()?"保存中…":feedback;}
    public static ResourceLocation basicForm() { return current() == null ? SkillBindings.AUTO : snapshot.basicForm(); }
    public static ResourceLocation handArt() { return current() == null ? SkillBindings.EMPTY : snapshot.handArt(); }
    public static ResourceLocation defense(boolean guard) {
        return current() == null ? SkillBindings.EMPTY : guard ? snapshot.guard() : snapshot.dodge();
    }
    public static ResourceLocation equippedDefense(boolean guard) {
        var selected = defense(guard);
        if (!selected.equals(SkillBindings.AUTO)) return selected;
        var hotbar = ClientCombatHotbar.latest();
        if (hotbar == null || snapshot == null || hotbar.entityId() != snapshot.entityId()
                || !hotbar.dimension().equals(snapshot.dimension())) return SkillBindings.AUTO;
        return hotbar.slots().get(guard ? CombatHotbarPayload.GUARD_SLOT : 3).technique().orElse(SkillBindings.AUTO);
    }
    public static void assign(int slot,ResourceLocation id) {
        var old=current();if(old==null || pending())return;
        boolean hand = slot == SkillBindingPayload.HAND;
        var bindings = slot > SkillBindings.SIZE ? old : slot == SkillBindings.SIZE ? SkillBindings.defaults() : old.with(slot,id);
        pending = new SkillBindingsSnapshotPayload(snapshot.entityId(), snapshot.dimension(), bindings,
                hand ? id : snapshot.handArt(), slot == SkillBindingPayload.DODGE ? id : snapshot.dodge(),
                slot == SkillBindingPayload.GUARD ? id : snapshot.guard(),
                slot == SkillBindingPayload.BASIC_FORM ? id : snapshot.basicForm());
        requestedAt=System.currentTimeMillis();feedback="";
        PacketDistributor.sendToServer(new SkillBindingPayload(slot,id));
    }
    public static SkillBindingRules.Kind kind(ResourceLocation id) {
        var mc=Minecraft.getInstance();
        return mc.level==null?SkillBindingRules.Kind.NONE:SkillBindingRules.kind(id,
                ModCultivationRegistries.technique(mc.level.registryAccess(),id).orElse(null));
    }
    public static Optional<ResourceLocation> resolve(int slot) {
        var config=current();var mc=Minecraft.getInstance();if(config==null || mc.player==null)return Optional.empty();
        var id=config.slots().get(slot);
        if(id.equals(SkillBindings.EMPTY))return Optional.empty();
        if(id.equals(SkillBindings.AUTO))return CombatStyles.bundled().weapon(mc.player.getMainHandItem()).flatMap(w->w.family())
                .flatMap(f->ArtDefinition.forSlot(f,slot)).map(ArtDefinition::id);
        return Optional.of(id);
    }
    /** Show all conflicts; existing vanilla/mod overlaps stay advisory like the Controls screen. */
    public static List<String> conflicts(int slot) {
        var mc=Minecraft.getInstance();var key=ClientCombatKeyMappings.SKILL_KEYS.get(slot);
        if(key.isUnbound())return List.of();
        return Arrays.stream(mc.options.keyMappings).filter(other->other!=key && !other.isUnbound() && key.same(other))
                .map(k->net.minecraft.network.chat.Component.translatable(k.getName()).getString()).distinct().toList();
    }
    private static boolean duplicateSkillKey(int slot) {
        var key=ClientCombatKeyMappings.SKILL_KEYS.get(slot);
        return ClientCombatKeyMappings.SKILL_KEYS.stream().anyMatch(other->other!=key && !other.isUnbound() && key.same(other));
    }
    static boolean chargingByKey(){return waveKey>=0;}
    static void tick() {
        var mc=Minecraft.getInstance();
        boolean cultivationInput = inGame(mc) && ClientCombatState.mode() == CombatMode.CULTIVATION;
        boolean allowSeventh = seventhPressed;
        boolean allowTrial = primaryPressed && inGame(mc);
        primaryPressed = false;
        seventhPressed = false;
        int heldWave = waveKey;
        if(waveKey>=0) {
            if(!cultivationInput) {PacketDistributor.sendToServer(CombatCancelChargeIntentPayload.INSTANCE);waveKey=-1;}
            else if(!ClientCombatKeyMappings.SKILL_KEYS.get(waveKey).isDown()) {
                PacketDistributor.sendToServer(CombatReleaseIntentPayload.INSTANCE);waveKey=-1;
            }
        }
        for(int slot=0;slot<SkillBindings.SIZE;slot++) {
            var key=ClientCombatKeyMappings.SKILL_KEYS.get(slot);
            while(key.consumeClick()) {
                if (slot == 0 && ClientMentorTrial.consumePrimary(allowTrial)) continue;
                if (key == ClientCombatKeyMappings.SKILL_SEVENTH) {
                    if (!allowSeventh) continue;
                    allowSeventh = false;
                }
                // 松键这一刻仍可能积着长按产生的重复按键，不能用它再开一次蓄力。
                if (slot == heldWave) continue;
                if(!cultivationInput || waveKey>=0 || ClientSwordQi.chargingLocal() || !ClientAdvancedArts.canStartBoundSkill()
                        || duplicateSkillKey(slot))continue;
                var selected=resolve(slot);if(selected.isEmpty())continue;
                var kind=kind(selected.get());if(kind==SkillBindingRules.Kind.NONE)continue;
                ClientAirMovement.beforeAttack(mc.player);
                PacketDistributor.sendToServer(new BoundSkillIntentPayload(slot, ClientAirMovement.direction(mc.player)));
                if(kind==SkillBindingRules.Kind.WAVE)waveKey=slot;
                if(kind==SkillBindingRules.Kind.ART)ClientAdvancedArts.boundSkillPending();
            }
        }
    }
    static void clear(){primaryPressed=false;seventhPressed=false;snapshot=null;pending=null;waveKey=-1;feedback="";}
}
