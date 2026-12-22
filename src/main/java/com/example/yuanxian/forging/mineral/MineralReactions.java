package com.example.yuanxian.forging.mineral;

import com.example.yuanxian.forging.ForgingMinerals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.event.VanillaGameEvent;

public final class MineralReactions {
    private MineralReactions() {}

    public static void lightning(VanillaGameEvent event) {
        if (GameEvent.LIGHTNING_STRIKE.equals(event.getVanillaEvent()) && event.getLevel() instanceof ServerLevel level) {
            var caster = event.getCause() instanceof LightningBolt bolt ? bolt.getCause() : null;
            charge(level, BlockPos.containing(event.getEventPosition()), caster);
        }
    }

    /** A ground strike transforms the nearest sand blocks, never dropped items or unloaded chunks. */
    public static void charge(ServerLevel level, BlockPos origin, ServerPlayer caster) {
        var rules = MineralRules.get();
        int radius = rules.strike_radius();
        int converted = 0;
        for (var pos : BlockPos.withinManhattan(origin, radius, radius, radius)) {
            if (pos.distSqr(origin) > radius * radius || level.isOutsideBuildHeight(pos)
                    || !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || !level.getBlockState(pos).is(ForgingMinerals.THUNDER_SAND.get())) continue;
            if (caster != null && (!caster.mayBuild() || !level.mayInteract(caster, pos))) continue;
            if (!level.setBlockAndUpdate(pos, ForgingMinerals.THUNDER_CRYSTAL.get().defaultBlockState())) continue;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5,
                    7, .35, .12, .35, .03);
            if (++converted >= rules.strike_limit()) break;
        }
    }
}
