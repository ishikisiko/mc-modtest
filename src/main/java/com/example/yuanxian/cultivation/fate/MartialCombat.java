package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.definition.WeaponDefinition;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.combat.runtime.CombatDodgeService;
import com.example.yuanxian.combat.runtime.CombatHitResolver;
import com.example.yuanxian.combat.runtime.CombatImpact;
import com.example.yuanxian.combat.runtime.CombatTargets;
import com.example.yuanxian.combat.runtime.PoiseRules;
import com.example.yuanxian.combat.session.RealmArtCombat;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

final class MartialCombat {
    private MartialCombat() {}

    static boolean holding(LivingEntity actor, String family) {
        return CombatStyles.bundled().weapon(actor.getMainHandItem()).flatMap(WeaponDefinition::family)
                .filter(family::equals).isPresent();
    }

    static boolean valid(LivingEntity actor, Entity part) {
        return FateActors.valid(actor) && CombatTargets.owner(part) instanceof LivingEntity target
                && CombatHitResolver.legalTarget(actor, part, null) && CombatImpact.enemy(target, actor);
    }

    /** 自动迎击和范围伤害不拿路过的动物、村民或队友充数。 */
    static boolean enemy(LivingEntity actor, Entity part) {
        return CombatTargets.owner(part) instanceof LivingEntity target
                && (target instanceof Enemy || target instanceof ServerPlayer
                    || target instanceof Mob mob && mob.getTarget() == actor
                    || actor.getLastHurtByMob() == target || actor.getLastHurtMob() == target)
                && valid(actor, part);
    }

    static boolean boss(LivingEntity target) {
        return target.isMultipartEntity() || target instanceof net.minecraft.world.entity.boss.wither.WitherBoss
                || target instanceof net.minecraft.world.entity.monster.warden.Warden
                || PoiseRules.get().boss(EntityType.getKey(target.getType()));
    }

    static double displacement(LivingEntity actor, LivingEntity target, double distance) {
        return !boss(target) && RealmArtCombat.canDisplace(actor, target)
                ? distance * RealmArtCombat.displacementFactor(actor, target) * FateRuntime.groundKnockbackFactor(target) : 0;
    }

    static boolean strike(LivingEntity actor, Entity contact, double multiplier) {
        return strike(actor, contact, multiplier, Float.MAX_VALUE);
    }

    static boolean strike(LivingEntity actor, Entity contact, double multiplier, float limit) {
        if (!valid(actor, contact) || CombatDodgeService.isDodging((LivingEntity) CombatTargets.owner(contact))) return false;
        float damage = StatsRuntime.outgoing(actor, actor.getAttributeValue(Attributes.ATTACK_DAMAGE), multiplier);
        return CombatDamageService.martialHit(actor, contact, Math.min(limit, damage));
    }

    /** 由服务端碰撞解算实际行程。玩家需要同步这一帧的落点，不能只改实体坐标。 */
    static Vec3 move(LivingEntity body, Vec3 delta) {
        var box = body.getBoundingBox().expandTowards(delta);
        if (!body.level().hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ)) || !body.level().getWorldBorder().isWithinBounds(box))
            return Vec3.ZERO;
        Vec3 start = body.position();
        body.move(MoverType.SELF, delta);
        Vec3 actual = body.position().subtract(start);
        if (body instanceof ServerPlayer player && actual.lengthSqr() > 1e-6)
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        return actual;
    }

    static void particles(LivingEntity actor, ParticleOptions type, Vec3 point, int count, double size) {
        FateActors.level(actor).sendParticles(type, point.x, point.y, point.z, count, size, size, size, .01);
    }

    static void trail(LivingEntity actor, ParticleOptions type, Vec3 from, Vec3 to) {
        int n = Math.clamp((int) Math.ceil(from.distanceTo(to) * 3), 1, 32);
        for (int i = 0; i <= n; i++) particles(actor, type, from.lerp(to, (double) i / n), 1, .015);
    }
}
