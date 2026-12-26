package com.example.yuanxian.entity.beast;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

/** 命中由部位转交一次。已经收回或熄灭的部位不参与选中、格挡或命中排序。 */
public final class BossPart extends PartEntity<MultipartBossEntity> {
    private final EntityDimensions dimensions;
    private final int weakPoint;
    private boolean active;

    BossPart(MultipartBossEntity boss, float width, float height, int weakPoint) {
        super(boss);
        dimensions = EntityDimensions.scalable(width, height);
        this.weakPoint = weakPoint;
        refreshDimensions();
    }

    int weakPoint() { return weakPoint; }

    void place(Vec3 center) {
        setPos(center.x, center.y - dimensions.height() * .5, center.z);
        active = true;
    }

    void place(AABB bounds) {
        place(bounds.getCenter());
        setBoundingBox(bounds);
    }

    void hide() {
        active = false;
        setPos(getParent().position());
    }

    @Override public EntityDimensions getDimensions(Pose pose) { return dimensions; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean isPickable() { return active && getParent().isAlive(); }
    @Override public boolean isAttackable() { return isPickable() && getParent().isAttackable(); }
    @Override public boolean is(Entity other) { return other == this || other == getParent(); }
    @Override public boolean hurt(DamageSource source, float amount) {
        return isAttackable() && !isInvulnerableTo(source) && getParent().hurtAt(this, source, amount);
    }
}
