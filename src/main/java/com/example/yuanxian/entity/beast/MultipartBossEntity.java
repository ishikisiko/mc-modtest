package com.example.yuanxian.entity.beast;

import java.util.List;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** 实体 ID 连号留给身体和可分别命中的部件，服务端和客户端以相同顺序分配。 */
abstract class MultipartBossEntity extends BeastEntity {
    private BossPart[] parts;

    protected MultipartBossEntity(EntityType<? extends MultipartBossEntity> type, Level level) {
        super(type, level);
    }

    protected final void installParts(List<BossPart> bodies) {
        parts = bodies.toArray(BossPart[]::new);
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
    }

    @Override public void setId(int id) {
        super.setId(id);
        if (parts != null) for (int i = 0; i < parts.length; i++) parts[i].setId(id + i + 1);
    }

    @Override public boolean isMultipartEntity() { return parts != null; }
    @Override public BossPart[] getParts() { return parts; }
    @Override public boolean isPickable() { return false; }

    abstract boolean hurtAt(BossPart part, DamageSource source, float amount);
}
