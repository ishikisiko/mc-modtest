package com.example.yuanxian.worldplan.runtime;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.region.runtime.RegionRuntimeState;
import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.WorldPlanExporter;
import com.example.yuanxian.worldplan.wonder.FieldArenaEncounter;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

/** No global plan: each generator owns its seed and frozen rules. */
public final class WorldPlanRuntime {
    private static final Logger LOG=LoggerFactory.getLogger(WorldPlanRuntime.class);
    private static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS=DeferredRegister.create(Registries.CHUNK_GENERATOR,YuanxianMod.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends BiomeSource>> SOURCES=DeferredRegister.create(Registries.BIOME_SOURCE,YuanxianMod.MOD_ID);
    static{
        GENERATORS.register("planned_v11",()->PlannedChunkGenerator.CODEC_V11);
        SOURCES.register("planned_source_v11",()->PlannedBiomeSource.CODEC_V11);
    }
    private WorldPlanRuntime() {}
    public static void register(IEventBus bus){
        com.example.yuanxian.worldplan.roads.RoadRuntime.register();
        GENERATORS.register(bus);SOURCES.register(bus);NeoForge.EVENT_BUS.addListener(WorldPlanRuntime::createSpawn);
        NeoForge.EVENT_BUS.addListener(com.example.yuanxian.worldplan.wonder.LotusArenaEncounter::tick);
        NeoForge.EVENT_BUS.addListener(FieldArenaEncounter::tick);
        com.example.yuanxian.wilderness.arena.ArenaRuntime.register();
        NeoForge.EVENT_BUS.addListener(FieldArenaEncounter::useSluice);
        NeoForge.EVENT_BUS.addListener(com.example.yuanxian.wilderness.landmark.LandmarkRuntime::use);
        NeoForge.EVENT_BUS.addListener(com.example.yuanxian.wilderness.landmark.LandmarkRuntime::tick);
        NeoForge.EVENT_BUS.addListener(WorldPlanRuntime::started);NeoForge.EVENT_BUS.addListener(WorldPlanCommands::register);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent e)->{WorldAtlasCache.clear();CapitalGamePlacement.clear();});
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.AddReloadListenerEvent e)->CapitalGamePlacement.clear());
    }
    public static Optional<PlannedChunkGenerator> generator(ServerLevel level){
        return level.dimension().equals(Level.OVERWORLD)&&level.getChunkSource().getGenerator() instanceof PlannedChunkGenerator g?Optional.of(g):Optional.empty();
    }
    public static Optional<WorldPlan.Context> context(ServerLevel level,int x,int z){return generator(level).map(g->g.sample(x,z));}
    public static boolean inStarterMineCave(ServerLevelAccessor world,BlockPos pos){
        var level=world.getLevel();
        if(!level.getServer().getWorldData().worldGenOptions().generateStructures())return false;
        var generator=generator(level).orElse(null);
        return generator!=null&&generator.starterMine().containsCaveAir(pos,
            ()->world.getChunk(pos.getX()>>4,pos.getZ()>>4,ChunkStatus.STRUCTURE_REFERENCES,false));
    }
    public static Path directory(ServerLevel level){return level.getServer().getWorldPath(LevelResource.ROOT).resolve("data/yuanxian/worldplan");}
    public static void export(ServerLevel level,int resolution)throws IOException{
        export(level,resolution,false);
    }
    private static boolean export(ServerLevel level,int resolution,boolean reuse)throws IOException{
        var generator = generator(level).orElseThrow(() -> new IllegalArgumentException("Not a cultivation world"));
        WorldPlan plan = generator.plan();
        return WorldPlanExporter.exportForServer(plan,directory(level),resolution,plan.rules().coreRadius+2*plan.rules().coreBlend,
                generator::sample,generator.dungeons().manifest(plan,level.getServer().getWorldData().worldGenOptions().generateStructures()),
                generator.surfaceFingerprint(),reuse);
    }
    private static void createSpawn(LevelEvent.CreateSpawnPosition event){
        if(!(event.getLevel() instanceof ServerLevel level))return;
        generator(level).ifPresent(g->{var spawn=g.plan().spawn();BlockPos at=new BlockPos(spawn.x(),spawn.y(),spawn.z());
            level.setDefaultSpawnPos(at,0);RegionRuntimeState.get(level).markSpawnBound(spawn.regionId(),at);
            if(g.rules().clearSpawnCanopy()){
                var radius=level.getGameRules().getRule(GameRules.RULE_SPAWN_RADIUS);
                radius.set(Math.min(radius.get(),g.rules().spawnPadRadius),level.getServer());
            }
            // First creation only; restarts and custom administrator spawns are never overwritten.
            event.setCanceled(true);
        });
    }
    /** Retain the authored street Y. Vanilla's heightmap search can pick a nearby roof. */
    public static BlockPos streetSpawn(ServerLevel level, ServerPlayer player, BlockPos requested) {
        var generator = generator(level).orElse(null);
        if (generator == null || !requested.equals(level.getSharedSpawnPos())) return null;
        var spawn = generator.plan().spawn();
        if (requested.getX()!=spawn.x() || requested.getY()!=spawn.y() || requested.getZ()!=spawn.z()) return null;
        var dimensions = player.getDimensions(Pose.STANDING);
        for (int r=0;r<=2;r++) for (int dz=-r;dz<=r;dz++) for (int dx=-r;dx<=r;dx++) {
            if (Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
            var at = requested.offset(dx,0,dz);
            var floor = at.below();
            var base = level.getBlockState(floor);
            var box = dimensions.makeBoundingBox(at.getBottomCenter());
            if (base.isFaceSturdy(level,floor,Direction.UP) && level.getFluidState(floor).isEmpty()
                    && level.isEmptyBlock(at) && level.isEmptyBlock(at.above())
                    && level.getWorldBorder().isWithinBounds(box) && level.noCollision(player,box)) return at;
        }
        return null;
    }
    private static void started(ServerStartedEvent event){
        ServerLevel level=event.getServer().overworld();generator(level).ifPresent(g->{
            try{
                if (export(level,256,true)) LOG.info("Worldplan {} exported to {}",g.plan().fingerprint(),directory(level));
                else LOG.info("复用已导出的修仙大陆舆图 {}",g.plan().fingerprint());
            }
            catch(IOException failure){LOG.error("Worldplan atlas export failed; terrain plan remains active",failure);}
        });
    }
}
