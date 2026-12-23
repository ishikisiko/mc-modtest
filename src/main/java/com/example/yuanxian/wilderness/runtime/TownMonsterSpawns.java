package com.example.yuanxian.wilderness.runtime;

import com.example.yuanxian.regiongen.BayTerracesLayout;
import com.example.yuanxian.regiongen.BayTerracesStructure;
import com.example.yuanxian.worldplan.runtime.WorldPlanRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;

/** Only intercept new automatic births. Saved entities, travellers and scripted encounters never need a join filter. */
final class TownMonsterSpawns {
    private TownMonsterSpawns() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, TownMonsterSpawns::placement);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, TownMonsterSpawns::position);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, TownMonsterSpawns::finalizeSpawn);
    }

    private static void placement(MobSpawnEvent.SpawnPlacementCheck event) {
        if (event.getPlacementCheckResult() && blocked(event.getLevel(), event.getPos(),
                event.getEntityType().getCategory(), event.getSpawnType())) {
            event.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
        }
    }

    // Spawners with custom rules can skip the placement predicate.
    private static void position(MobSpawnEvent.PositionCheck event) {
        if (blocked(event.getLevel(), event.getEntity().blockPosition(),
                event.getEntity().getType().getCategory(), event.getSpawnType())) {
            event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
        }
    }

    private static void finalizeSpawn(FinalizeSpawnEvent event) {
        if (blocked(event.getLevel(), event.getEntity().blockPosition(),
                event.getEntity().getType().getCategory(), event.getSpawnType())) {
            event.setSpawnCancelled(true);
            event.setCanceled(true);
        }
    }

    private static boolean blocked(ServerLevelAccessor world, BlockPos pos, MobCategory category, MobSpawnType reason) {
        if (category != MobCategory.MONSTER || !automatic(reason)) return false;
        var level = world.getLevel();
        if (!level.dimension().equals(Level.OVERWORLD)) return false;
        var generator = WorldPlanRuntime.generator(level).orElse(null);
        int x = pos.getX(), z = pos.getZ();
        if (generator != null) {
            var plan = generator.plan();
            if ((reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION)
                    && level.getServer().getWorldData().worldGenOptions().generateStructures()) {
                if (plan.onSectBuilding(x, pos.getY(), z)) return true;
                var site = generator.dungeons().at(pos);
                if (site != null) {
                    var local = site.local(pos);
                    if (site.form().rooms().stream().anyMatch(room -> room.contains(local,0))) return true;
                }
            }
            return plan.capitalAt(x, z).isPresent() || plan.settlementAt(x, z).isPresent();
        }

        // Ordinary overworld bays are centred on the start chunk's NW corner.
        // References already identify that chunk even when the start itself is unloaded.
        var chunk = world.getChunk(x >> 4, z >> 4, ChunkStatus.STRUCTURE_REFERENCES, false);
        if (chunk == null) return false;
        for (var entry : chunk.getAllReferences().entrySet()) {
            if (!(entry.getKey() instanceof BayTerracesStructure)) continue;
            int size = BayTerracesLayout.current().size;
            for (long reference : entry.getValue()) {
                var start = new ChunkPos(reference);
                int dx = x - start.getMinBlockX() + size / 2;
                int dz = z - start.getMinBlockZ() + size / 2;
                if (dx >= 0 && dx < size && dz >= 0 && dz < size) return true;
            }
        }
        return false;
    }

    private static boolean automatic(MobSpawnType reason) {
        return switch (reason) {
            case NATURAL, CHUNK_GENERATION, SPAWNER, TRIAL_SPAWNER, STRUCTURE, PATROL,
                    REINFORCEMENT, JOCKEY, MOB_SUMMONED, TRIGGERED, EVENT -> true;
            default -> false;
        };
    }
}
