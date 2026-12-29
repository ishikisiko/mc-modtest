package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.combat.runtime.CombatWaveResolver;
import com.example.yuanxian.combat.session.CombatSession;
import com.example.yuanxian.combat.session.GoldenCoreGeometry;
import com.example.yuanxian.cultivation.fate.MartialNetwork.Shadow;
import com.example.yuanxian.cultivation.fate.ability.FateAbilityDefinition;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** 一次施放只保存阵位和当时已经记录的外观；不生成能碰撞、掉落或存盘的实体。 */
public final class MusterRuntime {
    private static final Map<UUID, Muster> ACTIVE = new HashMap<>();

    private MusterRuntime() {}

    static Optional<Runnable> prepare(LivingEntity actor, FateAbilityDefinition ability) {
        if (!(actor instanceof ServerPlayer player)) return Optional.empty();
        var fate = MartialFate.GENERAL.of(player).orElse(null);
        if (fate == null) return Optional.empty();
        if (!MartialCombat.holding(player, "spear")) return reject(player, "手持长枪才能点将。");
        var warriors = FateExtras.of(player).martial().warriors();
        if (warriors.isEmpty()) return reject(player, "点将幡还没有战影。用枪击败同境界或更强的敌人，即可留下战影。");
        var shadows = deploy(player, warriors);
        if (shadows.isEmpty()) return reject(player, "身旁没有足够的空间列阵。");
        var muster = new Muster(player, shadows, ability.radius(), fate);
        return Optional.of(() -> {
            ACTIVE.put(player.getUUID(), muster);
            muster.send(false);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_CHAIN.value(),
                    SoundSource.PLAYERS, .9f, .75f);
        });
    }

    private static Optional<Runnable> reject(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), true);
        return Optional.empty();
    }

    /** 沿左右两翼向后排开。两侧有墙时，继续在未被遮挡的一侧寻找阵位。 */
    private static List<Shadow> deploy(ServerPlayer player, List<MartialLegacy.Warrior> warriors) {
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        var rules = MartialRules.get();
        List<Shadow> formation = new ArrayList<>();
        for (int slot = 0; slot < 2 * MartialLegacy.STAGES && formation.size() < warriors.size(); slot++) {
            Vec3 offset = offset(slot, right, forward, rules);
            Vec3 feet = player.position().add(offset);
            AABB box = player.getBoundingBox().move(offset).deflate(.015);
            if (!player.level().getWorldBorder().isWithinBounds(box)
                    || !GoldenCoreGeometry.clear(player, player.getEyePosition(), box.getCenter())
                    || player.level().getBlockCollisions(player, box).iterator().hasNext()) continue;
            formation.add(new Shadow(feet, warriors.get(formation.size())));
        }
        return List.copyOf(formation);
    }

    static Vec3 offset(int slot, Vec3 right, Vec3 forward, MartialRules rules) {
        int row = slot / 2;
        double side = (row + .5) * rules.musterSpacing() * (slot % 2 == 0 ? 1 : -1);
        return right.scale(side).subtract(forward.scale((row + 1) * rules.musterDepth()));
    }

    /** 在普攻第一帧生效时调用；挥空也出枪，多目标不会额外消耗轮数。 */
    public static void volley(LivingEntity actor, CombatSession session) {
        if (ACTIVE.isEmpty() || !(actor instanceof ServerPlayer player) || session.isExternal()) return;
        Muster muster = ACTIVE.get(player.getUUID());
        if (muster != null && muster.valid() && muster.remaining > 0 && muster.lastRevision != session.revision()) {
            muster.lastRevision = session.revision();
            muster.remaining--;
            muster.strike(session.facingYaw(), session.attackPitch());
        }
    }

    static void tracking(ServerPlayer observer, ServerPlayer owner) {
        var muster = ACTIVE.get(owner.getUUID());
        if (muster != null && muster.valid()) PacketDistributor.sendToPlayer(observer, muster.packet(false));
    }

    static void tick(MinecraftServer server) {
        ACTIVE.values().removeIf(muster -> {
            if (muster.valid()) return false;
            if (server.getPlayerList().getPlayer(muster.owner.getUUID()) == muster.owner)
                PacketDistributor.sendToPlayersTrackingEntityAndSelf(muster.owner,
                        new MartialNetwork.Formation(muster.owner.getUUID(), List.of(), 0, 0, 0, false));
            return true;
        });
    }

    static void clear() { ACTIVE.clear(); }

    private static final class Muster {
        final ServerPlayer owner;
        final ServerLevel level;
        final List<Shadow> shadows;
        final double reach;
        final FateDefinition fate;
        final long until;
        int remaining;
        long lastRevision = Long.MIN_VALUE;
        float yaw, pitch;

        Muster(ServerPlayer owner, List<Shadow> shadows, double reach, FateDefinition fate) {
            this.owner = owner;
            this.level = owner.serverLevel();
            this.shadows = shadows;
            this.reach = reach;
            this.fate = fate;
            until = FateActors.now(owner) + (long) fate.effect("muster_ticks");
            remaining = (int) fate.effect("muster_volleys");
            yaw = owner.getYRot();
        }

        boolean valid() {
            return owner.level() == level && CombatCaster.active(owner) && FateActors.now(owner) < until
                    && MartialCombat.holding(owner, "spear") && MartialFate.GENERAL.of(owner).isPresent();
        }

        MartialNetwork.Formation packet(boolean attack) {
            return new MartialNetwork.Formation(owner.getUUID(), shadows, (int) (until - FateActors.now(owner)), yaw, pitch, attack);
        }

        void send(boolean attack) { PacketDistributor.sendToPlayersTrackingEntityAndSelf(owner, packet(attack)); }

        void strike(float attackYaw, float attackPitch) {
            yaw = attackYaw;
            pitch = attackPitch;
            send(true);
            Vec3 forward = Vec3.directionFromRotation(pitch, yaw);
            var rules = MartialRules.get();
            Vec3 half = CombatWaveResolver.extents(forward, yaw, rules.musterHalfWidth(), rules.musterHalfHeight());
            Map<Integer, Integer> hits = new HashMap<>();
            for (Shadow shadow : shadows) {
                Vec3 start = shadow.feet().add(0, owner.getBbHeight() * .65, 0);
                var result = CombatWaveResolver.resolve(owner, null, start, start.add(forward.scale(reach)), half, 1);
                Vec3 end = result.position();
                if (!result.contacts().isEmpty()) {
                    var contact = result.contacts().getFirst();
                    var part = contact.target();
                    int id = CombatTargets.hitId(part);
                    end = contact.position();
                    if (hits.getOrDefault(id, 0) < fate.effect("muster_target_hits")
                            && MartialCombat.enemy(owner, part)
                            && MartialCombat.strike(owner, part, fate.effect("muster_fraction")))
                        hits.merge(id, 1, Integer::sum);
                }
                MartialCombat.trail(owner, ParticleTypes.ENCHANTED_HIT, start, end);
            }
        }
    }
}
