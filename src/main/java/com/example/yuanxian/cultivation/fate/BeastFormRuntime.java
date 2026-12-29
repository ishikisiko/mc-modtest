package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.combat.runtime.AirMovement;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatReactionService;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.combat.session.GoldenCoreGeometry;
import com.example.yuanxian.cultivation.fate.MartialLegacy.Form;
import com.example.yuanxian.cultivation.fate.ability.FateAbilityDefinition;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

final class BeastFormRuntime {
    private static final Map<UUID, Cast> CASTS = new HashMap<>();

    private BeastFormRuntime() {}

    static Optional<Runnable> prepare(LivingEntity actor, FateAbilityDefinition ability) {
        if (!(actor instanceof ServerPlayer player) || MartialFate.BEAST.of(player).isEmpty()
                || CASTS.containsKey(player.getUUID())) return Optional.empty();
        if (!MartialCombat.holding(player, "fist")) return reject(player, "戴上拳套才能施展《真形拳》。");
        Form form = FateExtras.of(player).martial().selected();
        boolean mobile = form == Form.WOLF || form == Form.TIGER;
        if (mobile && ControlService.isRooted(player)) return reject(player, "定身期间无法扑击。");
        if (form != Form.DRAGON && !player.onGround()) return reject(player, "落地后才能施展" + form.title + "。");
        var cast = new Cast(player, form);
        if (form == Form.WOLF && !cast.flank(ability.radius())) return reject(player, "前方没有可以扑击的敌人。");
        if (form == Form.TIGER && !cast.leap(ability.radius())) return reject(player, "前方没有可供扑击的落脚处。");
        return Optional.of(() -> {
            CASTS.put(player.getUUID(), cast);
            CombatSessionManager.reserveRecovery(player, cast.duration + 1);
            cast.motion(cast.duration);
        });
    }

    private static Optional<Runnable> reject(ServerPlayer player, String reason) {
        player.displayClientMessage(Component.literal(reason), true);
        return Optional.empty();
    }

    static void tick(MinecraftServer server) {
        for (Cast cast : List.copyOf(CASTS.values())) {
            if (cast.tick() && CASTS.remove(cast.player.getUUID(), cast)
                    && server.getPlayerList().getPlayer(cast.player.getUUID()) == cast.player) cast.motion(0);
        }
    }

    static void clear() { CASTS.clear(); }

    private static final class Cast {
        final ServerPlayer player;
        final ServerLevel level;
        final Form form;
        final MartialRules.Form action;
        final long start;
        final int duration;
        final Vec3 origin, side;
        Vec3 forward;
        Vec3 travel = Vec3.ZERO;
        double flank;
        boolean stopped;

        Cast(ServerPlayer player, Form form) {
            this.player = player;
            this.level = player.serverLevel();
            this.form = form;
            var rules = MartialRules.get();
            action = switch (form) {
                case WOLF -> rules.wolf();
                case TIGER -> rules.tiger();
                case APE -> rules.ape();
                case DRAGON -> rules.dragon();
            };
            duration = action.ticks() + (form == Form.WOLF ? rules.clawInterval() : 0);
            start = FateActors.now(player);
            origin = player.position();
            forward = Vec3.directionFromRotation(0, player.getYRot());
            side = new Vec3(-forward.z, 0, forward.x);
        }

        void motion(int ticks) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new MartialNetwork.Motion(player.getUUID(), form, ticks));
        }

        boolean flank(double range) {
            var options = contacts(range, true);
            if (options.isEmpty()) return false;
            var target = options.getFirst();
            Vec3 offset = target.getBoundingBox().getCenter().subtract(origin).multiply(1, 0, 1);
            double gap = Math.sqrt(target.getBoundingBox().distanceToSqr(origin));
            if (offset.lengthSqr() > 1e-6) forward = offset.normalize();
            travel = forward.scale(Math.min(range, Math.max(0, gap - action.reach() * .4)));
            double step = MartialRules.get().sideStep();
            flank = offset.dot(side) > 0 ? -step : step;
            if (!clearArc()) {
                flank = -flank;
                if (!clearArc()) flank = 0;
            }
            return true;
        }

        boolean leap(double range) {
            for (double length = range; length > 0; length -= .5) {
                travel = forward.scale(length);
                if (clearArc()) return true;
            }
            return false;
        }

        private Vec3 at(double fraction) {
            double curve = 4 * fraction * (1 - fraction);
            Vec3 base = origin.add(travel.scale(fraction));
            return form == Form.TIGER ? base.add(0, curve * MartialRules.get().leapHeight(), 0)
                    : base.add(side.scale(flank * curve));
        }

        /** 跳起前检查整条包围盒轨迹和落脚方块。之后逐帧再走服务器碰撞，防止新放的方块被穿透。 */
        private boolean clearArc() {
            AABB body = player.getBoundingBox().deflate(.001);
            Vec3 previous = origin;
            for (int i = 1; i <= action.ticks(); i++) {
                Vec3 next = at((double) i / action.ticks());
                var sweep = body.move(previous.subtract(origin)).expandTowards(next.subtract(previous));
                if (!level.hasChunksAt(BlockPos.containing(sweep.minX, sweep.minY, sweep.minZ),
                        BlockPos.containing(sweep.maxX, sweep.maxY, sweep.maxZ)) || !level.getWorldBorder().isWithinBounds(sweep)
                        || level.getBlockCollisions(player, sweep).iterator().hasNext()) return false;
                previous = next;
            }
            return level.getBlockCollisions(player, body.move(travel).move(0, -.15, 0)).iterator().hasNext();
        }

        boolean tick() {
            if (player.level() != level || !CombatCaster.active(player) || !MartialCombat.holding(player, "fist")
                    || MartialFate.BEAST.of(player).isEmpty() || player.isPassenger() || player.isUsingItem()
                    || !CombatCaster.inventoryFree(player) || CombatDodgeService.isDodging(player)
                    || CombatReactionService.isStunned(player) || AirMovement.busy(player) || PhoenixRuntime.active(player))
                return true;
            int elapsed = (int) (FateActors.now(player) - start);
            if (elapsed < 1) return false;
            if ((form == Form.WOLF || form == Form.TIGER) && elapsed <= action.ticks()) {
                if (ControlService.isRooted(player)) return true;
                if (!stopped && !advance(elapsed)) return true;
            }
            if (form == Form.DRAGON) swirl(elapsed);
            if (form == Form.WOLF) {
                if (elapsed == action.ticks() || elapsed == duration) claws(elapsed == duration);
            } else if (elapsed == duration) {
                if (form == Form.DRAGON) pull();
                else if (player.onGround() || level.getBlockCollisions(player,
                        player.getBoundingBox().move(0, -.15, 0)).iterator().hasNext()) slam();
            }
            return elapsed >= duration;
        }

        private boolean advance(int elapsed) {
            Vec3 desired = at((double) elapsed / action.ticks());
            Vec3 step = desired.subtract(player.position());
            if (step.length() > travel.length() / action.ticks() + 2) return false;
            player.setDeltaMovement(Vec3.ZERO);
            Vec3 actual = MartialCombat.move(player, step);
            player.fallDistance = 0;
            stopped = step.subtract(actual).lengthSqr() > .01;
            MartialCombat.particles(player, form == Form.TIGER ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.CLOUD,
                    player.position().add(0, .3, 0), 6, .25);
            return true;
        }

        private List<Entity> contacts(double reach, boolean front) {
            Vec3 feet = player.position(), eye = player.getEyePosition();
            List<Entity> contacts = new ArrayList<>();
            for (var part : level.getEntities(player, player.getBoundingBox().inflate(reach), e -> MartialCombat.enemy(player, e))) {
                Vec3 center = part.getBoundingBox().getCenter();
                if (part.getBoundingBox().distanceToSqr(feet) > reach * reach || !GoldenCoreGeometry.clear(player, eye, center)) continue;
                Vec3 offset = center.subtract(feet).multiply(1, 0, 1);
                if (front && forward.dot(offset) < offset.length() * .5) continue;
                contacts.add(part);
            }
            contacts.sort(Comparator.comparingDouble(e -> e.getBoundingBox().distanceToSqr(feet)));
            return CombatTargets.firstDistinct(contacts, CombatTargets::hitId, action.targets());
        }

        private void claws(boolean second) {
            for (var part : contacts(action.reach(), true)) MartialCombat.strike(player, part, action.damage());
            Vec3 center = player.getEyePosition().add(forward.scale(1.5));
            Vec3 slash = side.scale(second ? .75 : -.75).add(0, -.65, 0);
            for (int i = -1; i <= 1; i++) {
                Vec3 claw = center.add(side.scale(i * .22));
                MartialCombat.trail(player, ParticleTypes.CRIT, claw.subtract(slash), claw.add(slash));
            }
            level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, .9f, second ? 1.4f : 1.1f);
        }

        private void slam() {
            boolean thunder = form == Form.TIGER;
            for (var part : contacts(action.reach(), false)) {
                if (MartialCombat.strike(player, part, action.damage()) && !thunder)
                    CombatReactionService.parry((LivingEntity) CombatTargets.owner(part), player, MartialRules.get().apePoise());
            }
            for (int i = 0; i < 16; i++) {
                Vec3 ray = Vec3.directionFromRotation(0, i * 22.5f).scale(action.reach());
                Vec3 from = player.position().add(0, .25, 0);
                var hit = GoldenCoreGeometry.clip(player, from, from.add(ray));
                if (hit != null) MartialCombat.trail(player, thunder ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.POOF,
                        from, hit.getLocation());
            }
            level.playSound(null, player.blockPosition(), thunder ? SoundEvents.LIGHTNING_BOLT_IMPACT : SoundEvents.ANVIL_LAND,
                    SoundSource.PLAYERS, .9f, thunder ? 1.25f : .65f);
        }

        private void swirl(int elapsed) {
            double t = (double) elapsed / duration;
            double angle = t * Math.PI * 2;
            Vec3 center = player.position().add(0, 1, 0).add(forward.scale(action.reach() * (1 - t)));
            Vec3 curl = side.scale(Math.cos(angle) * 1.35).add(0, Math.sin(angle) * .8, 0);
            MartialCombat.particles(player, ParticleTypes.SPLASH, center.add(curl), 10, .22);
            MartialCombat.particles(player, ParticleTypes.SPLASH, center.subtract(curl), 10, .22);
        }

        private void pull() {
            for (var part : contacts(action.reach(), true)) {
                if (!MartialCombat.strike(player, part, action.damage())) continue;
                var body = (LivingEntity) CombatTargets.owner(part);
                Vec3 from = body.getBoundingBox().getCenter();
                Vec3 delta = player.position().add(forward.scale(MartialRules.get().stopDistance()))
                        .subtract(body.position()).multiply(1, 0, 1);
                double range = MartialCombat.displacement(player, body, delta.length());
                if (range > 0) MartialCombat.move(body, delta.normalize().scale(range));
                MartialCombat.trail(player, ParticleTypes.SPLASH, from, body.getBoundingBox().getCenter());
            }
            level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 1, .8f);
        }
    }
}
