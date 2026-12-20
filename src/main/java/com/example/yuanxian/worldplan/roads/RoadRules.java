package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.sect.SectLiftPlatform;
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** All tunable parameters and gate coordinates come from generated authored inputs. */
public final class RoadRules {
    public record LocalFloor(int x,int z,int feet2) {}
    public record Port(String region, String city, int x, int z, int feetY, int width, int depth, int gateWidth,RoadPortGeometry.Facing facing,List<LocalFloor> floors) {public Port {floors=List.copyOf(floors);}}
    public final int width, gridStep, maxExpansions, maxDistance, searchMargin, smoothRadius,
        maxEarthwork, maxWaterDepth, maxColumns, maxChunks, chunksPerTick, clearance, gateProbeRadius, foundationDepth, maxSampledTiles, obstacleMargin, maxObstacles, maxStructureStarts;
    public final RoadAStar.Cost cost;
    public final String surface, slab, foundation, fingerprint;
    public final Set<String> replaceable,vegetation;
    public final OfficialStyle style;
    public final Diagonal diagonal;
    public final int stairFlightLimit;
    public final Map<String, StairSpec> stairs;
    public final RoadGuardrailRules guard;
    public final int maxRoutes,maxNetworkColumns,maxNetworkChunks,gradeReplans;
    public final boolean automatic;
    public record SectSpurs(int width,int maxDistance,int candidates,int targetSpacing,int maxExpansions,int searchMargin,int approachHalfWidth) {}
    public final SectSpurs sectSpurs;
    public record Junctions(int teeRadius, int crossRadius, int minimumRadius, int cornerCut, int mergeDistance,
                            int centerSearchRadius, int maxNodes, int probeExtension, int landingDepth,
                            int notchDepth, int furnitureSpacing) {
        public Junctions {
            if (probeExtension < 1 || probeExtension > mergeDistance || landingDepth < 3
                    || landingDepth > 2 * crossRadius + 1 || landingDepth % 2 == 0
                    || notchDepth < 1 || notchDepth > minimumRadius
                    || furnitureSpacing < 2 || furnitureSpacing > crossRadius)
                throw new IllegalArgumentException("枢纽台地和设施间距配置越界");
        }
    }
    public final Junctions junctions;
    public final int buildRadiusChunks,gateApproachHalfWidth,bridgeMaxDepth,bridgePierSpacing,bridgeCostDepth;
    public record Engineering(int flightRun, int towerRise, int liftMinRise, int trestleDrop,
                              int galleryCover, int contourLength, List<Integer> contourOffsets, int surveyStep) {
        public Engineering {
            contourOffsets = List.copyOf(contourOffsets);
            if (flightRun < 6 || flightRun > 16 || flightRun % 2 != 0 || towerRise % flightRun != 0
                    || towerRise < flightRun || towerRise > SectLiftPlatform.MAX_RISE
                    || liftMinRise < flightRun || liftMinRise > SectLiftPlatform.MAX_RISE
                    || trestleDrop < 2 || galleryCover < 4 || contourLength < 32 || contourLength > 512
                    || contourOffsets.size() > 16 || contourOffsets.stream().anyMatch(d -> d < 1 || d > contourLength)
                    || surveyStep < 1 || surveyStep > contourLength / 2)
                throw new IllegalArgumentException("山路阶楼或等高线勘测配置越界");
        }
    }
    public final Engineering engineering;
    public record SlabSpec(String id,String name,String full,String texture) {}
    public record StairSpec(String id, String name, String full, String texture) {}
    public record Diagonal(String id, int edgeWidthU) {}
    public record OfficialStyle(String id,String name,int curbWidth,int gradeWidth,int curbRise2,int carriageLift2,String edgeSurface,String edgeSlab,String curbSurface,String curbSlab,String gradeFoundation,Map<String,String> gradeSurfaces,float strength,float resistance,List<SlabSpec> slabs) {}
    public final Map<String,Port> ports;
    private static final String RESOURCE="/data/yuanxian/roads/prototype.json";
    public static RoadRules load() {
        try(var input=BuiltinResources.open(RESOURCE)) {
            if(input==null)throw new IllegalStateException("缺少正式驿道配置");
            return new RoadRules(JsonParser.parseString(new String(input.readAllBytes(),StandardCharsets.UTF_8)).getAsJsonObject());
        } catch(IOException e){throw new UncheckedIOException(e);}
    }
    public RoadRules(JsonObject r) {
        if(n(r,"schema")!=5)throw new IllegalArgumentException("驿道配置格式");
        var network=r.getAsJsonObject("network");maxRoutes=n(network,"max_routes");maxNetworkColumns=n(network,"max_columns");maxNetworkChunks=n(network,"max_chunks");
        var j=network.getAsJsonObject("junctions");
        junctions=new Junctions(n(j,"tee_radius"),n(j,"cross_radius"),n(j,"minimum_radius"),n(j,"corner_cut"),
                n(j,"merge_distance"),n(j,"center_search_radius"),n(j,"max_nodes"), n(j,"probe_extension"),
                n(j,"landing_depth"),n(j,"notch_depth"),n(j,"furniture_spacing"));
        gradeReplans=n(network,"grade_replans");
        automatic=network.get("automatic").getAsBoolean();buildRadiusChunks=n(network,"build_radius_chunks");gateApproachHalfWidth=n(network,"gate_approach_half_width");
        var sp=network.getAsJsonObject("sect_spurs");
        sectSpurs=new SectSpurs(n(sp,"width"),n(sp,"max_distance"),n(sp,"target_candidates"),n(sp,"target_spacing"),n(sp,"max_expansions"),n(sp,"search_margin"),n(sp,"approach_half_width"));
        if(sectSpurs.width<3||sectSpurs.width>9||sectSpurs.width%2==0||sectSpurs.maxDistance<128||sectSpurs.maxDistance>8192||sectSpurs.candidates<1||sectSpurs.candidates>16||sectSpurs.targetSpacing<16||sectSpurs.targetSpacing>256||sectSpurs.maxExpansions<100||sectSpurs.maxExpansions>1_000_000||sectSpurs.searchMargin<32||sectSpurs.searchMargin>1024||sectSpurs.approachHalfWidth<sectSpurs.width/2||sectSpurs.approachHalfWidth>32)throw new IllegalArgumentException("宗门支路配置越界");
        bridgeCostDepth=n(r.getAsJsonObject("bridge"),"cost_depth");bridgeMaxDepth=n(r.getAsJsonObject("bridge"),"max_depth");bridgePierSpacing=n(r.getAsJsonObject("bridge"),"pier_spacing");
        if(gateApproachHalfWidth<9||gateApproachHalfWidth>256||bridgeMaxDepth<1||bridgeMaxDepth>64||bridgePierSpacing<8||bridgePierSpacing>64||bridgeCostDepth<1||bridgeCostDepth>bridgeMaxDepth)throw new IllegalArgumentException("城门接坡或桥梁预算越界");
        if(maxRoutes<2||maxRoutes>128||maxNetworkColumns<1||maxNetworkColumns>2_000_000||maxNetworkChunks<1||maxNetworkChunks>16384||buildRadiusChunks<1||buildRadiusChunks>16||gradeReplans<1||gradeReplans>32)throw new IllegalArgumentException("路网预算越界");
        width=n(r,"width");gridStep=n(r,"grid_step");maxExpansions=n(r,"max_expansions");
        if(junctions.minimumRadius()<width/2||junctions.teeRadius()<junctions.minimumRadius()||junctions.crossRadius()<junctions.teeRadius()||junctions.crossRadius()>12||junctions.cornerCut()<0||junctions.cornerCut()>junctions.minimumRadius()||junctions.mergeDistance()<junctions.crossRadius()*2||junctions.centerSearchRadius()<0||junctions.centerSearchRadius()>8||junctions.maxNodes()<1||junctions.maxNodes()>512)throw new IllegalArgumentException("道路枢纽配置越界");
        maxDistance=n(r,"max_distance");searchMargin=n(r,"search_margin");smoothRadius=n(r,"smooth_radius");
        maxEarthwork=n(r,"max_earthwork");maxWaterDepth=n(r,"max_water_depth");maxColumns=n(r,"max_columns");
        maxChunks=n(r,"max_chunks");chunksPerTick=n(r,"chunks_per_tick");clearance=n(r,"clearance");gateProbeRadius=n(r,"gate_probe_radius");
        foundationDepth=n(r,"foundation_depth");
        var works = r.getAsJsonObject("engineering");
        engineering = new Engineering(n(works,"flight_run"),n(works,"tower_rise"),n(works,"lift_min_rise"),
                n(works,"trestle_drop"),n(works,"gallery_cover"),n(works,"contour_length"),
                works.getAsJsonArray("contour_offsets").asList().stream().map(JsonElement::getAsInt).toList(),n(works,"survey_step"));
        if (engineering.trestleDrop > maxEarthwork || engineering.galleryCover > maxEarthwork
                || engineering.galleryCover <= clearance + 1 || engineering.flightRun <= clearance + 2)
            throw new IllegalArgumentException("桥廊与普通路基的适用范围没有衔接");
        if (gateApproachHalfWidth < width + width / 2 + engineering.flightRun + 1
                || sectSpurs.approachHalfWidth < sectSpurs.width + sectSpurs.width / 2 + engineering.flightRun + 1)
            throw new IllegalArgumentException("门外接坡没有预留整座折返阶楼");
        maxSampledTiles=n(r,"max_sampled_tiles");
        obstacleMargin=n(r,"obstacle_margin");maxObstacles=n(r,"max_obstacles");
        maxStructureStarts=n(r,"max_structure_starts");
        if(width<3||width>9||width%2==0||gridStep<1||gridStep>16||maxExpansions<4||maxExpansions>1_000_000
            ||maxDistance<1||maxDistance>32768||searchMargin<width||searchMargin>4096||smoothRadius<0||smoothRadius>64
            ||maxEarthwork<1||maxEarthwork>32||maxWaterDepth<0||maxWaterDepth>maxEarthwork
            ||maxColumns<1||maxColumns>500_000||maxChunks<1||maxChunks>8192||chunksPerTick<1||chunksPerTick>4
            ||clearance<2||clearance>4||gateProbeRadius<1||gateProbeRadius>16||foundationDepth<1||foundationDepth>maxEarthwork||maxSampledTiles<1||maxSampledTiles>131072
            ||obstacleMargin<width||obstacleMargin>128||maxObstacles<1||maxObstacles>256||maxStructureStarts<1||maxStructureStarts>128)
            throw new IllegalArgumentException("驿道配置超出有界施工范围");
        var c=r.getAsJsonObject("cost");
        cost=new RoadAStar.Cost(d(c,"orthogonal"),d(c,"diagonal"),d(c,"elevation"),d(c,"water"),d(c,"deviation"),d(c,"heuristic_multiplier"));
        if(cost.orthogonal()<=0||cost.diagonal()<=0||cost.elevation()<0||cost.water()<0||cost.deviation()<0
            ||cost.heuristicMultiplier()<1||cost.heuristicMultiplier()>2)throw new IllegalArgumentException("驿道成本配置");
        surface=r.get("surface").getAsString();slab=r.get("slab").getAsString();foundation=r.get("foundation").getAsString();
        var st=r.getAsJsonObject("style");
        Map<String,String> grades=new LinkedHashMap<>();st.getAsJsonObject("grade_surface_by_region").entrySet().forEach(e->grades.put(e.getKey(),e.getValue().getAsString()));
        var slabBySurface = new LinkedHashMap<String, SlabSpec>();
        var shapeIds = new HashSet<String>();
        for (var item : st.getAsJsonArray("slabs")) {
            var spec = item.getAsJsonObject();
            var half = new SlabSpec(spec.get("id").getAsString(), spec.get("name").getAsString(),
                    spec.get("full").getAsString(), spec.get("texture").getAsString());
            if (!half.id().matches("[a-z0-9_]+") || !shapeIds.add(half.id())
                    || slabBySurface.putIfAbsent(half.full(), half) != null)
                throw new IllegalArgumentException("道路半砖材质重复或标识无效");
        }
        var slabs = slabBySurface.values();
        guard=new RoadGuardrailRules(r.getAsJsonObject("guardrail"));
        style=new OfficialStyle(st.get("id").getAsString(),st.get("name").getAsString(),n(st,"curb_width"),n(st,"grade_width"),n(st,"curb_rise2"),n(st,"carriage_lift2"),st.get("edge_surface").getAsString(),st.get("edge_slab").getAsString(),st.get("curb_surface").getAsString(),st.get("curb_slab").getAsString(),st.get("grade_foundation").getAsString(),Map.copyOf(grades),(float)d(st,"strength"),(float)d(st,"resistance"),List.copyOf(slabs));
        if(!style.id.equals("official_stone")||style.curbWidth!=1||style.gradeWidth<1||style.gradeWidth>8||style.curbRise2!=1||style.carriageLift2<0||style.carriageLift2>1||style.strength<=0||style.resistance<0)throw new IllegalArgumentException("官道样式配置越界");
        stairFlightLimit = n(st, "stair_flight_limit");
        var bySurface = new LinkedHashMap<String, StairSpec>();
        for (var item : st.getAsJsonArray("stairs")) {
            var spec = item.getAsJsonObject();
            var stair = new StairSpec(spec.get("id").getAsString(), spec.get("name").getAsString(),
                    spec.get("full").getAsString(), spec.get("texture").getAsString());
            var half = slabBySurface.get(stair.full());
            if (!stair.id().matches("[a-z0-9_]+") || !shapeIds.add(stair.id())
                    || half == null || !half.texture().equals(stair.texture())
                    || bySurface.putIfAbsent(stair.full(), stair) != null)
                throw new IllegalArgumentException("官道楼梯材质重复或标识无效");
        }
        if (stairFlightLimit < 1 || stairFlightLimit > 8 || !bySurface.keySet().equals(slabBySurface.keySet())
                || !bySurface.keySet().containsAll(Set.of(surface, style.edgeSurface(), style.curbSurface())))
            throw new IllegalArgumentException("官道楼梯配置越界");
        stairs = Collections.unmodifiableMap(bySurface);
        var cut = st.getAsJsonObject("diagonal");
        diagonal = new Diagonal(cut.get("id").getAsString(), n(cut, "edge_width_u"));
        if (!diagonal.id().matches("[a-z0-9_]+") || diagonal.id().equals(guard.id)
                || shapeIds.contains(diagonal.id()) || shapeIds.contains(guard.id)
                || diagonal.edgeWidthU() < 1 || diagonal.edgeWidthU() >= Math.min(width, sectSpurs.width()) - 1)
            throw new IllegalArgumentException("官道斜拼方块、分带或石材配置无效");
        for (String material : grades.values()) RoadTile.ground(material);
        Set<String> natural=new HashSet<>();r.getAsJsonArray("replaceable_blocks").forEach(v->natural.add(v.getAsString()));replaceable=Set.copyOf(natural);
        Set<String> plants=new HashSet<>();r.getAsJsonArray("vegetation_blocks").forEach(v->plants.add(v.getAsString()));vegetation=Set.copyOf(plants);
        Map<String,Port> bindings=new LinkedHashMap<>();
        for(var value:r.getAsJsonArray("ports")) {
            var p=value.getAsJsonObject();var size=p.getAsJsonArray("dimensions");
            List<LocalFloor> floors=new ArrayList<>();for(var valueFloor:p.getAsJsonArray("gate_cells")){var f=valueFloor.getAsJsonArray();if(f.size()!=3)throw new IllegalArgumentException("城门地坪格式");floors.add(new LocalFloor(f.get(0).getAsInt(),f.get(1).getAsInt(),f.get(2).getAsInt()));}
            var port=new Port(p.get("region").getAsString(),p.get("city").getAsString(),n(p,"x"),n(p,"z"),n(p,"feet_y"),size.get(0).getAsInt(),size.get(2).getAsInt(),n(p,"port_width"),RoadPortGeometry.Facing.parse(p.get("facing").getAsString()),floors);
            if(port.gateWidth()<3||port.gateWidth()>width||port.gateWidth()%2==0)throw new IllegalArgumentException("门洞净宽声明");
            if(port.x()<0||port.x()>=port.width()||port.z()<0||port.z()>=port.depth()||bindings.putIfAbsent(port.region(),port)!=null)throw new IllegalArgumentException("驿道出口绑定");
            if(floors.isEmpty()||floors.size()>port.width()*port.depth()||floors.stream().anyMatch(f->f.x()<0||f.x()>=port.width()||f.z()<0||f.z()>=port.depth()))throw new IllegalArgumentException("城门地坪范围");
        }
        ports=Map.copyOf(bindings);
        if(!style.gradeSurfaces.keySet().containsAll(ports.keySet()))throw new IllegalArgumentException("缺少地区缓坡地表");
        fingerprint=com.example.yuanxian.worldplan.WorldPlanRules.sha256(r.toString());
    }
    private static int n(JsonObject r,String k){return r.get(k).getAsInt();}
    private static double d(JsonObject r,String k){double v=r.get(k).getAsDouble();if(!Double.isFinite(v))throw new IllegalArgumentException(k);return v;}
}
