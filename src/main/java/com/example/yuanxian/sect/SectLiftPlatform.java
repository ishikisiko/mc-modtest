package com.example.yuanxian.sect;

import com.example.yuanxian.wilderness.landmark.LandmarkRuntime;
import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One server-owned deck, persistent in its shaft, with no player block replacement during travel. */
public final class SectLiftPlatform extends Entity {
    public static final float THICKNESS = .25F;
    private static final double SPEED = .10;
    public static final double FAST_SPEED = .40;
    public static final int FAST_RISE_THRESHOLD = 24;
    private static final int CONTACT_TICKS = 12;
    private static final double CONTACT_EPSILON = .001;
    public static final int MAX_RISE = 128;
    private static final EntityDataAccessor<Boolean> WIDE =
        SynchedEntityData.defineId(SectLiftPlatform.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> MOVING =
        SynchedEntityData.defineId(SectLiftPlatform.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> THEME =
        SynchedEntityData.defineId(SectLiftPlatform.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> FACING =
        SynchedEntityData.defineId(SectLiftPlatform.class, EntityDataSerializers.INT);
    private Route route;
    private int goal;
    private int boardingTicks;
    private Vec3 nextPosition;
    private record Surface(int tick, AABB box) {}
    private final ArrayDeque<Surface> recentSurfaces = new ArrayDeque<>();

    public SectLiftPlatform(EntityType<? extends SectLiftPlatform> type, Level level) {
        super(type, level);
        setNoGravity(true);
        setInvulnerable(true);
    }

    public int width() { return entityData.get(WIDE) ? 3 : 2; }

    public boolean isTravelling() { return entityData.get(MOVING); }

    public LiftTheme theme() { return LiftTheme.byId(entityData.get(THEME)); }

    public Direction facing() { return Direction.from2DDataValue(entityData.get(FACING)); }

    @Override public boolean canBeCollidedWith() { return true; }

    @Override public boolean isPickable() { return !isRemoved(); }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean shouldRiderSit() { return true; }

    @Override public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !player.getItemInHand(hand).isEmpty()
                || player.isPassenger() || player.isShiftKeyDown() || !onDeck(player)) return InteractionResult.PASS;
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        // Only an explicit interaction with the floor takes a seat. Sneak always releases it.
        if (player.startRiding(this)) return InteractionResult.CONSUME;
        if (!canAddPassenger(player)) player.displayClientMessage(
                net.minecraft.network.chat.Component.translatable("message.yuanxian.sect_lift.full"), true);
        return InteractionResult.FAIL;
    }

    @Override public EntityDimensions getDimensions(Pose pose) { return EntityDimensions.fixed(width(), THICKNESS); }

    @Override public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(.6, .6, .6).expandTowards(0, 3.2, 0);
    }

    @Override protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().size() < width() * width();
    }

    @Override protected void positionRider(Entity passenger, MoveFunction move) {
        int slot = getPassengers().indexOf(passenger);
        if (slot < 0) return;
        double shift = (width() - 1) * .5;
        move.accept(passenger, getX() + .79 * (slot % width() - shift), getY() + THICKNESS,
            getZ() + .79 * (slot / width() - shift));
    }

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        return new Vec3(rider.getX(), getY() + THICKNESS, rider.getZ());
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(WIDE, false);
        builder.define(MOVING, false);
        builder.define(THEME, LiftTheme.PAVILION.ordinal());
        builder.define(FACING, Direction.NORTH.get2DDataValue());
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (WIDE.equals(key)) refreshDimensions();
    }

    private void install(Route route, int y) {
        this.route = route;
        this.goal = y;
        entityData.set(WIDE, route.width() == 3);
        entityData.set(THEME, route.theme().ordinal());
        entityData.set(FACING, route.facingForY(y).get2DDataValue());
        setPos(route.centerX(y), y - THICKNESS, route.centerZ(y));
    }

    static String call(ServerLevel level, BlockPos terminal, BlockState state, ServerPlayer operator) {
        Route route = Route.fromTerminal(level, terminal, state);
        if (route == null || !route.ready(level) || !route.deckChunkReady(level)) return "unavailable";
        List<SectLiftPlatform> decks = level.getEntitiesOfClass(SectLiftPlatform.class, route.shaft(),
            deck -> route.equals(deck.route));
        if (decks.size() > 1) return "unavailable";
        if (decks.isEmpty()) {
            if (!route.clear(level)) return "blocked";
            SectLiftPlatform deck = SectCourtContent.LIFT.get().create(level);
            if (deck == null) return "unavailable";
            deck.install(route, terminal.getY());
            if (!level.addFreshEntity(deck)) return "unavailable";
            route.openOnly(level, terminal.getY());
            return "arrived";
        }
        return decks.getFirst().request(level, terminal.getY(), operator);
    }

    private boolean onDeck(Player player) {
        return !player.isSpectator() && player.isAlive() && Math.abs(player.getY() - getBoundingBox().maxY) < .25
            && getBoundingBox().contains(player.getX(), getY() + .1, player.getZ());
    }

    private String request(ServerLevel level, int station, ServerPlayer operator) {
        if (isTravelling()) return "moving";
        int dock = (int) Math.round(getY() + THICKNESS);
        if (dock == station && !onDeck(operator)) return "arrived";
        if (!route.clear(level) || !route.gatewayClear(level, dock)) return "blocked";
        if(route.sloped()&&dock==station) {
            boardingTicks=LandmarkRuntime.liftDepartureTicks(level);
            if(boardingTicks>0){
                goal=route.other(dock);
                entityData.set(MOVING,true);
                return "moving";
            }
        }
        goal = dock == station ? route.other(dock) : station;
        entityData.set(MOVING, true);
        route.openOnly(level, Integer.MIN_VALUE);
        return "moving";
    }

    @Override public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        // Position packets arrive every tick. Rendering already interpolates between ticks;
        // another three ticks of smoothing would leave the local floor behind the server.
        nextPosition = new Vec3(x, y, z);
    }

    private boolean supported(LivingEntity body, double top, double nextTop) {
        if (!body.isAlive() || body.isSpectator() || body.noPhysics || body.isPassenger()) return false;
        if (level().isClientSide() && (!(body instanceof Player player) || !player.isLocalPlayer())) return false;
        if (body instanceof Player player && player.getAbilities().flying) return false;
        if (!body.onGround() && body.getDeltaMovement().y > 0) return false;
        double feet = body.getBoundingBox().minY;
        return feet >= top - CONTACT_EPSILON && feet <= Math.max(top, nextTop) + CONTACT_EPSILON;
    }

    /**
     * The client walked on a slightly older deck. Transfer that exact foot contact into the
     * current frame before vanilla checks the movement. Never adjust airborne moves, or a
     * step off the edge. The resulting move is still subject to the normal collision checks.
     */
    public static Vec3 groundShift(ServerPlayer player, ServerboundMovePlayerPacket packet) {
        if (!packet.hasPosition() || !packet.isOnGround() || player.isPassenger()
                || player.noPhysics || player.getAbilities().flying) return Vec3.ZERO;
        double y = packet.getY(player.getY());
        if (y == player.getY()) return Vec3.ZERO;
        AABB body = player.getBoundingBox();
        AABB reported = body.move(packet.getX(player.getX()) - player.getX(),
                y - player.getY() - CONTACT_EPSILON, packet.getZ(player.getZ()) - player.getZ());
        // Include the landing tick after a jump, when the server's previous feet were above the deck.
        var nearby = body.expandTowards(0, -CONTACT_TICKS * FAST_SPEED - 1, 0);
        for (var lift : player.serverLevel().getEntitiesOfClass(SectLiftPlatform.class, nearby)) {
            AABB current = lift.getBoundingBox();
            if (Math.abs(current.maxY - y) < CONTACT_EPSILON && current.intersects(reported))
                return new Vec3(0, current.maxY - y, 0);
            for (var surface : lift.recentSurfaces) {
                if (lift.tickCount - surface.tick() >= CONTACT_TICKS) break;
                AABB prior = surface.box();
                if (Math.abs(prior.maxY - y) < CONTACT_EPSILON && prior.intersects(reported)) {
                    return new Vec3(current.minX - prior.minX, current.maxY - y, current.minZ - prior.minZ);
                }
            }
        }
        return Vec3.ZERO;
    }

    private void moveDeck(double x, double y, double z) {
        AABB deck = getBoundingBox();
        if (!level().isClientSide()) {
            recentSurfaces.addFirst(new Surface(tickCount, deck));
            if (recentSurfaces.size() > CONTACT_TICKS) recentSurfaces.removeLast();
        }
        double dx = x - getX(), dz = z - getZ();
        double top = deck.maxY, nextTop = y + THICKNESS;
        var contact = deck.expandTowards(0, Math.max(0, nextTop - top) + .002, 0);
        var bodies = level().getEntitiesOfClass(LivingEntity.class, contact, body -> supported(body, top, nextTop));
        // Move the collider first so the old floor doesn't prevent downward travel. Only carry
        // bodies still touching the old surface; jumping and walking off need no detach state.
        setPos(x, y, z);
        for (var body : bodies) {
            var shift = new Vec3(dx, nextTop - body.getBoundingBox().minY, dz);
            body.move(MoverType.SHULKER, shift);
            if (Math.abs(body.getBoundingBox().minY - nextTop) > .001
                    || !body.getBoundingBox().intersects(getBoundingBox().expandTowards(0, .002, 0))) continue;
            body.verticalCollisionBelow = true;
            body.setOnGroundWithMovement(true, shift);
            body.resetFallDistance();
        }
    }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            if (nextPosition != null) {
                var next = nextPosition;
                nextPosition = null;
                if (distanceToSqr(next) < 4) moveDeck(next.x, next.y, next.z);
                else setPos(next);
            }
            return;
        }
        if (route == null) {
            discard();
            return;
        }
        if (!route.ready(level)) return;
        if (!isTravelling()) {
            if (tickCount == 1) route.openOnly(level, (int) Math.round(getY() + THICKNESS));
            return;
        }
        if(boardingTicks>0){
            if(--boardingTicks>0)return;
            int dock=(int)Math.round(getY()+THICKNESS);
            if(!route.clear(level)||!route.gatewayClear(level,dock)){
                entityData.set(MOVING,false);
                goal=dock;route.openOnly(level,dock);return;
            }
            route.openOnly(level,Integer.MIN_VALUE);
        }
        double target = goal - THICKNESS;
        double speed = route.speed();
        double step = Mth.clamp(target - getY(), -speed, speed);
        double nextY=getY()+step;
        double nextX=route.centerX(nextY+THICKNESS),nextZ=route.centerZ(nextY+THICKNESS);
        AABB proposed = getBoundingBox().move(nextX-getX(), step, nextZ-getZ()).deflate(.001, 0, .001).expandTowards(0, 2.05, 0);
        // A block placed after departure must stop the deck before it reaches riders.
        if (level.getBlockCollisions(this, proposed).iterator().hasNext()) return;
        moveDeck(nextX,nextY,nextZ);
        if (Math.abs(getY() - target) < .001) {
            setPos(route.centerX(goal),target,route.centerZ(goal));
            entityData.set(MOVING, false);
            entityData.set(FACING, route.facingForY(goal).get2DDataValue());
            route.openOnly(level, goal);
        }
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        if (route == null) return;
        tag.putLong("Lower", route.lower().asLong());
        tag.putInt("UpperY", route.upper().getY());
        tag.putLong("Upper",route.upper().asLong());
        tag.putString("Facing", route.lowerFacing().getName());
        tag.putString("UpperFacing",route.upperFacing().getName());
        tag.putBoolean("Wide", route.width() == 3);
        tag.putString("Theme", route.theme().getSerializedName());
        tag.putBoolean("Moving", isTravelling());
        tag.putInt("Goal", goal);
        tag.putInt("Boarding",boardingTicks);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        if (!tag.contains("Lower")) return;
        BlockPos lower = BlockPos.of(tag.getLong("Lower"));
        BlockPos upper=tag.contains("Upper")?BlockPos.of(tag.getLong("Upper")):lower.atY(tag.getInt("UpperY"));
        Direction facing = Direction.byName(tag.getString("Facing"));
        Direction upperFacing=tag.contains("UpperFacing")?Direction.byName(tag.getString("UpperFacing")):facing;
        goal = tag.getInt("Goal");
        if (facing == null || upperFacing==null || !facing.getAxis().isHorizontal() || !upperFacing.getAxis().isHorizontal()
            || upper.getY() - lower.getY() < 2 || upper.getY() - lower.getY() > MAX_RISE
            || Math.abs(upper.getX()-lower.getX())>16||Math.abs(upper.getZ()-lower.getZ())>16
            || (goal != upper.getY() && goal != lower.getY())) return;
        LiftTheme theme = LiftTheme.byName(tag.getString("Theme"));
        route = new Route(lower,upper,facing,upperFacing,tag.getBoolean("Wide") ? 3 : 2, theme);
        entityData.set(WIDE, route.width() == 3);
        entityData.set(THEME, theme.ordinal());
        entityData.set(FACING, route.facingForY(goal).get2DDataValue());
        entityData.set(MOVING, tag.getBoolean("Moving"));
        boardingTicks=Math.clamp(tag.getInt("Boarding"),0,200);
        double y = isTravelling()?Math.clamp(getY(),lower.getY()-THICKNESS,upper.getY()-THICKNESS):goal-THICKNESS;
        setPos(route.centerX(y+THICKNESS),y,route.centerZ(y+THICKNESS));
    }

    private record Route(BlockPos lower,BlockPos upper,Direction lowerFacing,Direction upperFacing,int width,LiftTheme theme) {
        static Route fromTerminal(ServerLevel level, BlockPos pos, BlockState state) {
            boolean top = state.getValue(LiftTerminalBlock.UPPER);
            boolean wide = state.getValue(LiftTerminalBlock.WIDE);
            Direction direction = state.getValue(LiftTerminalBlock.FACING);
            LiftTheme theme = state.getValue(LiftTerminalBlock.THEME);
            BlockPos partner=LandmarkRuntime.liftPartner(level,pos);
            if(partner!=null){
                if(!level.hasChunkAt(partner))return null;
                var other=level.getBlockState(partner);
                if(!other.is(SectCourtContent.LIFT_TERMINAL.get())||other.getValue(LiftTerminalBlock.UPPER)==top
                    ||other.getValue(LiftTerminalBlock.WIDE)!=wide
                    ||other.getValue(LiftTerminalBlock.THEME)!=theme)return null;
                Direction face=other.getValue(LiftTerminalBlock.FACING);
                return top?new Route(partner,pos,face,direction,wide?3:2,theme):
                    new Route(pos,partner,direction,face,wide?3:2,theme);
            }
            for (int n = 2; n <= MAX_RISE; n++) {
                BlockPos at = pos.offset(0, top ? -n : n, 0);
                if (level.isOutsideBuildHeight(at)) break;
                BlockState other = level.getBlockState(at);
                if (!other.is(SectCourtContent.LIFT_TERMINAL.get())) continue;
                if (!other.equals(state.setValue(LiftTerminalBlock.UPPER, !top))) return null;
                return new Route(top ? at : pos, top ? pos : at, direction,direction, wide ? 3 : 2, theme);
            }
            return null;
        }

        int rise() { return upper.getY() - lower.getY(); }
        double speed() { return rise() >= FAST_RISE_THRESHOLD ? FAST_SPEED : SPEED; }
        Direction facingForY(int y) { return y == upper.getY() ? upperFacing : lowerFacing; }

        BlockPos offset(BlockPos terminal, int forward, int sideways) {
            Direction facing=facing(terminal);
            return terminal.relative(facing, forward).relative(facing.getClockWise(), sideways);
        }

        Direction facing(BlockPos terminal){return terminal.equals(upper)?upperFacing:lowerFacing;}
        BlockPos corner(BlockPos terminal) { return offset(terminal,2,1); }
        BlockPos oppositeCorner(BlockPos terminal) { return offset(terminal,width+1,width); }
        boolean sloped(){return lower.getX()!=upper.getX()||lower.getZ()!=upper.getZ();}
        double t(double y){return Math.clamp((y-lower.getY())/(upper.getY()-lower.getY()),0.,1.);}
        private double axisX(BlockPos terminal){return (corner(terminal).getX()+oppositeCorner(terminal).getX()+1)*.5;}
        private double axisZ(BlockPos terminal){return (corner(terminal).getZ()+oppositeCorner(terminal).getZ()+1)*.5;}
        double centerX(double y) {return Mth.lerp(t(y),axisX(lower),axisX(upper));}
        double centerZ(double y) {return Mth.lerp(t(y),axisZ(lower),axisZ(upper));}

        int other(int y) { return y == lower.getY() ? upper.getY() : lower.getY(); }

        AABB shaft() {
            double radius = width * .5;
            return new AABB(Math.min(axisX(lower),axisX(upper))-radius,lower.getY()-1,
                Math.min(axisZ(lower),axisZ(upper))-radius,Math.max(axisX(lower),axisX(upper))+radius,
                upper.getY()+3,Math.max(axisZ(lower),axisZ(upper))+radius);
        }

        boolean deckChunkReady(ServerLevel level) {
            for(BlockPos dock:List.of(lower,upper)){
                BlockPos at=BlockPos.containing(axisX(dock),dock.getY(),axisZ(dock));
                if(!level.isPositionEntityTicking(at)||!level.areEntitiesLoaded(new ChunkPos(at).toLong()))return false;
            }
            return true;
        }

        boolean ready(ServerLevel level) {
            for (BlockPos terminal : List.of(lower, upper)) {
                if (!level.hasChunkAt(terminal)) return false;
                BlockState state = level.getBlockState(terminal);
                if (!state.is(SectCourtContent.LIFT_TERMINAL.get())
                    || state.getValue(LiftTerminalBlock.UPPER) != terminal.equals(upper)
                    || state.getValue(LiftTerminalBlock.WIDE) != (width == 3)
                    || state.getValue(LiftTerminalBlock.THEME) != theme
                    || state.getValue(LiftTerminalBlock.FACING) != facing(terminal)) return false;
                for (int n = 1; n <= width; n++) {
                    BlockPos gate = offset(terminal, 1, n);
                    if (!level.hasChunkAt(gate)) return false;
                    BlockState gateState = level.getBlockState(gate);
                    if (!gateState.is(SectCourtContent.LIFT_GATE.get()) ||
                        gateState.getValue(LiftGateBlock.FACING) != facing(terminal)) return false;
                }
            }
            AABB area=shaft();
            for(int x=Mth.floor(area.minX)>>4;x<=Mth.floor(area.maxX-.001)>>4;x++)
                for(int z=Mth.floor(area.minZ)>>4;z<=Mth.floor(area.maxZ-.001)>>4;z++)
                    if(!level.hasChunkAt(new BlockPos(x<<4,lower.getY(),z<<4)))return false;
            return true;
        }

        boolean clear(ServerLevel level) {
            if(sloped()){
                double r=width*.5-.009;
                for(double y=lower.getY();y<=upper.getY();y+=.25){
                    double x=centerX(y),z=centerZ(y);
                    if(level.getBlockCollisions(null,new AABB(x-r,y-THICKNESS,z-r,x+r,y+2.05,z+r))
                        .iterator().hasNext())return false;
                }
                return true;
            }
            for (BlockPos p : BlockPos.betweenClosed(corner(lower).atY(lower.getY() - 1), oppositeCorner(lower).atY(upper.getY() + 2))) {
                if (!level.hasChunkAt(p) || !level.isEmptyBlock(p)) return false;
            }
            return true;
        }

        boolean gatewayClear(ServerLevel level, int y) {
            BlockPos terminal = y==upper.getY()?upper:lower;
            for (int n = 1; n <= width; n++) {
                BlockPos gate = offset(terminal, 1, n);
                AABB gateSpace = new AABB(gate).expandTowards(0, .5, 0);
                if (!level.getEntitiesOfClass(LivingEntity.class, gateSpace,
                    entity -> entity.isAlive() && !entity.isSpectator()).isEmpty()) return false;
            }
            return true;
        }

        void openOnly(ServerLevel level, int y) {
            for (BlockPos terminal : List.of(lower, upper)) {
                for (int n = 1; n <= width; n++) {
                    BlockPos gate = offset(terminal, 1, n);
                    BlockState state = level.getBlockState(gate);
                    BlockState opened = state.setValue(LiftGateBlock.OPEN, terminal.getY() == y);
                    if (opened != state) level.setBlock(gate, opened, Block.UPDATE_CLIENTS);
                }
            }
        }
    }
}
