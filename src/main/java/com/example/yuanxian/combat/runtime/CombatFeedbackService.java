package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.network.DefenseState;

import com.example.yuanxian.combat.CombatParticles;
import com.example.yuanxian.combat.CombatSounds;
import com.example.yuanxian.combat.definition.AttackMoveDefinition;
import com.example.yuanxian.combat.definition.MoveFeedback;
import com.example.yuanxian.combat.network.CombatHitConfirmPayload;
import com.example.yuanxian.combat.network.CombatImpactPayload;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Server-side presentation for accepted actions: swing and hit sounds, the blade-cut and spark
 * particles at the true contact point, the attacker's hit confirmation, and the impact broadcast
 * (struck entities and contact points) that every nearby client uses for target hit-stop.
 * Called only after the server has decided the outcome, so it never feeds back into timing,
 * hits, or damage.
 */
public final class CombatFeedbackService {
    private CombatFeedbackService() {
    }

    /**
     * Plays the swing sound for everyone near the attacker except the attacker, whose
     * client plays it on its own predicted timeline.
     */
    public static void swing(LivingEntity attacker, AttackMoveDefinition move) {
        swing(attacker, move, true);
    }

    static void swing(LivingEntity attacker, AttackMoveDefinition move, boolean predicted) {
        MoveFeedback feedback = move.feedback();
        SoundEvent sound = CombatSounds.resolve(feedback.swingSound());
        ((ServerLevel) attacker.level()).playSound(
                predicted && attacker instanceof ServerPlayer player ? player : null,
                attacker.getX(),
                attacker.getY(),
                attacker.getZ(),
                sound,
                SoundSource.PLAYERS,
                0.9F,
                CombatSounds.jitteredSwingPitch(feedback.swingPitch(), attacker.getRandom()));
    }

    public static void hit(
            LivingEntity attacker,
            AttackMoveDefinition move,
            long revision,
            List<CombatHitResolver.TargetContact> contacts) {
        if (contacts.isEmpty()) {
            return;
        }
        MoveFeedback feedback = move.feedback();
        ServerLevel level = ((ServerLevel) attacker.level());
        SoundEvent sound = CombatSounds.resolve(feedback.hitSound());
        Optional<SoundEvent> heavyLayer = feedback.heavyLayerSound().map(CombatSounds::resolve);
        double rollRadians = Math.toRadians(feedback.cutRollDegrees());
        double heavy = feedback.heavyHit() ? 1.0 : 0.0;
        List<Integer> struckEntityIds = new ArrayList<>(contacts.size());
        List<Vec3> contactPoints = new ArrayList<>(contacts.size());
        for (CombatHitResolver.TargetContact contact : contacts) {
            Vec3 point = contact.contactPoint();
            float pitch = 0.95F + level.random.nextFloat() * 0.1F;
            level.playSound(null, point.x, point.y, point.z, sound, SoundSource.PLAYERS, 1.0F, pitch);
            if (heavyLayer.isPresent()) {
                level.playSound(
                        null, point.x, point.y, point.z, heavyLayer.get(),
                        SoundSource.PLAYERS, 1.0F, 0.9F + level.random.nextFloat() * 0.1F);
            }
            // count 0: the three "offsets" arrive as the particle's velocity, which the client
            // provider reads as (roll in radians, heavy flag, unused).
            level.sendParticles(
                    CombatParticles.BLADE_CUT.get(), point.x, point.y, point.z,
                    0, rollRadians, heavy, 0.0, 1.0);
            level.sendParticles(
                    ParticleTypes.CRIT, point.x, point.y, point.z,
                    feedback.heavyHit() ? 6 : 3, 0.05, 0.05, 0.05, 0.12);
            struckEntityIds.add(contact.target().getId());
            contactPoints.add(point);
        }
        if (attacker instanceof ServerPlayer player) PacketDistributor.sendToPlayer(
                player, new CombatHitConfirmPayload(attacker.getId(), revision, contacts.size()));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                attacker,
                new CombatImpactPayload(
                        attacker.getId(),
                        revision,
                        move.id(),
                        struckEntityIds,
                        contactPoints));
    }

    /**
     * A started dodge: a low thrust whoosh for everyone nearby and a puff of cloud at the feet,
     * spread along the travel direction {@code forward} (a horizontal unit vector).
     */
    public static void dodge(LivingEntity player, Vec3 forward) {
        ServerLevel level = (ServerLevel) player.level();
        level.playSound(
                null,
                player.getX(),
                player.getY(),
                player.getZ(),
                CombatSounds.SWORD_THRUST.get(),
                SoundSource.PLAYERS,
                0.6F,
                0.75F);
        level.sendParticles(
                ParticleTypes.CLOUD,
                player.getX(),
                player.getY() + 0.1,
                player.getZ(),
                8,
                0.1 + Math.abs(forward.x) * 0.6,
                0.05,
                0.1 + Math.abs(forward.z) * 0.6,
                0.02);
    }

    public static void perfect(LivingEntity actor, net.minecraft.world.phys.AABB shadow) {
        var level = CombatCaster.level(actor);
        var center = shadow.getCenter();
        level.playSound(null, actor.blockPosition(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, .85f, 1.75f);
        // 起点留下一道人形轮廓，命中反馈与起闪时的脚下尘雾分开。
        for (int row = 0; row < 10; row++) {
            double width = shadow.getXsize() * (row > 7 ? .32 : row >= 5 ? .58 : .36);
            double y = shadow.minY + shadow.getYsize() * (row + .5) / 10;
            var side = Vec3.directionFromRotation(0, actor.getYRot() + 90).scale(width);
            for (int sign : new int[]{-1, 1})
                level.sendParticles(ParticleTypes.END_ROD, center.x + side.x * sign, y, center.z + side.z * sign,
                        1, .015, .015, .015, .012);
        }
    }

    public static void phase(LivingEntity actor) {
        CombatCaster.level(actor).sendParticles(ParticleTypes.REVERSE_PORTAL, actor.getX(), actor.getY() + .85,
                actor.getZ(), 5, .24, .46, .24, .025);
    }

    static void posture(LivingEntity actor, net.minecraft.resources.ResourceLocation id, DefenseState.Pose pose) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(actor, new DefenseState(actor.getId(), id, pose));
    }

    static void guard(LivingEntity actor, net.minecraft.resources.ResourceLocation id, boolean raised) {
        posture(actor, id, raised ? DefenseState.Pose.RAISE : DefenseState.Pose.LOWER);
    }

    static void block(LivingEntity actor, net.minecraft.resources.ResourceLocation id, boolean parry) {
        posture(actor, id, DefenseState.Pose.BLOCK);
        var level = CombatCaster.level(actor);
        var at = actor.position().add(0, actor.getBbHeight() * .6, 0).add(Vec3.directionFromRotation(0, actor.getYRot()).scale(.6));
        level.playSound(null, actor.blockPosition(), net.minecraft.sounds.SoundEvents.SHIELD_BLOCK,
                SoundSource.PLAYERS, .65f, parry ? 1.7f : 1.12f);
        level.sendParticles(parry ? ParticleTypes.CRIT : ParticleTypes.ENCHANTED_HIT,
                at.x, at.y, at.z, parry ? 12 : 5, .2, .2, .12, .13);
    }
}
