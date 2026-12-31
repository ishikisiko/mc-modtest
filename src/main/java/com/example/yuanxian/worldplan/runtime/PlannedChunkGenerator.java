package com.example.yuanxian.worldplan.runtime;

import com.example.yuanxian.worldplan.WorldPlan;
import com.example.yuanxian.worldplan.WorldPlan.RejectedSectSite;
import com.example.yuanxian.worldplan.WorldPlanRules;
import com.example.yuanxian.worldplan.FrozenRulesEncoding;
import com.example.yuanxian.worldplan.FieldBiomeRules.Kind;
import com.example.yuanxian.worldplan.FieldBiomeLayout;
import com.example.yuanxian.worldplan.wonder.FieldEncounterSites;
import com.example.yuanxian.worldplan.wonder.FieldEncounterSites.Site;
import com.example.yuanxian.worldplan.roads.RoadLayout;
import com.example.yuanxian.worldplan.roads.RoadGeneration;
import com.example.yuanxian.worldplan.roads.RoadChunkPlacement;
import com.example.yuanxian.worldplan.mine.CavernSite;
import com.example.yuanxian.worldplan.mine.StarterMineGeneration;
import com.example.yuanxian.worldplan.mine.StarterMineGeneration.Shortfall;
import com.example.yuanxian.worldplan.mine.StarterMineLayout;
import com.example.yuanxian.worldplan.mine.StarterMinePlacement;
import com.example.yuanxian.worldplan.mine.StarterMineCaveCarver;
import com.example.yuanxian.worldplan.mine.RegionalMineSite;
import com.example.yuanxian.worldplan.wonder.LotusMountain;
import com.example.yuanxian.worldplan.wonder.FoldedRidge;
import com.example.yuanxian.worldplan.wonder.HeavenStairPlacement;
import com.example.yuanxian.wilderness.landmark.LandmarkLayout;
import com.example.yuanxian.wilderness.arena.ArenaLayout;
import com.example.yuanxian.wilderness.arena.ArenaPlacement;
import com.example.yuanxian.wilderness.arena.ArenaPlanner;
import com.example.yuanxian.wilderness.landmark.LandmarkPlacement;
import com.example.yuanxian.wilderness.dungeon.DungeonLayout;
import com.example.yuanxian.wilderness.dungeon.DungeonPlacement;
import com.example.yuanxian.wilderness.dungeon.DungeonPlanner;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Opt-in world type. Every write belongs to the current chunk; frozen rules live in level.dat. */
public final class PlannedChunkGenerator extends ChunkGenerator {
    private static final Codec<RejectedSectSite> REJECTED_SITE_CODEC=RecordCodecBuilder.create(i->i.group(
        Codec.STRING.fieldOf("site").forGetter(RejectedSectSite::id),
        Codec.INT.fieldOf("x").forGetter(RejectedSectSite::x),
        Codec.INT.fieldOf("z").forGetter(RejectedSectSite::z)
    ).apply(i,RejectedSectSite::new));
    public static final MapCodec<PlannedChunkGenerator> CODEC_V11=createCodec(WorldPlanRules.V11_ALGORITHM);
    private static MapCodec<PlannedChunkGenerator> createCodec(String algorithm){return RecordCodecBuilder.mapCodec(i->i.group(
        BiomeSource.CODEC.fieldOf("biome_source").forGetter(g->g.originalSource),
        Biome.CODEC.fieldOf("folded_ridge_biome").forGetter(g->g.foldedRidgeBiome),
        Codec.unboundedMap(Codec.STRING, Biome.CODEC).optionalFieldOf("field_biomes", Map.of()).forGetter(g->g.fieldBiomes),
        NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(g->g.settings),
        Codec.STRING.fieldOf("rules").forGetter(g->WorldPlanRules.compressed(g.rules.algorithm) ? FrozenRulesEncoding.encode(g.rules.json()) : g.rules.json()),
        Codec.STRING.optionalFieldOf("plan_hash","").forGetter(PlannedChunkGenerator::savedFingerprint),
        REJECTED_SITE_CODEC.listOf().optionalFieldOf("rejected_sect_sites",List.of()).forGetter(g->g.rejectedSectSites),
        RoadLayout.CODEC.optionalFieldOf("roads").forGetter(g->g.roads.snapshot()),
        StarterMineGeneration.CODEC.optionalFieldOf("starter_mine").forGetter(g->g.starterMine.snapshot()),
        RegionalMineSite.CODEC.listOf().optionalFieldOf("regional_mines").forGetter(g->g.starterMine.regionalSnapshot()),
        CavernSite.Selection.CODEC.optionalFieldOf("cavern_mine").forGetter(g -> g.starterMine.cavernSnapshot()),
        StrongholdCache.Snapshot.CODEC.lenientOptionalFieldOf("stronghold_rings").forGetter(g -> g.plannedSource.strongholds().snapshot()),
        RegistryOps.retrieveGetter(Registries.NOISE)
    ).apply(i,(source,ridgeBiome,fieldBiomes,settings,json,hash,rejected,roads,mine,regional,cavern,rings,noises)->{
        WorldPlanRules rules=new WorldPlanRules(WorldPlanRules.compressed(algorithm) ? FrozenRulesEncoding.decode(json) : json);
        if(!algorithm.equals(rules.algorithm))throw new IllegalArgumentException("Generator type must match frozen algorithm");
        var planned = new PlannedBiomeSource(source,ridgeBiome,fieldBiomes,rules);
        planned.strongholds().restore(rings);
        return new PlannedChunkGenerator(planned,source,ridgeBiome,fieldBiomes,settings,rules,hash,rejected,noises,roads,mine,regional,cavern);
    }));}
    private final BiomeSource originalSource;
    private final Holder<Biome> foldedRidgeBiome;
    private final Map<String, Holder<Biome>> fieldBiomes;
    private final Holder<NoiseGeneratorSettings> settings;
    private final HolderGetter<NormalNoise.NoiseParameters> noises;
    private volatile WorldPlanRules rules;
    private final String expectedFingerprint;
    private volatile List<RejectedSectSite> rejectedSectSites;
    private final PlannedBiomeSource plannedSource;
    private final NoiseBasedChunkGenerator terrain;
    private volatile Map<TreeConfiguration, String> treeKinds;
    private volatile WorldPlan plan;
    private String surfaceFingerprint;
    private volatile RandomState terrainState;
    private final RoadGeneration roads;
    private final StarterMineGeneration starterMine;
    private com.example.yuanxian.wilderness.habitat.HabitatLayout habitats;
    private LandmarkLayout landmarks=LandmarkLayout.empty();
    private ArenaLayout arenas=ArenaLayout.empty();
    private DungeonLayout dungeons=DungeonLayout.empty();
    private LotusMountain lotusMountain;
    private FoldedRidge foldedRidge;
    private Map<Kind, Site> fieldSites = Map.of();
    private FieldBiomeLayout fieldLayout;
    private PlannedChunkGenerator(PlannedBiomeSource planned,BiomeSource source,Holder<Biome> ridgeBiome, Map<String, Holder<Biome>> fieldBiomes, Holder<NoiseGeneratorSettings> settings,WorldPlanRules rules,String expectedFingerprint,List<RejectedSectSite> rejected,HolderGetter<NormalNoise.NoiseParameters> noises,Optional<RoadLayout> cachedRoads,Optional<Either<StarterMineLayout,Shortfall>> cachedMine,Optional<List<RegionalMineSite>> cachedRegional, Optional<CavernSite.Selection> cavern){
        super(planned);originalSource=source;foldedRidgeBiome=ridgeBiome;plannedSource=planned;this.settings=settings;this.rules=rules;this.expectedFingerprint=expectedFingerprint;this.noises=noises;
        this.fieldBiomes=Map.copyOf(fieldBiomes);
        rejectedSectSites=List.copyOf(rejected);
        // Holder values are deliberately not accessed during registry decoding.
        terrain=new NoiseBasedChunkGenerator(planned,settings);
        roads=new RoadGeneration(cachedRoads);
        starterMine=new StarterMineGeneration(cachedMine,cachedRegional,cavern);
    }
    @Override protected MapCodec<? extends ChunkGenerator> codec(){return CODEC_V11;}
    public WorldPlan plan(){WorldPlan p=plan;if(p==null)throw new IllegalStateException("Worldplan requested before createState seed binding");return p;}
    public WorldPlanRules rules(){return rules;}
    String treeKind(WorldGenLevel level, TreeConfiguration config) {
        var kinds = treeKinds;
        if (kinds == null) treeKinds = kinds = TreeForms.get().bind(level.registryAccess());
        return kinds.get(config);
    }
    String surfaceFingerprint() { return surfaceFingerprint; }
    public RoadGeneration roads(){return roads;}
    public StarterMineGeneration starterMine(){return starterMine;}
    public com.example.yuanxian.wilderness.habitat.HabitatLayout habitats(){if(habitats==null)throw new IllegalStateException("生态规划尚未就绪");return habitats;}
    public LandmarkLayout landmarks(){return landmarks;}
    public ArenaLayout arenas(){return arenas;}
    public DungeonLayout dungeons(){return dungeons;}
    public Optional<LotusMountain> lotusMountain(){return Optional.ofNullable(lotusMountain);}
    public boolean reservedByLotusMountain(int x,int y,int z){return lotusMountain!=null&&lotusMountain.reserved(x,y,z);}
    public Optional<FoldedRidge> foldedRidge(){return Optional.ofNullable(foldedRidge);}
    public Map<Kind, Site> fieldSites(){return fieldSites;}
    public FieldBiomeLayout fieldLayout(){return fieldLayout;}
    public WorldPlan.Context sample(int x, int z) {
        var base = plan().sample(x,z);
        return fieldLayout == null ? base : fieldLayout.apply(base,x,z);
    }
    public int fieldSurfaceY(int x,int z) {
        return fieldLayout == null ? plan().surfaceY(x,z) : fieldLayout.height(x,z);
    }
    public boolean reservedByFoldedRidge(int x,int y,int z){return foldedRidge!=null&&foldedRidge.reserved(x,y,z);}
    public RandomState terrainState(){RandomState state=terrainState;if(state==null)throw new IllegalStateException("Worldplan noise requested before createState");return state;}
    private String savedFingerprint(){return plan==null?expectedFingerprint:plan.fingerprint();}
    @Override public synchronized ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures,RandomState ignored,long seed){
        if(plan!=null&&plan.seed()!=seed)throw new IllegalStateException("Cannot share a bound worldplan generator across different seeds");
        if(plan==null){
            if(expectedFingerprint.isEmpty())rules=FoundingSiteConfig.freeze(rules);
            org.slf4j.LoggerFactory.getLogger(PlannedChunkGenerator.class).info(
                "修仙世界生成输入 seed={}，algorithm={}，rules={}",seed,rules.algorithm,rules.fingerprint());
            if(settings.value().seaLevel()!=rules.seaLevel)throw new IllegalArgumentException("Worldplan sea level must match noise settings");
            // ChunkMap supplies dummy noise for custom generators; build the real settings-backed state.
            RandomState state=RandomState.create(settings.value(),noises,seed);
            // 全网校验完成后才允许创建区块，避免在半张布局上开始写入世界。
            WorldPlan p;
            try {
                if(rules.sectPlacement!=null&&expectedFingerprint.isEmpty()){
                    if(!rejectedSectSites.isEmpty())throw new IllegalArgumentException("未生成的世界不能带有宗门重选记录");
                    var selected=roads.selectCompact(seed,rules);
                    p=selected.world();
                    roads.bind(p,selected.roads());
                    rejectedSectSites=selected.rejectedSites();
                }else{
                    p=new WorldPlan(seed,rules,rejectedSectSites);
                    if(!expectedFingerprint.isEmpty()&&!expectedFingerprint.equals(p.fingerprint()))throw new IllegalStateException("Saved worldplan fingerprint mismatch; refusing to move existing geography. Restore the matching rules/algorithm version.");
                    roads.bind(p);
                }
                plannedSource.bind(p,state.sampler());
                var roadLayout=roads.await();
                starterMine.bind(p,roadLayout);
                var heightRange=LevelHeightAccessor.create(getMinY(),getGenDepth());
                starterMine.bindRegional(roadLayout,(x,z)->baseColumn(p,x,z,heightRange,state));
                starterMine.bindCavern(roadLayout, terrain, state, UnexploredChunks.overworld());
                habitats=com.example.yuanxian.wilderness.habitat.HabitatLayout.plan(p,roadLayout,starterMine);
                lotusMountain=LotusMountain.plan(p,roadLayout,roads.rules(),starterMine,habitats,
                    heightRange.getMinBuildHeight(),heightRange.getMaxBuildHeight()).orElse(null);
                if(lotusMountain==null)org.slf4j.LoggerFactory.getLogger(PlannedChunkGenerator.class)
                    .warn("东荒未找到石莲山落点，seed={}",seed);
                foldedRidge=FoldedRidge.plan(p,roadLayout,roads.rules(),starterMine,habitats,lotusMountain,
                    heightRange.getMinBuildHeight(),heightRange.getMaxBuildHeight()).orElse(null);
                plannedSource.bindFoldedRidge(foldedRidge);
                if(foldedRidge==null)org.slf4j.LoggerFactory.getLogger(PlannedChunkGenerator.class)
                    .warn("灵岳未找到折山岭落点，seed={}",seed);
                fieldLayout = rules.fieldBiomes == null ? null : new FieldBiomeLayout(p,roadLayout,starterMine,habitats);
                fieldSites = FieldEncounterSites.plan(fieldLayout,roadLayout,roads.rules(),starterMine,habitats,lotusMountain,foldedRidge,
                        heightRange.getMinBuildHeight(),heightRange.getMaxBuildHeight());
                if (fieldLayout != null) {
                    fieldLayout = fieldLayout.withProvincial(List.copyOf(fieldSites.values()), lotusMountain, foldedRidge);
                    if (rules.provincialBiomes != null) {
                        var selected = fieldLayout.provincialSites();
                        var log = org.slf4j.LoggerFactory.getLogger(PlannedChunkGenerator.class);
                        for (var site : selected) log.info("州域群系 {}，中心 [{},{}]", site.profile().biome(), site.x(), site.z());
                        if (selected.size() < rules.provincialBiomes.profiles.size() * rules.provincialBiomes.sitesPerBiome)
                            log.warn("部分州域群系未找到完整落点，世界种子 {}", seed);
                    }
                }
                plannedSource.bindFields(fieldLayout);
                surfaceFingerprint = WorldPlanRules.sha256(p.fingerprint() + ":" + roadLayout.hash() + ":"
                        + starterMine.layout().map(mine -> mine.hash).orElse("") + ":"
                        + starterMine.regional().stream().map(site -> site.surface().hash).toList() + ":"
                        + starterMine.cavernSnapshot().orElseThrow().hash());
                plannedSource.strongholds().bind(surfaceFingerprint, originalSource, settings.value());
                landmarks=LandmarkLayout.plan(p,fieldLayout,roadLayout,roads.rules(),starterMine,habitats,
                    lotusMountain,foldedRidge,List.copyOf(fieldSites.values()),
                    heightRange.getMinBuildHeight(),heightRange.getMaxBuildHeight());
                var dungeonPlanner=new DungeonPlanner(p,fieldLayout,roadLayout,starterMine,habitats,lotusMountain,
                        foldedRidge,List.copyOf(fieldSites.values()),landmarks,
                        heightRange.getMinBuildHeight(),heightRange.getMaxBuildHeight());
                dungeons=dungeonPlanner.plan();
                if (fieldLayout != null) arenas=new ArenaPlanner(fieldLayout,dungeonPlanner,dungeons).plan();
                if (rules.fieldBiomes != null) for (var domain : rules.fieldBiomes.domains) {
                    var site=fieldSites.get(domain.kind());
                    if(site==null)org.slf4j.LoggerFactory.getLogger(PlannedChunkGenerator.class)
                            .warn("{}未找到首领落点，seed={}",domain.biome(),seed);
                    else org.slf4j.LoggerFactory.getLogger(PlannedChunkGenerator.class)
                            .info("{}首领落点 {}，连通干地 {} 格",domain.biome(),site.home(),site.dryArea());
                }
            }
            catch(RuntimeException failure){roads.close();throw failure;}
            terrainState=state;
            plan=p;
        }
        return super.createState(structures,terrainState(),seed);
    }
    @Override public CompletableFuture<ChunkAccess> createBiomes(RandomState ignored,Blender blender,StructureManager structures,ChunkAccess chunk){return terrain.createBiomes(terrainState(),blender,structures,chunk);}
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender,RandomState ignored,StructureManager structures,ChunkAccess chunk){
        return terrain.fillFromNoise(blender,terrainState(),structures,chunk).thenApply(result->{shapeSurface(result);return result;});
    }
    private void shapeSurface(ChunkAccess chunk){
        BlockPos.MutableBlockPos at=new BlockPos.MutableBlockPos();
        for(int z=0;z<16;z++)for(int x=0;x<16;x++){
            int wx=chunk.getPos().getMinBlockX()+x,wz=chunk.getPos().getMinBlockZ()+z;
            var field = fieldLayout == null ? null : fieldLayout.surface(wx, wz);
            int target=field==null?plan().surfaceY(wx,wz):field.height(),nativeFloor=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z)+1;
            int liquid = field == null ? rules.seaLevel : field.liquidY();
            var fluid = field != null && field.lava() ? Blocks.LAVA.defaultBlockState() : Blocks.WATER.defaultBlockState();
            int sourceTop=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z)+1;
            int low=Math.max(chunk.getMinBuildHeight(),Math.min(target,nativeFloor)-rules.surfaceSeal);
            int high=Math.min(chunk.getMaxBuildHeight(),Math.max(Math.max(target,sourceTop),liquid));
            for(int y=low;y<high;y++){at.set(wx,y,wz);BlockState before=chunk.getBlockState(at),after=columnBlock(before,y,target,nativeFloor,liquid,fluid);if(before!=after)chunk.setBlockState(at,after,false);}
        }
        Heightmap.primeHeightmaps(chunk,EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG,Heightmap.Types.OCEAN_FLOOR_WG));
    }
    private BlockState columnBlock(BlockState original,int y,int target,int nativeFloor,int liquid,BlockState fluid){
        if(y>=target)return y<liquid?(y<rules.seaLevel?Blocks.WATER.defaultBlockState():fluid):Blocks.AIR.defaultBlockState();
        if(y>=target-rules.surfaceSeal||y>=nativeFloor-rules.surfaceSeal)return Blocks.STONE.defaultBlockState();return original;
    }
    @Override public void buildSurface(WorldGenRegion region,StructureManager structures,RandomState ignored,ChunkAccess chunk){
        terrain.buildSurface(region,structures,terrainState(),chunk);
        FieldBiomeSurface.apply(fieldLayout,chunk);
        CapitalGamePlacement.surface(plan(),chunk);
        if(region.getLevel().getServer().getWorldData().worldGenOptions().generateStructures())StarterMinePlacement.surface(plan(),starterMine,roads.await(),region,chunk);
    }
    @Override public void applyCarvers(WorldGenRegion region,long seed,RandomState ignored,BiomeManager biomes,StructureManager structures,ChunkAccess chunk,GenerationStep.Carving step){
        var pos = chunk.getPos();
        if (!plan().intersectsCity(pos.getMinBlockX(), pos.getMinBlockZ(), pos.getMaxBlockX(), pos.getMaxBlockZ())
                && !plan().intersectsBuiltSects(pos.getMinBlockX(), pos.getMinBlockZ(), pos.getMaxBlockX(), pos.getMaxBlockZ())
                && !HeavenStairPlacement.touches(plan().heavenStair().orElse(null), chunk)) {
            if (fieldLayout != null && rules.provincialBiomes != null && chunk instanceof ProtoChunk proto) {
                FieldBiomeSurface.protectWater(fieldLayout, pos.getMinBlockX(), pos.getMinBlockZ(),
                        chunk.getMinBuildHeight(), chunk.getMaxBuildHeight(), proto.getOrCreateCarvingMask(step));
            }
            terrain.applyCarvers(region, seed, terrainState(), biomes, structures, chunk, step);
        }
        if(step==GenerationStep.Carving.AIR)PlannedSectPlacement.carve(plan(),chunk);
        if(step==GenerationStep.Carving.AIR&&region.getLevel().getServer().getWorldData().worldGenOptions().generateStructures()){
            PlannedSettlement.prepareTerrain(plan(),region,chunk,this);
            StarterMineCaveCarver.carve(plan(),starterMine,chunk);
            ArenaPlacement.grade(arenas,fieldLayout,chunk);
        }
        if(step==GenerationStep.Carving.AIR&&lotusMountain!=null)lotusMountain.place(chunk);
        if(step==GenerationStep.Carving.AIR&&foldedRidge!=null)foldedRidge.place(chunk);
    }
    @Override public void createStructures(RegistryAccess registries,ChunkGeneratorStructureState state,StructureManager manager,ChunkAccess chunk,StructureTemplateManager templates){
        super.createStructures(registries,state,manager,chunk,templates);
        for(var entry:new ArrayList<>(chunk.getAllStarts().entrySet())){
            StructureStart start=entry.getValue();if(!start.isValid())continue;BoundingBox box=start.getBoundingBox();
            String id=registries.registryOrThrow(Registries.STRUCTURE).getKey(entry.getKey()).toString();
            boolean blocked=plan().intersectsCity(box.minX(),box.minZ(),box.maxX(),box.maxZ())||plan().intersectsSettlements(box.minX(),box.minZ(),box.maxX(),box.maxZ())||plan().intersectsSects(box.minX(),box.minZ(),box.maxX(),box.maxZ())||!plan().allowsStructure(id,chunk.getPos().getMiddleBlockX(),chunk.getPos().getMiddleBlockZ());
            if(!blocked&&lotusMountain!=null)blocked=lotusMountain.intersects(box.minX(),box.minZ(),box.maxX(),box.maxZ());
            if(!blocked&&foldedRidge!=null)blocked=foldedRidge.intersects(box.minX(),box.minZ(),box.maxX(),box.maxZ());
            if(!blocked)blocked=fieldSites.values().stream().anyMatch(site->
                    site.bounds().intersects(box.minX(),box.minZ(),box.maxX(),box.maxZ()));
            if(!blocked)for(var piece:start.getPieces()){var bounds=piece.getBoundingBox();if(roads.await().intersects(plan(),roads.rules(),bounds.minX(),bounds.minY(),bounds.minZ(),bounds.maxX(),bounds.maxY(),bounds.maxZ())){blocked=true;break;}}
            if(!blocked)for(var piece:start.getPieces()){var bounds=piece.getBoundingBox();if(starterMine.intersects(bounds.minX(),bounds.minY(),bounds.minZ(),bounds.maxX(),bounds.maxY(),bounds.maxZ())){blocked=true;break;}}
            if(!blocked)blocked=arenas.intersects(box);
            if(!blocked)blocked=dungeons.intersects(box.minX(),box.minY(),box.minZ(),box.maxX(),box.maxY(),box.maxZ());
            if(!blocked)for(var piece:start.getPieces()){var bounds=piece.getBoundingBox();if(landmarks.intersects(bounds.minX(),bounds.minY(),bounds.minZ(),bounds.maxX(),bounds.maxY(),bounds.maxZ())){blocked=true;break;}}
            if(blocked)chunk.setStartForStructure(entry.getKey(),StructureStart.INVALID_START);
        }
    }
    @Override public void applyBiomeDecoration(WorldGenLevel level,ChunkAccess chunk,StructureManager structures){
        // Scoped to this generation thread; ordinary player/world edits remain unrestricted.
        boolean structuresEnabled=level.getLevel().getServer().getWorldData().worldGenOptions().generateStructures();
        // Carvers have finished; roads now own their columns before structures and plants decorate them.
        if(structuresEnabled)RoadChunkPlacement.place(plan(),roads,chunk);
        try(var decoration=WorldPlanGuard.decorating(plan(),structuresEnabled?roads:null,structuresEnabled?starterMine:null,
                lotusMountain,foldedRidge,structuresEnabled?landmarks:null,structuresEnabled?dungeons:null,structuresEnabled?arenas:null)){
            super.applyBiomeDecoration(level,chunk,structures);
            FieldBiomeSurface.placeMarkers(fieldSites.values(),chunk);
            HeavenStairPlacement.place(plan().heavenStair().orElse(null),level,chunk,this);
            if(structuresEnabled){
                PlannedCity.placeSlice(plan(),level,chunk);
                CapitalGamePlacement.placeSlice(plan(),level,chunk);
                PlannedSettlement.placeSlice(plan(),level,chunk);
                PlannedQianzhen.placeSlice(plan(),level,chunk,this);
                PlannedSectPlacement.placeSlice(plan(),level,chunk);
                StarterMinePlacement.place(plan(),starterMine,roads.await(),level,chunk);
                com.example.yuanxian.wilderness.habitat.HabitatPlacement.place(habitats(),level,chunk);
                LandmarkPlacement.place(landmarks,fieldLayout,level,chunk);
                DungeonPlacement.place(dungeons,fieldLayout,level,chunk);
                ArenaPlacement.place(arenas,level,chunk,this);
                // Reassert only the current generation chunk after decorators; no live-world updates/drops.
                RoadChunkPlacement.place(plan(),roads,chunk);
                StreetLightPlacement.place(plan(),chunk);
            }
        }
    }
    @Override public void spawnOriginalMobs(WorldGenRegion region){terrain.spawnOriginalMobs(region);}
    @Override public int getGenDepth(){return terrain.getGenDepth();}
    @Override public int getMinY(){return terrain.getMinY();}
    @Override public int getSeaLevel(){return rules.seaLevel;}
    @Override public int getSpawnHeight(LevelHeightAccessor level){return rules.seaLevel+1;}
    @Override public int getBaseHeight(int x,int z,Heightmap.Types type,LevelHeightAccessor level,RandomState ignored){
        var field = fieldLayout == null ? null : fieldLayout.surface(x, z);
        int y=field==null?plan().surfaceY(x,z):field.height();
        if(type!=Heightmap.Types.OCEAN_FLOOR&&type!=Heightmap.Types.OCEAN_FLOOR_WG)y=Math.max(y,field==null?rules.seaLevel:field.liquidY());
        if(lotusMountain!=null)y=lotusMountain.height(x,z,type,y);
        if(foldedRidge!=null)y=foldedRidge.height(x,z,type,y);
        return Math.max(level.getMinBuildHeight(),Math.min(level.getMaxBuildHeight(),y));
    }
    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor level,RandomState ignored){
        return baseColumn(plan(),x,z,level,terrainState());
    }
    private NoiseColumn baseColumn(WorldPlan world,int x,int z,LevelHeightAccessor level,RandomState state){
        NoiseColumn nativeColumn=terrain.getBaseColumn(x,z,level,state);
        int min=Math.max(getMinY(),level.getMinBuildHeight()),max=Math.min(getMinY()+getGenDepth(),level.getMaxBuildHeight());
        int nativeFloor=min;for(int y=max-1;y>=min;y--)if(!nativeColumn.getBlock(y).isAir()&&nativeColumn.getBlock(y).getFluidState().isEmpty()){nativeFloor=y+1;break;}
        var field = fieldLayout == null ? null : fieldLayout.surface(x, z);
        int target=field==null?world.surfaceY(x,z):field.height();BlockState[] states=new BlockState[max-min];
        int liquid=field==null?rules.seaLevel:field.liquidY();
        var fluid=field!=null&&field.lava()?Blocks.LAVA.defaultBlockState():Blocks.WATER.defaultBlockState();
        var capital=world.capitalTerrainAt(x,z).orElse(null);
        var ground=capital==null?null:CapitalGamePlacement.foundation(capital.bundle());
        boolean inside=capital!=null&&capital.contains(x,z,0);
        int cliffDepth=capital==null?0:capital.perimeterCliffDepth(x,z,world.seed());
        for(int y=min;y<max;y++)states[y-min]=capital!=null&&y>=min+5
            ?CapitalGamePlacement.column(ground,inside,y,target,rules.seaLevel,nativeColumn.getBlock(y),cliffDepth,capital.originY())
            :columnBlock(nativeColumn.getBlock(y),y,target,nativeFloor,liquid,fluid);
        for(var site:world.builtSectSites()){
            if(!site.intersects(x,z,x,z,0))continue;
            var groundField=world.rules().sects.layout(site.blueprintId()).terrain;
            if(groundField.hasForm()){
                int lx=x-site.x(),lz=z-site.z();
                if(groundField.weight(lx,lz)==1)
                    for(int y=Math.max(min,target);y<Math.min(max,rules.seaLevel);y++)
                        if(!states[y-min].getFluidState().isEmpty())states[y-min]=Blocks.CAVE_AIR.defaultBlockState();
                groundField.forms().visit(lx,lz,true,(lo,hi,material)->{
                    BlockState block=PlannedSectPlacement.landform(material);
                    for(int y=Math.max(min,site.baseY()+lo);y<Math.min(max,site.baseY()+hi);y++)states[y-min]=block;
                });
                continue;
            }
            if(!groundField.hasCavern())continue;
            for(int y=Math.max(min,site.baseY()+groundField.carveBottom());
                y<=Math.min(target-1,Math.min(max-1,site.baseY()+groundField.carveTop()));y++)
                if(groundField.carves(x-site.x(),y-site.baseY(),z-site.z(),target-site.baseY()))
                    states[y-min]=Blocks.CAVE_AIR.defaultBlockState();
        }
        if(lotusMountain!=null)lotusMountain.replaceColumn(x,z,min,states);
        if(foldedRidge!=null)foldedRidge.replaceColumn(x,z,min,states);
        return new NoiseColumn(min,states);
    }
    @Override public void addDebugScreenInfo(List<String> lines,RandomState ignored,BlockPos pos){
        WorldPlan.Context c=sample(pos.getX(),pos.getZ());lines.add("Worldplan "+rules.algorithm+": "+c.displayName()+" tier="+c.tier()+" terrain="+c.surfaceY()+" hash="+plan().fingerprint().substring(0,12));
    }
}
