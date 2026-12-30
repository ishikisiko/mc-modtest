package com.example.yuanxian.client.combat;

import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.combat.CombatMode;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.art.ArtMath;
import com.example.yuanxian.combat.art.MentorshipSwordArt;
import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.definition.WeaponDefinition;
import com.example.yuanxian.combat.elemental.ElementalCombos;
import com.example.yuanxian.combat.network.*;
import com.example.yuanxian.network.ImplementMotionPayload;
import com.example.yuanxian.stats.DamageType;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;
import java.util.*;

/** Presentation only. Accepted server cues create meshes; local key presses create no hits or motion. */
public final class ClientAdvancedArts {
    private record Stamp(net.minecraft.world.entity.Entity entity,long revision,long tick,int kind,ArtDefinition art,AttackMoveDefinition move) {}
    private record Glow(int entity,ArtDefinition art,Vec3 origin,float yaw,float pitch,double born,double lifetime,boolean ward,boolean spirit,
                        List<ArtRibbonShape.Quad> mesh) {}
    private static final Map<Integer,Stamp> STAMPS=new HashMap<>();
    private static final List<Glow> GLOWS=new ArrayList<>();
    private record SwordFrame(CombatArtStatePayload cue, ArtDefinition art, MentorshipSwordArt spec,
                              double radius, long received, boolean spirit) {}
    private static final List<SwordFrame> SWORDS = new ArrayList<>();
    private static ClientLevel world;
    private static long activeUntil=Long.MIN_VALUE,pendingUntil=Long.MIN_VALUE,localRevision;
    private static long handBufferAt=Long.MAX_VALUE;
    private static long particleTick=Long.MIN_VALUE;
    private static int particleBudget;
    private ClientAdvancedArts() {}
    static void install(IEventBus bus) {
        ClientMartialFates.install();
        ClientSwordSpirit.install();
        CombatArtReceiver.install(payload -> receive(payload, false));
        ImplementMotionPayload.installReceiver(payload -> { ensureWorld(); ClientImplementMotion.receive(payload); });
        CombatHotbarReceiver.install(payload -> { ensureWorld();ClientCombatHotbar.receive(payload); });
        bus.addListener(ClientAdvancedArts::registerHud);
        NeoForge.EVENT_BUS.addListener(ClientAdvancedArts::tick);
        NeoForge.EVENT_BUS.addListener(ClientAdvancedArts::renderWorld);
        NeoForge.EVENT_BUS.addListener(ClientRealmArtFx::render);
        NeoForge.EVENT_BUS.addListener(ClientAdvancedArts::logout);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,false,RenderLivingEvent.Pre.class,
                ClientAdvancedArts::hideTravelingBody);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,false,RenderHandEvent.class,
                event -> { if (flowing(Minecraft.getInstance().player)) event.setCanceled(true); });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,false,InputEvent.InteractionKeyMappingTriggered.class,
                ClientAdvancedArts::suppressConflictingInput);
    }
    private static void registerHud(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR,ResourceLocation.parse("yuanxian:advanced_arts"),ClientAdvancedArts::hud);
        event.registerAboveAll(ResourceLocation.parse("yuanxian:quick_wheel"), QuickUseHud::wheel);
    }
    private static void ensureWorld() {
        ClientLevel current=Minecraft.getInstance().level;
        if(current!=world) {
            SWORDS.clear();
            ClientCombatHotbar.clear();
            world=current;GLOWS.clear();STAMPS.clear();ClientRealmArtFx.clear();ClientImplementMotion.clear();activeUntil=Long.MIN_VALUE;pendingUntil=Long.MIN_VALUE;
        }
    }
    private static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        SWORDS.clear();
        ClientCombatHotbar.clear();GLOWS.clear();STAMPS.clear();ClientRealmArtFx.clear();ClientImplementMotion.clear();world=null;
        activeUntil=pendingUntil=Long.MIN_VALUE;localRevision=0;
    }
    private static void tick(ClientTickEvent.Post event) {
        ensureWorld();
        ClientSkillBindings.tick();
        ClientRealmArtFx.tick();
        ClientImplementMotion.tick();
        ClientMartialFates.tick();
        ClientSwordSpirit.tick();
        if(world!=null) STAMPS.entrySet().removeIf(e -> world.getEntity(e.getKey())!=e.getValue().entity());
        var player=Minecraft.getInstance().player;
        if(player==null || !player.isAlive())activeUntil=pendingUntil=Long.MIN_VALUE;
    }
    static void pause() {
        if (activeUntil != Long.MIN_VALUE) activeUntil++;
        if (handBufferAt != Long.MAX_VALUE) handBufferAt++;
    }

    private static boolean busy() {
        long now=ClientCombatClock.ticks();return now<activeUntil || now<pendingUntil;
    }
    static boolean canStartBoundSkill() {return !busy();}
    static boolean handBufferOpen() {
        long now = ClientCombatClock.ticks();
        return now >= handBufferAt && now < activeUntil;
    }
    static void boundSkillPending() {pendingUntil=ArtMath.deadline(ClientCombatClock.ticks(),8);}
    private static void suppressConflictingInput(InputEvent.InteractionKeyMappingTriggered event) {
        if(busy() && (event.isAttack() && !handBufferOpen() || event.isUseItem())) {
            event.setCanceled(true);event.setSwingHand(false);
        }
    }
    /** The preceding art START marks the generic animation action as external, never a basic combo. */
    static Optional<com.example.yuanxian.combat.definition.AttackMoveDefinition> startedMove(int entityId,long revision) {
        Stamp stamp=STAMPS.get(entityId);
        if(stamp==null || stamp.revision()!=revision || stamp.kind()==CombatArtStatePayload.STOP
                || world==null || world.getEntity(entityId)!=stamp.entity()) return Optional.empty();
        return Optional.of(stamp.move());
    }
    static boolean elementalAction(int entityId,long revision) {
        var stamp=STAMPS.get(entityId);return stamp!=null && stamp.revision()==revision && stamp.art().elementType().isPresent();
    }
    private static void hideTravelingBody(RenderLivingEvent.Pre<?,?> event) {
        if (flowing(event.getEntity())) event.setCanceled(true);
    }
    /** The authoritative arrival or interruption restores the model. An expired cue never hides it. */
    private static boolean flowing(net.minecraft.world.entity.Entity entity) {
        if (entity == null) return false;
        var stamp = STAMPS.get(entity.getId());
        if (stamp == null || stamp.entity()!=entity || stamp.kind()!=CombatArtStatePayload.WARD) return false;
        var spell = stamp.art().elemental().orElse(null);
        return spell != null && spell.role().equals("escape")
                && (spell.element()==DamageType.EARTH || spell.element()==DamageType.WATER)
                && ClientCombatClock.elapsedSinceServer(stamp.tick()) < spell.pulses();
    }
    static void receive(CombatArtStatePayload p, boolean spirit) {
        ensureWorld();Minecraft mc=Minecraft.getInstance();
        if(mc.player==null || mc.level==null) return;
        var art=ArtDefinition.find(p.artId()).orElse(null);
        if(art==null) return;
        boolean self=!spirit && p.entityId()==mc.player.getId();
        long now=ClientCombatClock.ticks();
        if(p.kind()==CombatArtStatePayload.COOLDOWN) {
            return;
        }
        var caster=mc.level.getEntity(p.entityId());if(caster==null)return;
        var timeline = art.realmTimeline();
        if (p.kind() == CombatArtStatePayload.PHASE_FRAME && timeline.isEmpty()) {
            MentorshipSwordArt.find(art.id()).ifPresent(spec -> {
                var growth = new com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth(
                        p.masteryStage(), p.refinementSteps(), 10000, 10000);
                if (spec.kind() == MentorshipSwordArt.Kind.SWEEP) {
                    SwordQiWaveRenderer.sweep(p.entityId(), spirit ? Long.MAX_VALUE : p.revision(), p.origin(), Vec3.directionFromRotation(p.pitch(), p.yaw()),
                            growth.width(spec.radius()), spec.halfHeight());
                    return;
                }
                SWORDS.removeIf(frame -> frame.spirit() == spirit && frame.cue().entityId() == p.entityId() && frame.art().id().equals(p.artId()));
                SWORDS.add(new SwordFrame(p, art, spec, growth.radius(spec.radius()), now, spirit));
            });
            return;
        }
        if (p.kind() == CombatArtStatePayload.HIT || p.kind() == CombatArtStatePayload.PHASE_FRAME
                || p.kind() == CombatArtStatePayload.PART_FRAME) {
            timeline.ifPresent(spec -> {
                if (p.phase() < spec.phases().size()) ClientRealmArtFx.receive(caster, spec, p, spirit);
            });
            return;
        }
        boolean hand = art.elemental().isPresent() && p.phase() > 0;
        int phaseIndex = hand ? 0 : p.phase();
        if (phaseIndex >= art.phases().size()) return;
        ElementalCombos.Step step = null;
        if (hand) {
            if (!(caster instanceof net.minecraft.world.entity.LivingEntity living)) return;
            step = ElementalCombos.step(art.id(), living.getMainHandItem(), p.phase()).orElse(null);
            // Equipment can have changed by the time a remote stop or pulse arrives.
            if (step == null) step = ElementalCombos.step(art.id(), net.minecraft.world.item.ItemStack.EMPTY, p.phase()).orElse(null);
            if (step == null) return;
        }
        var old=spirit ? null : STAMPS.get(p.entityId());
        if(old!=null && old.entity()==caster && (p.revision()<old.revision() || (p.revision()==old.revision()
                && (p.serverTick()<old.tick() || (p.serverTick()==old.tick() && p.kind()==old.kind()))))) return;
        var growth = new com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth(p.masteryStage(), p.refinementSteps(), 10000, 10000);
        var move = art.move(phaseIndex, growth);
        if (step != null) move = step.spell().move(move);
        if (!spirit) STAMPS.put(p.entityId(),new Stamp(caster,p.revision(),p.serverTick(),p.kind(),art,move));
        var phase=growth.phase(art.phases().get(phaseIndex));
        if(self) {
            if(p.kind()==CombatArtStatePayload.START) {
                localRevision=p.revision();pendingUntil=Long.MIN_VALUE;
                activeUntil=ArtMath.deadline(now,move.totalTicks()+4);
                handBufferAt = hand ? now + move.totalTicks() - ElementalCombos.bufferTicks()
                        - ClientCombatClock.elapsedSinceServer(p.serverTick()) : Long.MAX_VALUE;
            } else if(p.kind()==CombatArtStatePayload.STOP && p.revision()>=localRevision) {
                activeUntil=pendingUntil=Long.MIN_VALUE;
                handBufferAt=Long.MAX_VALUE;
            }
        }
        if (timeline.isPresent()) {
            ClientRealmArtFx.receive(caster, timeline.orElseThrow(), p, spirit);
            return;
        }
        if(p.kind()==CombatArtStatePayload.STOP) {
            GLOWS.removeIf(g -> g.spirit()==spirit && g.entity()==p.entityId() && g.ward());return;
        }
        if(p.kind()==CombatArtStatePayload.START) {
            var soundOrigin = hand ? caster.position() : p.origin();
            if(phaseIndex==0 && soundOrigin.distanceToSqr(mc.player.position())<32*32)
                mc.level.playLocalSound(soundOrigin.x,soundOrigin.y,soundOrigin.z,SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.PLAYERS,hand?.25F:.5F,art.castPitch(),false);
            if(phaseIndex!=0 || (art.guardReduction()<=0 && art.lock().isEmpty() && art.elemental().isEmpty())) return;
        }
        if (art.usesServerParticleMarks()) return;
        if(mc.level.getEntity(p.entityId())==null || p.origin().distanceToSqr(mc.player.position())>64*64) return;
        boolean ward=p.kind()==CombatArtStatePayload.WARD || p.kind()==CombatArtStatePayload.START;
        double life=ward && art.elemental().isPresent()?com.example.yuanxian.combat.elemental.ElementalRules.integer("telegraph_interval_ticks",1,20)+1:ward && art.lock().isPresent()?art.lock().get().telegraphInterval()+1:ward?Math.max(0,phase.move(CombatStyles.bundled(),1).activeStartTick()-p.age()
                -ClientCombatClock.elapsedSinceServer(p.serverTick())):art.fxLifetimeTicks();
        if(life<=0)return;
        if(ward && (art.lock().isPresent() || art.elemental().isPresent()))GLOWS.removeIf(g->g.spirit()==spirit && g.entity()==p.entityId() && g.ward());
        // A repeated active-frame receipt refreshes the same pulse, rather than stacking opaque meshes.
        if(!ward)GLOWS.removeIf(g -> g.spirit()==spirit && g.entity()==p.entityId() && !g.ward() && g.art().id().equals(art.id()));
        if(GLOWS.size()>=64) GLOWS.removeFirst();
        var spell = step == null ? art.elemental().orElse(null) : step.spell();
        GLOWS.add(new Glow(p.entityId(),art,p.origin(),p.yaw(),p.pitch(),now,life,ward,spirit,
                spell != null ? ElementalShape.mesh(spell.grown(growth),ward,p.age(),art.particleCount()):
                art.lock().isPresent()?LockedSwordShape.mesh(art.lock().get(),ward,p.age(),growth.radius(art.lock().get().radius())):
                        ArtRibbonShape.mesh(phase.fx(),phase.reach(),phase.shape().equals("ring")?360:phase.arc(),
                        phase.height(),phase.width(),art.particleCount(),ward)));
        if(particleTick!=now) { particleTick=now;particleBudget=128; }
        int count=Math.min(particleBudget,ward?4:art.particleCount()/3);
        particleBudget-=count;
        var dust=new DustParticleOptions(new Vector3f(art.red(),art.green(),art.blue()),ward?.7F:1.0F);
        for(int i=0;i<count;i++) {
            double angle=2*Math.PI*i/Math.max(1,count),r=ward?.7:Math.min(1.2,phase.reach()/3);
            mc.level.addParticle(dust,p.origin().x+Math.sin(angle)*r,p.origin().y+phase.height(),
                    p.origin().z+Math.cos(angle)*r,0,.02,0);
        }
    }
    private static void renderWorld(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES || GLOWS.isEmpty() && SWORDS.isEmpty())return;
        ensureWorld();Minecraft mc=Minecraft.getInstance();if(mc.level==null)return;
        double now=ClientCombatClock.now(event.getPartialTick().getGameTimeDeltaPartialTick(false));
        Vec3 camera=event.getCamera().getPosition();
        var buffers=mc.renderBuffers().bufferSource();
        VertexConsumer vertices=buffers.getBuffer(CombatRenderTypes.WEAPON_TRAIL_TRANSLUCENT);
        GLOWS.removeIf(g -> now-g.born()>=g.lifetime() || mc.level.getEntity(g.entity())==null);
        for (var glow : GLOWS) draw(vertices, glow, camera, (float) Math.clamp(1 - (now - glow.born()) / glow.lifetime(), 0, 1));
        SWORDS.removeIf(frame -> now - frame.received() >= frame.spec().intervalTicks() + 1
                || mc.level.getEntity(frame.cue().entityId()) == null);
        for (var frame : SWORDS) {
            var cue = frame.cue();
            double age = cue.age() + now - frame.received();
            if (age >= frame.spec().durationTicks()) continue;
            var center = frame.spec().kind() == MentorshipSwordArt.Kind.ORBIT
                    ? mc.level.getEntity(cue.entityId()).getPosition(event.getPartialTick().getGameTimeDeltaPartialTick(false))
                    : cue.origin();
            var mesh = MentorshipSwordShape.mesh(frame.spec(), frame.radius(), age);
            draw(vertices, new Glow(cue.entityId(), frame.art(), center, cue.yaw(), 0, frame.received(),
                    frame.spec().intervalTicks(), false, frame.spirit(), mesh), camera, .8f);
        }
        buffers.endBatch(CombatRenderTypes.WEAPON_TRAIL_TRANSLUCENT);
    }
    private static void draw(VertexConsumer vertices, Glow glow, Vec3 camera, float alpha) {
        Vec3 origin = glow.origin().subtract(camera);
        for (var q : glow.mesh()) {
            vertex(vertices,q.a(),origin,glow,alpha*.75F,false);
            vertex(vertices,q.b(),origin,glow,alpha*.75F,false);
            vertex(vertices,q.c(),origin,glow,alpha,true);
            vertex(vertices,q.d(),origin,glow,alpha,true);
        }
    }
    private static void vertex(VertexConsumer out,ArtRibbonShape.Point v,Vec3 origin,Glow glow,float alpha,boolean core) {
        double yaw = Math.toRadians(glow.yaw());
        Vec3 local = com.example.yuanxian.combat.runtime.CombatAim.tilt(new Vec3(v.x(), v.y() - 1, v.z()), glow.pitch());
        double x = local.x * Math.cos(yaw) - local.z * Math.sin(yaw);
        double z = local.x * Math.sin(yaw) + local.z * Math.cos(yaw);
        float mix=core?.8F:0;
        out.addVertex((float)(origin.x+x),(float)(origin.y+local.y+1),(float)(origin.z+z))
                .setColor(Math.round(255*(glow.art().red()*(1-mix)+mix)),
                        Math.round(255*(glow.art().green()*(1-mix)+mix)),
                        Math.round(255*(glow.art().blue()*(1-mix)+mix)),Math.round(255*alpha));
    }
    private static void hud(GuiGraphics g, DeltaTracker delta) {
        CombatHotbarHud.render(g);
        ClientAirMovement.hud(g);
        QuickUseHud.bar(g, delta.getGameTimeDeltaPartialTick(true));
    }
}
