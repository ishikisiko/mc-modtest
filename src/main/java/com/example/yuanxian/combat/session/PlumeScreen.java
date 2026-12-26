package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatImpact;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.entity.beast.BeastGeometry;
import com.example.yuanxian.entity.beast.NascentRules;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** 翎扇留在原地。只拦截从外侧穿过这张屏的飞行攻击，使用法术屏障已有的相交判定。 */
public final class PlumeScreen {
    private record Wall(ServerPlayer player, ServerLevel level, Vec3 foot, Vec3 normal, long until) {
        boolean valid() {
            return player.isAlive() && !player.isRemoved() && player.level() == level && level.getGameTime() < until;
        }

        double crossing(LivingEntity source, Vec3 from, Vec3 to) {
            if (level != source.level() || !valid() || to.subtract(from).dot(normal) >= 0
                    || !CombatActors.mayHarm(source, player)) return Double.POSITIVE_INFINITY;
            var rules = NascentRules.get().artifacts();
            return GoldenCoreGeometry.screenCrossing(foot, normal, rules.screenHalfWidth() * 2,
                    rules.screenHeight(), from, to);
        }
    }

    private static final Map<UUID, Wall> WALLS = new HashMap<>();
    private PlumeScreen() {}

    public static boolean cast(ServerPlayer player) {
        var rules = NascentRules.get().artifacts();
        Vec3 normal = BeastGeometry.forward(player.getYRot());
        Vec3 at = player.position().add(normal.scale(rules.screenDistance()));
        if (!CombatTargetLock.clear(player, player.getEyePosition(), at.add(0, player.getEyeHeight(), 0))) return false;
        var wall = new Wall(player, player.serverLevel(), at, normal, player.level().getGameTime() + rules.screenDuration());
        WALLS.put(player.getUUID(), wall);
        draw(wall);
        return true;
    }

    public static void clear() { WALLS.clear(); }

    public static void tick(ServerTickEvent.Post event) {
        if (WALLS.isEmpty()) return;
        WALLS.values().removeIf(wall -> !wall.valid());
        if (event.getServer().getTickCount() % 4 == 0) WALLS.values().forEach(PlumeScreen::draw);
    }

    private static void draw(Wall wall) {
        var rules = NascentRules.get().artifacts();
        Vec3 side = GoldenCoreGeometry.lateral(wall.normal());
        for (int i = -3; i <= 3; i++) {
            var stem = wall.foot().add(side.scale(i * rules.screenHalfWidth() / 3));
            double height = rules.screenHeight() - Math.abs(i) * .16;
            wall.level().sendParticles(ParticleTypes.WAX_ON, stem.x, stem.y + height * .5, stem.z, 6, .06, height * .34, .06, 0);
            wall.level().sendParticles(ParticleTypes.GLOW, stem.x, stem.y + height, stem.z, 2, .07, .15, .07, 0);
        }
    }

    public static void projectile(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Projectile shot) || shot.level().isClientSide() || WALLS.isEmpty()
                || event.isCanceled() || !AscendantWards.ordinaryProjectile(shot)
                || !(shot.getOwner() instanceof LivingEntity enemy)) return;
        Vec3 from = shot.position();
        if (blocked(enemy, from, from.add(shot.getDeltaMovement()))) {
            shot.discard();
            event.setCanceled(true);
        }
    }

    public static void damage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide() || WALLS.isEmpty() || event.isCanceled()
                || !CombatImpact.projectile(event.getSource())
                || !(event.getSource().getEntity() instanceof LivingEntity enemy)) return;
        var source = event.getSource();
        Vec3 from = source instanceof CombatImpact.RangedMob shot ? shot.origin() : enemy.getEyePosition();
        if (blocked(enemy, from, event.getEntity().getBoundingBox().getCenter())) event.setCanceled(true);
    }

    private static boolean blocked(LivingEntity source, Vec3 from, Vec3 to) {
        double nearest = Double.POSITIVE_INFINITY;
        for (var wall : WALLS.values()) nearest = Math.min(nearest, wall.crossing(source, from, to));
        if (!Double.isFinite(nearest)) return false;
        var pos = from.lerp(to, nearest);
        if (!CombatTargetLock.clear(source, from, pos)) return false;
        var level = (ServerLevel) source.level();
        level.sendParticles(ParticleTypes.CRIT, pos.x, pos.y, pos.z, 9, .2, .2, .2, .1);
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, .9F, 1.3F);
        return true;
    }
}
