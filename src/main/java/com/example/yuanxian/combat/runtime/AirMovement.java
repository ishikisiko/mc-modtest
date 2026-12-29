package com.example.yuanxian.combat.runtime;

import com.example.yuanxian.combat.DodgeDirection;
import com.example.yuanxian.combat.definition.CombatStyleDefinition;
import com.example.yuanxian.combat.foundation.ControlService;
import com.example.yuanxian.combat.network.AirState;
import com.example.yuanxian.combat.network.AirState.Pose;
import com.example.yuanxian.combat.session.CombatArtActions;
import com.example.yuanxian.combat.session.CombatSessionManager;
import com.example.yuanxian.combat.session.CombatSkillActions;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.fate.PhoenixRuntime;
import com.example.yuanxian.cultivation.fate.WindStepRuntime;
import com.example.yuanxian.cultivation.growth.TechniqueCombatGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRuntime;
import com.example.yuanxian.cultivation.meditation.MeditationManager;
import com.example.yuanxian.cultivation.tribulation.TribulationManager;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.beast.FinalBossEntity;
import com.example.yuanxian.entity.flight.FlyingSwordLaunch;
import com.example.yuanxian.network.FlyingSwordInputFlags;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import static com.example.yuanxian.network.FlyingSwordInputFlags.*;

/** 玩家学会的空中身法。以服务端观察到的脚下碰撞为准，不授予创造飞行或改动原版能力。 */
public final class AirMovement {
    private enum Mode { FREE, FLY, DRIFT }
    private static final Map<UUID, AirMovement> PLAYERS = new HashMap<>();
    private static final AirMovementRules RULES = AirMovementRules.get();
    private static final AirMovementRules.Flight FLIGHT = RULES.flight();
    private static final int QI_UNIT = TechniqueGrowthRules.UNIT * 20;

    private final ServerPlayer player;
    private final AirReserve reserve;
    private Mode mode = Mode.FREE;
    private byte keys;
    private long received = -100, lastTap = -100, lastForward = -100;
    private boolean pressed, doubleSprint, rush, usedFlight;
    private int hold, reboundWindow, recovery, poseTicks;
    private int paidQi;
    private Object suspendedCast;
    private Object finishingCast;
    private Vec3 velocity = Vec3.ZERO;
    private Vec3 drive;
    private Vec3 driveOrigin;
    private Vec3 minDrive;
    private Vec3 maxDrive;
    private final Vec3[] recentMotion = new Vec3[5];
    private int nextMotion;
    private AirStride glide;
    private AirStrike strike;
    private Pose pose = Pose.NONE;
    private AirState sent;

    private AirMovement(ServerPlayer player, AirMovementRules.Skill skill) {
        this.player = player;
        reserve = new AirReserve(skill, WindStepRuntime.grounded(player));
    }

    private static AirMovement state(LivingEntity actor) {
        if (!(actor instanceof ServerPlayer player)) return null;
        var state = PLAYERS.get(player.getUUID());
        return state != null && state.player == player ? state : null;
    }

    private static boolean allowed(ServerPlayer player) {
        return CombatCaster.active(player) && player.getY() >= player.level().getMinBuildHeight()
                && !player.isSleeping() && !player.isPassenger() && !player.isFallFlying()
                && !player.getAbilities().flying && !player.isInWaterOrBubble() && !player.isInLava()
                && !PhoenixRuntime.active(player) && !MeditationManager.active(player) && !TribulationManager.isActive(player);
    }

    public static boolean learnedSky(ServerPlayer player) {
        var skill = AirMovementRules.resolve(player, CultivationService.getProfile(player));
        return skill != null && skill.sky();
    }

    public static boolean airborne(LivingEntity actor) {
        var air = state(actor);
        return air != null && allowed(air.player) && !WindStepRuntime.grounded(actor);
    }

    public static boolean sneaking(LivingEntity actor) {
        var air = state(actor);
        return actor.isShiftKeyDown() || air != null && has(air.keys, DESCEND) && airborne(actor);
    }

    private Object currentCast() {
        var art = CombatArtActions.castIdentity(player);
        return art != null ? art : CombatSkillActions.castIdentity(player);
    }

    private boolean traveling() {
        return CombatArtActions.airborne(player) && CombatArtActions.traveling(player);
    }

    public static boolean flying(ServerPlayer player) {
        var air = state(player);
        return air != null && air.mode == Mode.FLY;
    }

    /** 半空收剑能不能直接接着飞：要会凌虚步或御空诀，余量和灵力都还有。 */
    public static boolean canTakeOff(ServerPlayer player) {
        var air = state(player);
        return air != null && CombatCaster.active(player) && air.reserve.skill.flies() && !air.reserve.knocked
                && air.reserve.ticks >= FLIGHT.minStartTicks() && CombatCaster.power(player) > 0;
    }

    /** 收剑后带着原来的去势转入御空。 */
    public static void takeOff(ServerPlayer player, Vec3 momentum) {
        var air = state(player);
        air.clearMovement();
        air.mode = Mode.FLY;
        air.usedFlight = true;
        air.velocity = new Vec3(momentum.x, 0, momentum.z);
        air.play(air.reserve.skill.sky() ? Pose.AIR_STEP_HIGH : Pose.FLOAT_RISE, 10);
        air.ring();
    }

    public static boolean controlled(ServerPlayer player) {
        var air = state(player);
        return air != null && air.drive != null && allowed(player);
    }

    /** 同一刻的所有移动包共用一个起点。允许刚收到的速度、转向前在途的速度和碰撞减速。 */
    public static Vec3 constrain(ServerPlayer player, Vec3 requested) {
        var air = state(player);
        if (air == null || air.drive == null || !allowed(player)) return requested;
        var delta = requested.subtract(air.driveOrigin);
        return air.driveOrigin.add(
                Math.clamp(delta.x, air.minDrive.x, air.maxDrive.x),
                Math.clamp(delta.y, air.minDrive.y, air.maxDrive.y),
                Math.clamp(delta.z, air.minDrive.z, air.maxDrive.z));
    }

    public static boolean busy(LivingEntity actor) {
        var air = state(actor);
        return air != null && (air.strike != null || air.recovery > 0);
    }

    public static boolean plunging(LivingEntity actor) {
        var air = state(actor);
        return air != null && air.strike != null && air.strike.plunge;
    }

    public static boolean castingBlocked(ServerPlayer player) {
        var air = state(player);
        return air != null && (air.reserve.knocked || air.glide != null || busy(player));
    }

    public static void input(ServerPlayer player, byte keys) {
        var air = state(player);
        if (air == null || !FlyingSwordInputFlags.hasOnlyKnownFlags(keys) || !allowed(player)) return;
        long now = player.level().getGameTime();
        if (has(keys, ASCEND) && !has(air.keys, ASCEND) && !WindStepRuntime.grounded(player)) air.pressed = true;
        if (has(keys, FORWARD) && !has(air.keys, FORWARD)) {
            air.doubleSprint = now - air.lastForward < FLIGHT.doubleTapTicks();
            air.lastForward = now;
        }
        if (!has(keys, FORWARD)) air.doubleSprint = false;
        air.received = now;
        air.keys = keys;
    }

    public static void tick(MinecraftServer server) {
        if (!server.tickRateManager().runsNormally()) return;
        for (var player : server.getPlayerList().getPlayers()) {
            var air = state(player);
            var profile = CultivationService.getProfile(player);
            if (!player.isAlive() || !profile.learnedTechniques().containsKey(AirMovementRules.STEP)) {
                if (air != null) leave(player);
                continue;
            }
            var skill = AirMovementRules.resolve(player, profile);
            if (skill == null) {
                if (air != null) leave(player);
                continue;
            }
            if (air == null) {
                air = new AirMovement(player, skill);
                PLAYERS.put(player.getUUID(), air);
            } else air.reserve.update(skill);
            air.tick();
            air.sync();
        }
    }

    public static void leave(ServerPlayer player) {
        var air = PLAYERS.remove(player.getUUID());
        if (air != null && !player.isRemoved()) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                    new AirState(player.getId(), Pose.NONE, 0, 0, 0, 0, false, false, Vec3.ZERO));
        }
    }

    public static void stop() { PLAYERS.clear(); }

    private void tick() {
        long now = player.level().getGameTime();
        drive = null;
        if (poseTicks > 0) poseTicks--;
        if (recovery > 0) recovery--;
        if (reboundWindow > 0) reboundWindow--;
        if (now - received > 8) {
            keys = 0;
            doubleSprint = pressed = false;
        }
        boolean ground = WindStepRuntime.grounded(player);
        if (!allowed(player)) {
            clearMovement();
            keys = 0;
            pressed = doubleSprint = false;
            pose = Pose.NONE;
            poseTicks = 0;
            if (ground && !player.isPassenger() && !player.getAbilities().flying) reserve.land();
            else reserve.standing = 0;
            return;
        }

        boolean tap = pressed;
        pressed = false;
        if (tap) reboundWindow = FLIGHT.reboundWindow();
        if (strike != null && !strike.valid(player)) cancelStrike();
        boolean locked = ControlService.isRooted(player) || CombatReactionService.isStaggered(player);
        if (locked) {
            hold = 0;
            glide = null;
            if (strike != null) cancelStrike();
            keys = 0;
        }
        boolean traveling = traveling();
        Object cast = currentCast();
        boolean art = cast != null;
        boolean basic = CombatSessionManager.basicAttack(player);
        if (!locked && !traveling && glide == null && strike == null && (mode == Mode.FLY || mode == Mode.DRIFT)
                && reboundWindow > 0 && reserve.rebounds > 0 && (ground || foothold()) && reserve.rebound()) {
            reboundWindow = 0;
            hold = 0;
            mode = Mode.FLY;
            velocity = new Vec3(0, FLIGHT.reboundLift(), 0);
            propel(velocity);
            play(Pose.SKY_TAP, 10);
            ring();
            return;
        }
        if (ground && glide == null) {
            land();
            return;
        }
        reserve.standing = 0;
        if (reserve.knocked && strike == null) {
            pose = Pose.KNOCK_FALL;
            return;
        }
        if (!locked && !traveling && !art && glide == null && strike == null && recovery == 0)
            jump(tap, now);
        else hold = 0;
        if (mode == Mode.FREE && usedFlight && reserve.ticks <= 0 && strike == null) exhaust();
        if (mode == Mode.FLY) {
            rush = !art && !basic && glide == null && strike == null && has(keys, FORWARD)
                    && (has(keys, BOOST) || doubleSprint);
            if (art || basic) doubleSprint = false;
            drain(cast);
        } else rush = false;
        if (player.isPassenger()) {
            clearMovement();
            pose = Pose.NONE;
            poseTicks = 0;
            return;
        }

        if (glide != null) {
            advanceStride();
        } else if (strike != null && strike.plunge) {
            propel(strike.dive(player, has(keys, FORWARD)));
            if (strike.age > RULES.strike().plungeWindup()) pose = Pose.PLUNGE_FALL;
            strike.sweep(player);
        } else if (traveling) {
            velocity = Vec3.ZERO;
            propel(velocity);
        } else if (mode == Mode.FLY) {
            steer(basic, art);
        } else if (mode == Mode.DRIFT) {
            Vec3 to = heading().scale(FLIGHT.driftSpeed()).add(0, -FLIGHT.descent(), 0);
            velocity = velocity.lerp(to, FLIGHT.driftResponse());
            propel(velocity);
            if (poseTicks == 0) pose = Pose.DRIFT_DOWN;
        } else if (reserve.hang(basic, art, cast != null && suspendedCast == cast)) {
            if (art) suspendedCast = cast;
            propel(Vec3.ZERO);
            pose = Pose.AIR_STAND;
            poseTicks = 0;
        } else if (poseTicks == 0) {
            pose = reserve.stepped || usedFlight ? Pose.AIR_FALL : Pose.NONE;
        }
        if (softLanding()) player.fallDistance = 0;
    }

    private void clearMovement() {
        mode = Mode.FREE;
        glide = null;
        strike = null;
        suspendedCast = finishingCast = null;
        velocity = Vec3.ZERO;
        rush = false;
        hold = reboundWindow = 0;
    }

    private void land() {
        if (strike != null && strike.plunge) {
            var impact = strike;
            impact.sweep(player);
            if (strike == impact) impact.land(player);
            recovery = RULES.strike().plungeRecovery();
            play(Pose.PLUNGE_LAND, 12);
            ring();
        } else if (reserve.knocked) {
            play(Pose.KNOCK_LAND, 16);
        } else if (reserve.standing == 0 && (reserve.stepped || usedFlight)) {
            play(Pose.AIR_LAND, 8);
        } else if (poseTicks == 0) pose = Pose.NONE;
        clearMovement();
        usedFlight = false;
        lastTap = -100;
        reserve.land();
    }

    private void jump(boolean tap, long now) {
        if (mode == Mode.DRIFT) return;
        if (mode == Mode.FLY) {
            if (tap && now - lastTap < FLIGHT.doubleTapTicks()) {
                mode = Mode.FREE;
                velocity = Vec3.ZERO;
                propel(velocity);
                play(Pose.AIR_FALL, 0);
            }
            if (tap) lastTap = now;
            return;
        }
        if (tap) {
            if (reserve.skill.flies() && reserve.ticks >= FLIGHT.minStartTicks()) hold = 1;
            else step();
        } else if (hold > 0 && !has(keys, ASCEND)) {
            hold = 0;
            step();
        } else if (hold > 0 && ++hold >= FLIGHT.holdTicks()) {
            hold = 0;
            if (CombatCaster.power(player) <= 0) {
                player.displayClientMessage(Component.literal("灵力不足，无法起飞。"), true);
                return;
            }
            mode = Mode.FLY;
            usedFlight = true;
            velocity = new Vec3(0, FLIGHT.reboundLift(), 0);
            play(reserve.skill.sky() ? Pose.AIR_STEP_HIGH : Pose.FLOAT_RISE, 10);
            ring();
        }
    }

    private void step() {
        if (reserve.steps <= 0 || reserve.skill.flies() && reserve.ticks <= 0) return;
        if (!pay(RULES.step().qi() * 20, true)) {
            player.displayClientMessage(Component.literal("灵力不足，无法踏空。"), true);
            return;
        }
        reserve.steps--;
        reserve.stepped = true;
        Vec3 impulse = heading().scale(RULES.step().forward()).add(0, RULES.step().up(), 0);
        player.setDeltaMovement(impulse);
        player.hurtMarked = true;
        int count = reserve.skill.steps() - reserve.steps;
        play(count >= 3 ? Pose.AIR_STEP_HIGH : count == 1 ? Pose.AIR_STEP_RIGHT : Pose.AIR_STEP_LEFT, 12);
        ring();
    }

    /** 按刻结算，向上预付的不足一点灵力留给下一刻，频繁起落没有免费时段。 */
    private boolean pay(int rate, boolean step) {
        int due = rate * reserve.skill.costBp(step) - paidQi;
        int cost = Math.ceilDiv(due, QI_UNIT);
        if (cost > 0 && !CombatCaster.spend(player, cost)) return false;
        paidQi = cost * QI_UNIT - due;
        return true;
    }

    private void drain(Object cast) {
        if (reserve.ticks > 0) {
            if (!pay(rush ? FLIGHT.sprintQiPerSecond() : FLIGHT.qiPerSecond(), false)) reserve.ticks = 0;
            else reserve.spend(rush ? FLIGHT.sprintDrain() : 1);
            if (reserve.ticks <= 0) finishingCast = cast;
        }
        if (reserve.ticks > 0 || cast != null && finishingCast == cast) return;
        exhaust();
    }

    /** 余量用完：带着太虚飞剑就由它接住，否则缓降。 */
    private void exhaust() {
        if (!FlyingSwordLaunch.catchFalling(player)) drift();
    }

    private void drift() {
        mode = Mode.DRIFT;
        velocity = Vec3.ZERO;
        poseTicks = 0;
        rush = false;
    }

    private Vec3 heading() {
        int forward = (has(keys, FORWARD) ? 1 : 0) - (has(keys, BACKWARD) ? 1 : 0);
        int left = (has(keys, LEFT) ? 1 : 0) - (has(keys, RIGHT) ? 1 : 0);
        if (forward == 0 && left == 0) return Vec3.ZERO;
        return Vec3.directionFromRotation(0, DodgeDirection.fromInput(forward, left).worldYaw(player.getYRot()));
    }

    private void steer(boolean basic, boolean art) {
        var skill = reserve.skill;
        double speed = skill.speed(rush) / 20;
        speed *= art ? FLIGHT.castSpeed() : basic ? FLIGHT.basicSpeed() : 1;
        int vertical = (has(keys, ASCEND) ? 1 : 0) - (has(keys, DESCEND) && !art && !basic ? 1 : 0);
        double rise = skill.speed(false) / 20 * (art ? FLIGHT.castVertical() : rush ? FLIGHT.sprintVertical() : FLIGHT.vertical());
        Vec3 target = heading().scale(speed).add(0, rise * vertical, 0);
        velocity = velocity.lerp(target, skill.wing().response());
        if (art && velocity.horizontalDistance() > speed) {
            double scale = speed / velocity.horizontalDistance();
            velocity = velocity.multiply(scale, 1, scale);
        }
        if ((basic || art || CombatGuardService.held(player)) && has(keys, DESCEND) || Math.abs(velocity.y) < .002)
            velocity = velocity.multiply(1, 0, 1);
        if (velocity.horizontalDistanceSqr() < 1e-5) velocity = velocity.multiply(0, 1, 0);
        propel(velocity);
        if (poseTicks > 0) return;
        boolean moving = velocity.horizontalDistance() > .16;
        pose = skill.sky() ? moving ? Pose.SKY_FLY : Pose.SKY_HOVER : moving ? Pose.FLOAT_MOVE : Pose.FLOAT_HOVER;
    }

    private void propel(Vec3 motion) {
        var box = player.getBoundingBox().expandTowards(motion);
        var level = player.serverLevel();
        // 遇到边界或未加载的区块时只阻止继续向外飞，俯冲与缓降不能因此永远卡在半空。
        boolean horizontal = level.getWorldBorder().isWithinBounds(box)
                && level.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ),
                    BlockPos.containing(box.maxX, box.maxY, box.maxZ));
        double vertical = box.maxY >= level.getMaxBuildHeight() ? Math.min(0, motion.y) : motion.y;
        drive = new Vec3(horizontal ? motion.x : 0, vertical, horizontal ? motion.z : 0);
        if (driveOrigin == null) {
            java.util.Arrays.fill(recentMotion, player.getDeltaMovement());
        }
        recentMotion[nextMotion] = drive;
        nextMotion = (nextMotion + 1) % recentMotion.length;
        driveOrigin = player.position();
        var envelope = new AABB(Vec3.ZERO, Vec3.ZERO);
        for (var v : recentMotion) envelope = envelope.minmax(new AABB(Vec3.ZERO, v));
        // 留出原版位置上报阈值和单精度速度误差。
        envelope = envelope.inflate(.04);
        minDrive = new Vec3(envelope.minX, envelope.minY, envelope.minZ);
        maxDrive = new Vec3(envelope.maxX, envelope.maxY, envelope.maxZ);
        player.setDeltaMovement(drive);
    }

    private boolean foothold() {
        if (velocity.y > .01) return false;
        var body = player.getBoundingBox();
        var feet = new AABB(body.minX, body.minY - .28, body.minZ, body.maxX, body.minY + .08, body.maxZ);
        if (player.level().getBlockCollisions(player, feet).iterator().hasNext()) return true;
        for (var beast : player.level().getEntitiesOfClass(BeastEntity.class, feet.inflate(64), LivingEntity::isAlive)) {
            if (beast instanceof FinalBossEntity boss) {
                if (boss.foothold(feet)) return true;
            } else if (beast.getBbWidth() >= 2 && beast.getBoundingBox().intersects(feet)
                    && feet.minY >= beast.getBoundingBox().maxY - .55) return true;
        }
        return false;
    }

    private void play(Pose next, int ticks) {
        pose = next;
        poseTicks = ticks;
    }

    private void ring() {
        player.serverLevel().sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + .08, player.getZ(),
                10, .45, .06, .45, .025);
    }

    private boolean softLanding() {
        return mode != Mode.FREE || reserve.stepped && reserve.skill.softLanding() || strike != null && strike.plunge
                || traveling();
    }

    public static void onFall(LivingFallEvent event) {
        var air = state(event.getEntity());
        if (air != null && allowed(air.player) && air.softLanding()) event.setCanceled(true);
    }

    public static void contact(ServerPlayer player) {
        var air = state(player);
        if (air == null || air.reserve.earned || !allowed(player) || air.reserve.standing > 0
                || !air.usedFlight && !air.reserve.stepped && air.strike == null) return;
        air.reserve.earned = true;
        var book = air.usedFlight || air.strike != null && !air.strike.plunge
                ? air.reserve.skill.book() : AirMovementRules.STEP;
        TechniqueGrowthRuntime.award(player, book);
    }

    public static void hurt(LivingEntity actor) {
        var air = state(actor);
        if (air == null || !usesReserve(actor)) return;
        air.reserve.spend(RULES.strike().hurtTicks());
        if (air.reserve.ticks <= 0) air.finishingCast = air.currentCast();
    }

    public static void knockDown(LivingEntity actor) {
        var air = state(actor);
        if (air == null || !airborne(actor)) return;
        air.clearMovement();
        air.drive = null;
        air.reserve.knocked = true;
        air.reserve.steps = 0;
        air.recovery = RULES.strike().knockTicks();
        air.play(Pose.KNOCK_FALL, 0);
        actor.setDeltaMovement(actor.getDeltaMovement().multiply(.25, 0, .25).add(0, .2, 0));
        actor.hurtMarked = true;
    }

    public static boolean usesReserve(LivingEntity actor) {
        var air = state(actor);
        return air != null && air.reserve.skill.flies() && airborne(actor);
    }

    public static boolean canDash(LivingEntity actor) {
        var air = state(actor);
        if (air == null || air.glide != null || air.reserve.knocked || busy(actor)) return false;
        return air.mode == Mode.DRIFT ? air.reserve.lastDash : air.reserve.ticks >= RULES.dodge().costTicks();
    }

    static AirStride.Plan plan(ServerPlayer player, DodgeDirection intent) {
        var air = state(player);
        return AirStride.plan(player, air.reserve, intent, air.mode == Mode.DRIFT);
    }

    static void startDash(ServerPlayer player, AirStride.Plan plan) {
        var air = state(player);
        if (air.mode == Mode.DRIFT) air.reserve.lastDash = false;
        else air.reserve.spend(plan.cost());
        air.usedFlight = true;
        air.hold = 0;
        air.velocity = Vec3.ZERO;
        air.glide = new AirStride(plan);
        air.play(plan.target() != null ? Pose.SKY_PURSUIT : Pose.AIR_DASH, plan.weights().size());
    }

    public static boolean pursuing(ServerPlayer player) {
        var air = state(player);
        return air != null && air.glide != null && air.glide.plan.target() != null;
    }

    /** 已过原有武器、动作间隔和施放检查；追击中按下普攻会等到进入掠斩距离。 */
    public static boolean attack(ServerPlayer player, CombatStyleDefinition style) {
        var air = state(player);
        if (air == null || !airborne(player) || busy(player) || ControlService.isRooted(player)) return false;
        if (pursuing(player)) {
            air.glide.queue(player, style);
            return true;
        }
        if (air.glide != null) return false;
        if (sneaking(player) && air.highEnough()) {
            air.strike = new AirStrike(player, style, true, air.reserve.skill.radius());
            air.mode = Mode.FREE;
            air.rush = false;
            air.play(Pose.PLUNGE_RISE, RULES.strike().plungeWindup());
            air.ring();
            return true;
        }
        if (!air.rush || !air.reserve.skill.sky() || !canDash(player) || !WindStepRuntime.cooldownReady(player)) return false;
        var choice = CombatDodgeService.currentChoice(player).orElse(null);
        if (choice == null) return false;
        var enemy = AirStrike.near(player, player.getLookAngle(), RULES.strike().passReach());
        if (enemy == null || enemy.position().subtract(player.position()).normalize().dot(air.velocity.normalize())
                < (CombatTargetLock.hasSelection(player) ? .5 : .8) || !air.pass(style, enemy)) return false;
        var move = TechniqueCombatGrowth.of(player, choice.id()).dodge(choice.movement());
        WindStepRuntime.onSuccessfulDodge(player, true, move.cooldownTicks());
        air.reserve.spend(RULES.dodge().costTicks());
        return true;
    }

    private boolean highEnough() {
        var from = player.position();
        var to = from.add(0, -RULES.strike().plungeHeight(), 0);
        return CombatTargetLock.clear(player, from, to);
    }

    private boolean pass(CombatStyleDefinition style, net.minecraft.world.entity.Entity target) {
        var pass = AirStrike.pass(player, target);
        if (pass == null) return false;
        glide = pass;
        strike = new AirStrike(player, style, false, 0);
        rush = false;
        velocity = Vec3.ZERO;
        play(Pose.SKY_PASS, RULES.strike().passGlide().size() + RULES.strike().passRecovery());
        return true;
    }

    private void advanceStride() {
        var follow = glide.followup(player);
        if (follow != null && !CombatArtActions.has(player)) pass(follow, glide.plan.target());
        boolean done = glide.advance(player);
        propel(Vec3.ZERO);
        if (strike != null) strike.sweep(player);
        if (done) {
            glide = null;
            if (strike != null) {
                strike = null;
                recovery = RULES.strike().passRecovery();
            }
        }
    }

    private void cancelStrike() {
        strike = null;
        glide = null;
        poseTicks = 0;
    }

    private boolean lastDashReady() {
        if (mode != Mode.DRIFT || !canDash(player) || !WindStepRuntime.cooldownReady(player)
                || CombatDodgeService.isDodging(player) || CombatReactionService.isStunned(player)
                || player.isUsingItem() || ControlService.isRooted(player)) return false;
        var choice = CombatDodgeService.currentChoice(player).orElse(null);
        if (choice == null) return false;
        var growth = TechniqueCombatGrowth.of(player, choice.id());
        return CombatCaster.power(player) >= growth.dodge(choice.movement()).qiCost();
    }

    private void sync() {
        if (drive == null) driveOrigin = null;
        int steps = reserve.skill.flies() && reserve.ticks <= 0 ? 0 : reserve.steps;
        var snapshot = allowed(player) ? new AirState(player.getId(), pose, steps, reserve.rebounds,
                (int) Math.round(reserve.ticks * 2), reserve.skill.capacity(), lastDashReady(), drive != null,
                drive == null ? Vec3.ZERO : drive)
                : new AirState(player.getId(), Pose.NONE, 0, 0, 0, 0, false, false, Vec3.ZERO);
        boolean changed = sent == null || sent.pose() != snapshot.pose();
        if (changed || pose != Pose.NONE && player.tickCount % 5 == 0)
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, snapshot);
        else if (!snapshot.equals(sent) || drive != null && player.tickCount % 3 == 0)
            PacketDistributor.sendToPlayer(player, snapshot);
        sent = snapshot;
    }
}
