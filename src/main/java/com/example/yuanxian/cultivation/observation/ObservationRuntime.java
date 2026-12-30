package com.example.yuanxian.cultivation.observation;

import com.example.yuanxian.combat.network.ObservationState;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.exploration.ExplorationRuntime;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.stats.RealmKey;
import com.example.yuanxian.stats.StatsRules;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** 服务端根据潜行状态、视线和修为差批量生成允许显示的境界。 */
public final class ObservationRuntime {
    private static final String REALM = "yuanxian:stats_realm";
    private ObservationRuntime() { }

    public static void tick(MinecraftServer server) {
        var rules = ObservationRules.bundled();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.isShiftKeyDown() || !player.isAlive() || player.isSpectator() || player.isSleeping()
                    || player.tickCount % rules.refreshTicks() != 0) continue;
            ObservationRules.profileRealm(CultivationService.getProfile(player)).filter(rules::unlocked)
                    .ifPresent(observer -> scan(player, observer, rules));
        }
    }

    private static void scan(ServerPlayer player, RealmKey observer, ObservationRules rules) {
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        Vec3 end = eye.add(look.scale(rules.range()));
        var seen = new HashSet<Integer>();
        var batch = new ArrayList<ObservationState.Entry>();
        boolean first = true;
        for (Entity part : player.level().getEntities(player, player.getBoundingBox().inflate(rules.range()),
                CombatTargets::physicalTarget)) {
            if (!(CombatTargets.owner(part) instanceof LivingEntity target) || target == player
                    || !target.isAlive() || target.isRemoved() || target.isSpectator() || target.isInvisibleTo(player)
                    || seen.contains(target.getId())) continue;
            // 大型生物的躯干中心可能在视锥外，准心直接对着的部位也可以查看。
            Vec3 point = part.getBoundingBox().clip(eye, end).orElseGet(() -> CombatTargetLock.point(part));
            if (!rules.inView(look, point.subtract(eye)) || !CombatTargetLock.clear(player, eye, point)) continue;
            seen.add(target.getId());
            var text = realm(target).map(key -> label(rules.read(observer, key)))
                    .orElseGet(() -> Component.literal("无法判断"));
            if (batch.size() == ObservationState.BATCH_SIZE) {
                send(player, first, batch);
                batch.clear();
                first = false;
            }
            batch.add(new ObservationState.Entry(target.getId(), target.getUUID(), text));
        }
        send(player, first, batch);
    }

    private static void send(ServerPlayer player, boolean first, List<ObservationState.Entry> entries) {
        PacketDistributor.sendToPlayer(player, new ObservationState(player.getId(),
                player.level().dimension().location(), first, entries));
    }

    private static Optional<RealmKey> realm(LivingEntity entity) {
        if (entity instanceof ServerPlayer player) return ObservationRules.profileRealm(CultivationService.getProfile(player));
        if (entity instanceof NpcEntity npc && npc.isLedgerAvatar())
            return WorldSimRuntime.sim().flatMap(sim -> sim.person(npc.ledgerPersonId())).flatMap(person -> {
                try { return Optional.of(StatsRules.bundled().realmKey(person.realmId(), person.stage())); }
                catch (IllegalArgumentException invalid) { return Optional.empty(); }
            });
        return storedRealm(entity.getPersistentData());
    }
    static Optional<RealmKey> storedRealm(CompoundTag data) {
        var stats = StatsRules.bundled();
        if (!data.contains(REALM)) return Optional.of(stats.realmKey("yuanxian:mortal", 0));
        if (!data.contains(REALM, Tag.TAG_COMPOUND)) return Optional.empty();
        var realm = data.getCompound(REALM);
        if (!realm.contains("realm", Tag.TAG_STRING) || !realm.contains("stage", Tag.TAG_INT)) return Optional.empty();
        try { return Optional.of(stats.realmKey(realm.getString("realm"), realm.getInt("stage"))); }
        catch (IllegalArgumentException invalid) { return Optional.empty(); }
    }
    static Component label(Optional<ObservationRules.Reading> result) {
        if (result.isEmpty()) return Component.literal("深不可测");
        var reading = result.orElseThrow();
        if (StatsRules.bundled().definition(reading.minimum()).mortal()) return Component.literal("未感知到修为");
        var minimum = ExplorationRuntime.realmText(reading.minimum());
        if (reading.exact()) return minimum;
        return minimum.copy().append("至").append(ExplorationRuntime.realmText(reading.maximum()));
    }
}
