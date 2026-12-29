package com.example.yuanxian.tempering;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 桶里看不见的坐具。不存档，没人坐就消失。 */
public final class TubSeat extends Entity {
    /** 坐姿的胯部离脚 0.7 格，压低后水面到胸口。 */
    private static final double HEIGHT = .3;
    private BlockPos tub = BlockPos.ZERO;

    public TubSeat(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    TubSeat(Level level, BlockPos tub, Vec3 center) {
        this(TubContent.SEAT.get(), level);
        this.tub = tub.immutable();
        setPos(center.x, center.y + HEIGHT, center.z);
    }

    BlockPos tub() { return tub; }

    @Override public void tick() {
        if (!level().isClientSide() && (getPassengers().isEmpty()
                || !(level().getBlockEntity(tub) instanceof TubBlockEntity bath) || !bath.busy())) {
            ejectPassengers();
            discard();
        }
    }

    /** 从桶边找一处能站的地方，四面都堵死就站在桶沿上。 */
    @Override public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        var look = rider.getDirection();
        for (var side : new net.minecraft.core.Direction[] {look, look.getClockWise(), look.getCounterClockWise(), look.getOpposite()}) {
            for (int shift : new int[] {0, -1}) {
                for (int up : new int[] {0, 1, -1}) {
                    var spot = BlockPos.containing(getX() + side.getStepX() * 1.5 + side.getClockWise().getStepX() * (shift + .5),
                            getY() + up, getZ() + side.getStepZ() * 1.5 + side.getClockWise().getStepZ() * (shift + .5));
                    var safe = DismountHelper.findSafeDismountLocation(rider.getType(), level(), spot, false);
                    if (safe != null) return safe;
                }
            }
        }
        return new Vec3(getX(), getY() - HEIGHT + 1.2, getZ());
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
