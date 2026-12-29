package com.example.yuanxian.entity;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.entity.flight.*;
import com.example.yuanxian.combat.runtime.AirMovement;
import com.example.yuanxian.equipment.traits.InnateGearRules;
import com.example.yuanxian.kitchen.KitchenRuntime;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.chat.Component;
import com.example.yuanxian.network.FlyingSwordInputPayload;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class RideableFlyingSwordEntity extends Entity {
    private static final String LANDING_GUARD = "yuanxian:innate_flight_guard_until";
    private static final String PLAYER_BINDING_TAG = YuanxianMod.MOD_ID + ":rideable_flying_sword";
    private static final double MAX_OWNER_DISTANCE_SQR = 64.0 * 64.0;
    private static final double COLLISION_EPSILON = 1.0E-7;
    /** 剑身厚度：骑手的脚比飞剑原点高这么多。 */
    public static final double RIDER_HEIGHT = .27;
    private static final double AIR_RECALL_HEIGHT = 2.5;
    private static final EntityDataAccessor<Integer> TIER = SynchedEntityData.defineId(RideableFlyingSwordEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(RideableFlyingSwordEntity.class, EntityDataSerializers.INT);
    private final FlyingSwordRules rules = FlyingSwordRules.get();
    private FlyingSwordRules.Flight flight;
    private boolean landing;
    private int flightTicks;
    private int roadSpeedLevel;
    private long roadSpeedUntil;
    private int emptyTicks;
    private long prepaidTicks;
    private double owed;
    private boolean warned;
    private boolean lowPowerDescent;
    private int lightLayers;

    private UUID ownerUuid;
    private byte inputFlags;
    private long lastInputTick = Long.MIN_VALUE;
    private int clientLerpSteps;
    private double clientLerpX;
    private double clientLerpY;
    private double clientLerpZ;
    private double clientLerpYRot;

    public RideableFlyingSwordEntity(EntityType<? extends RideableFlyingSwordEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public void initializeFlight(ServerPlayer owner, SwordTier tier, FlyingSwordRules.Flight flight) {
        this.flight = flight;
        entityData.set(TIER, tier.ordinal());
        bindTo(owner);
    }
    /** 半空接住人：省去起飞的爬升，保留水平去势。 */
    public void catchRider(Vec3 momentum) {
        flightTicks = rules.takeoffTicks();
        double speed = momentum.horizontalDistance(), scale = speed > flight.cruise() ? flight.cruise() / speed : 1;
        setDeltaMovement(momentum.x * scale, Math.clamp(momentum.y, -.3, .3), momentum.z * scale);
    }
    public ItemStack visualStack() { return new ItemStack(tier().item()); }
    public FlyingSwordFlight.Phase phase() { return FlyingSwordFlight.Phase.values()[entityData.get(PHASE)]; }
    public boolean isLanding() { return landing || emptyTicks > 0; }
    public SwordTier tier() { return SwordTier.of(entityData.get(TIER)); }
    /** 星河以上离地还高时，收剑直接转入御空；接不上就照常缓降。 */
    public void requestLanding() {
        if (tier().midair() && !isLanding() && getFirstPassenger() instanceof ServerPlayer rider && AirMovement.canTakeOff(rider)
                && level().noBlockCollision(this, getBoundingBox().expandTowards(0, -AIR_RECALL_HEIGHT, 0))) {
            var momentum = getDeltaMovement();
            FlyingSwordInventory.clearLanding(rider);
            discard();
            AirMovement.takeOff(rider, momentum);
            return;
        }
        landing = true;
    }
    public void grantRoadSpeed(int rank, long until) {
        roadSpeedLevel = rank;
        roadSpeedUntil = until;
    }
    public void emergencyRecovery() {
        landing = true; emptyTicks = rules.emptySteeringTicks()+1;
        entityData.set(PHASE, FlyingSwordFlight.Phase.EMPTY_DESCENT.ordinal());
    }

    public void bindTo(ServerPlayer owner) {
        ownerUuid = owner.getUUID();
        owner.getPersistentData().putUUID(PLAYER_BINDING_TAG, getUUID());
    }

    public boolean isOwnedBy(Player player) {
        return ownerUuid != null && ownerUuid.equals(player.getUUID());
    }

    public void acceptInput(ServerPlayer sender, byte flags, long gameTime) {
        if (!FlyingSwordAuthority.controls(ownerUuid, sender.getUUID(), sender.isAlive() && !sender.isRemoved(),
                hasPassenger(sender) && sender.getVehicle() == this, sender.level() == level())) return;
        if ((Byte.toUnsignedInt(flags) & ~FlyingSwordInputPayload.ALL_FLAGS) != 0) {
            return;
        }
        inputFlags = flags;
        lastInputTick = gameTime;
    }

    public static boolean recallOwned(ServerPlayer owner) {
        MinecraftServer server = owner.getServer();
        if (server == null) {
            return false;
        }

        CompoundTag ownerData = owner.getPersistentData();
        Set<RideableFlyingSwordEntity> owned = new LinkedHashSet<>();
        if (ownerData.hasUUID(PLAYER_BINDING_TAG)) {
            UUID boundEntityUuid = ownerData.getUUID(PLAYER_BINDING_TAG);
            for (ServerLevel level : server.getAllLevels()) {
                Entity indexed = level.getEntity(boundEntityUuid);
                if (indexed instanceof RideableFlyingSwordEntity sword && sword.isOwnedBy(owner)) {
                    owned.add(sword);
                    break;
                }
            }
        }

        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof RideableFlyingSwordEntity sword && sword.isOwnedBy(owner)) {
                    owned.add(sword);
                }
            }
        }

        ownerData.remove(PLAYER_BINDING_TAG);
        owned.forEach(Entity::discard);
        FlyingSwordInventory.release(owner);
        return !owned.isEmpty();
    }

    @Override
    public void tick() {
        super.tick();
        setNoGravity(true);
        if (level().isClientSide()) {
            tickClientInterpolation();
            return;
        }

        setXRot(0.0F);
        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }

        ServerPlayer owner = resolveOwner(serverLevel);
        if (owner == null
                || owner.hasDisconnected()
                || !owner.isAlive()
                || owner.isRemoved()
                || owner.level() != level()
                || owner.distanceToSqr(this) > MAX_OWNER_DISTANCE_SQR) {
            discard();
            return;
        }

        removeUnauthorizedPassengers(owner);
        if (!hasPassenger(owner) || flight == null) { discard(); return; }
        owner.resetFallDistance();
        setYRot(owner.getYRot());
        byte activeFlags = isInputFresh(serverLevel.getGameTime()) ? inputFlags : 0;
        long qi = CultivationService.getProfile(owner).currentSpiritualPower();
        boolean creative = owner.isCreative();
        if (!creative && qi <= flight.lowQi() && !warned) {
            owner.displayClientMessage(Component.translatable("message.yuanxian.flying_sword.low_qi"), true); warned = true;
        }
        boolean wet = isInWaterOrBubble();
        if (isInLava() || wet && !tier().skims()) landing = true;
        FlyingSwordFlight.Phase phase = emptyTicks > 0 ? FlyingSwordFlight.Phase.EMPTY_DESCENT
                : FlyingSwordFlight.phase(landing, qi, creative, activeFlags, flightTicks++, flight);
        if (!creative && qi <= flight.lowQi() && (phase == FlyingSwordFlight.Phase.LANDING
                || phase == FlyingSwordFlight.Phase.EMPTY_DESCENT)) lowPowerDescent = true;
        // Prepaid billing is charged on entry and every billing interval. Boost must pay its premium immediately.
        if (!creative && phase != FlyingSwordFlight.Phase.EMPTY_DESCENT
                && (prepaidTicks <= 0 || phase == FlyingSwordFlight.Phase.BOOST && phase() != phase)) {
            if (!charge(owner, phase)) {
                landing = true;
                lowPowerDescent = true;
                phase = FlyingSwordFlight.Phase.EMPTY_DESCENT;
            } else if (tier().skims() && phase == FlyingSwordFlight.Phase.CRUISE) {
                lightLayers = Math.min(floatingLight().layers(), lightLayers + 1);
            }
            prepaidTicks = rules.billingTicks();
        }
        if (!creative && CultivationService.getProfile(owner).currentSpiritualPower() <= 0)
            phase = FlyingSwordFlight.Phase.EMPTY_DESCENT;
        prepaidTicks--;
        if (phase == FlyingSwordFlight.Phase.EMPTY_DESCENT) { landing = true; emptyTicks++; }
        // Once emergency descent started a pill cannot turn it into a free new launch.
        if (emptyTicks > 0) phase = FlyingSwordFlight.Phase.EMPTY_DESCENT;
        entityData.set(PHASE, phase.ordinal());
        moveFromInput(owner, activeFlags, wet);
        if ((onGround() || wet) && landing) {
            finishInnateLanding(owner);
            owner.resetFallDistance(); FlyingSwordInventory.clearLanding(owner); discard();
        }
    }

    /** 耗灵可以是小数，不足一点的先记账。灵力不够时把剩下的一次扣完，转入不可逆的缓降。 */
    private boolean charge(ServerPlayer owner, FlyingSwordFlight.Phase phase) {
        double cost = FlyingSwordFlight.cost(phase, flight);
        if (phase == FlyingSwordFlight.Phase.CRUISE) cost *= 1 - KitchenRuntime.percent(owner, "kitchen_honey_apples") / 100.0;
        if (lowPowerDescent) cost = Math.min(cost, InnateGearRules.special("rideable_flying_sword", 0).value());
        owed += cost;
        long due = (long) (owed + 1e-6);
        if (due > 0 && !CultivationService.spendSpiritualPower(owner, due)) {
            long left = CultivationService.getProfile(owner).currentSpiritualPower();
            if (left > 0) CultivationService.spendSpiritualPower(owner, left);
            return false;
        }
        owed = Math.max(0, owed - due);
        return true;
    }

    private static InnateGearRules.Trait floatingLight() { return InnateGearRules.special("azure_cloud_flying_sword", 0); }

    public float protectRider(net.minecraft.world.entity.LivingEntity owner, DamageSource source, float damage) {
        if (lightLayers == 0 || damage <= 0 || !hasPassenger(owner)
                || !source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)) return damage;
        double blocked = lightLayers * floatingLight().value() * owner.getMaxHealth();
        lightLayers = 0;
        return (float) Math.max(0, damage - blocked);
    }

    private void finishInnateLanding(ServerPlayer owner) {
        if (!lowPowerDescent || owner.isCreative()) return;
        long now = owner.getServer().overworld().getGameTime();
        var data = owner.getPersistentData();
        if (data.getLong(LANDING_GUARD) > now) return;
        var rule = InnateGearRules.special("rideable_flying_sword", 1);
        if (com.example.yuanxian.combat.foundation.ShieldRuntime.grant(owner,
                net.minecraft.resources.ResourceLocation.parse("yuanxian:innate_gear/rideable_flying_sword/1"),
                (float) rule.value(), rule.duration())) data.putLong(LANDING_GUARD, now + rule.cooldown());
    }

    private void tickClientInterpolation() {
        if (clientLerpSteps > 0) {
            lerpPositionAndRotationStep(
                    clientLerpSteps,
                    clientLerpX,
                    clientLerpY,
                    clientLerpZ,
                    clientLerpYRot,
                    0.0);
            clientLerpSteps--;
            return;
        }

        reapplyPosition();
        setRot(getYRot(), 0.0F);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        clientLerpX = x;
        clientLerpY = y;
        clientLerpZ = z;
        clientLerpYRot = yRot;
        clientLerpSteps = steps + 2;
    }

    @Override
    public double lerpTargetX() {
        return clientLerpSteps > 0 ? clientLerpX : getX();
    }

    @Override
    public double lerpTargetY() {
        return clientLerpSteps > 0 ? clientLerpY : getY();
    }

    @Override
    public double lerpTargetZ() {
        return clientLerpSteps > 0 ? clientLerpZ : getZ();
    }

    @Override
    public float lerpTargetXRot() {
        return 0.0F;
    }

    @Override
    public float lerpTargetYRot() {
        return clientLerpSteps > 0 ? (float) clientLerpYRot : getYRot();
    }

    private ServerPlayer resolveOwner(ServerLevel level) {
        return ownerUuid == null ? null : level.getServer().getPlayerList().getPlayer(ownerUuid);
    }

    private boolean isInputFresh(long gameTime) {
        return FlyingSwordFlight.fresh(gameTime, lastInputTick, rules.inputTimeoutTicks());
    }

    private void removeUnauthorizedPassengers(ServerPlayer owner) {
        for (Entity passenger : List.copyOf(getPassengers())) {
            if (passenger != owner) {
                passenger.stopRiding();
            }
        }
    }

    private void moveFromInput(ServerPlayer owner, byte flags, boolean wet) {
        Vec3 v = getDeltaMovement();
        int roadLevel = level().getGameTime() < roadSpeedUntil ? roadSpeedLevel : 0;
        var motion = FlyingSwordFlight.step(new FlyingSwordFlight.Motion(v.x,v.y,v.z), flags, owner.getYRot(),
                phase(), emptyTicks, flight, roadLevel);
        double rise = motion.y();
        if (tier().skims() && !isLanding()) {
            // 踏水：泡进水里就往上浮，贴着水面时不再下沉。
            if (wet) rise = Math.max(rise, .12);
            else if (rise < 0 && level().containsAnyLiquid(getBoundingBox().move(0, rise, 0))) rise = 0;
        }
        Vec3 nextVelocity = new Vec3(motion.x(), rise, motion.z());
        // Stop before unknown chunks or the world border; never request chunk loading from flight.
        var swept = getBoundingBox().expandTowards(nextVelocity).inflate(.05);
        if (!level().hasChunksAt(net.minecraft.core.BlockPos.containing(swept.minX,swept.minY,swept.minZ),
                net.minecraft.core.BlockPos.containing(swept.maxX,swept.maxY,swept.maxZ))
                || !level().getWorldBorder().isWithinBounds(swept)) {
            landing = true;
            nextVelocity = new Vec3(0, -rules.landingSpeed(), 0);
        }
        Vec3 beforeMove = position();
        setDeltaMovement(nextVelocity);
        move(MoverType.SELF, nextVelocity);
        Vec3 actualMove = position().subtract(beforeMove);
        setDeltaMovement(blocked(nextVelocity.x,actualMove.x)?0:nextVelocity.x,
                blocked(nextVelocity.y,actualMove.y)?0:nextVelocity.y,
                blocked(nextVelocity.z,actualMove.z)?0:nextVelocity.z);
    }

    private static boolean blocked(double requested, double actual) {
        return Math.abs(requested - actual) > COLLISION_EPSILON;
    }

    @Override
    public boolean causeFallDamage(float distance, float damageMultiplier, DamageSource source) {
        resetFallDistance();
        getPassengers().forEach(Entity::resetFallDistance);
        return false;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof Player && isOwnedBy((Player) passenger) && getPassengers().isEmpty();
    }

    @Override
    @Deprecated
    protected boolean couldAcceptPassenger() {
        return getPassengers().isEmpty();
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }

    @Override
    public void remove(RemovalReason reason) {
        clearBindingIfCurrent();
        super.remove(reason);
    }

    @Override
    public void onRemovedFromLevel() {
        clearBindingIfCurrent();
        super.onRemovedFromLevel();
    }

    private void clearBindingIfCurrent() {
        if (level().isClientSide() || ownerUuid == null || level().getServer() == null) {
            return;
        }
        ServerPlayer owner = level().getServer().getPlayerList().getPlayer(ownerUuid);
        if (owner == null) {
            return;
        }
        CompoundTag data = owner.getPersistentData();
        if (data.hasUUID(PLAYER_BINDING_TAG) && FlyingSwordAuthority.currentBinding(data.getUUID(PLAYER_BINDING_TAG), getUUID())) {
            FlyingSwordInventory.release(owner);
            data.remove(PLAYER_BINDING_TAG);
        }
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction move) {
        if (hasPassenger(passenger)) move.accept(passenger, getX(), getY() + RIDER_HEIGHT, getZ());
    }

    @Override
    public boolean shouldRiderSit() { return false; }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        builder.define(TIER, 0);
        builder.define(PHASE, FlyingSwordFlight.Phase.TAKEOFF.ordinal());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
