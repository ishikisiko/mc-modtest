package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.worldplan.*;
import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class RoadLayoutTest {
    private static final String WORLD="a".repeat(64),RULES="b".repeat(64);
    @Test void travelUsesRegisteredLanesAndCurbsButNotGradesOrUnrelatedColumns() {
        for (int band = 0; band <= 3; band++) {
            var cell = new RoadPlan.Cell(-17, 35, 160, false, band);
            var layout = layout(cell);
            assertEquals(band < 3, layout.hasTread(-17, 35, cell::equals));
            assertFalse(layout.hasTread(-17, 35, c -> false));
            assertFalse(layout.hasTread(-16, 35, c -> true));
        }
        assertTrue(RoadTravel.withinHeight(82, 80.5, false));
        assertFalse(RoadTravel.withinHeight(82.01, 80.5, false));
        assertFalse(RoadTravel.withinHeight(78, 80.5, false));
        assertFalse(RoadTravel.withinHeight(80, 80.5, true));
        assertTrue(RoadTravel.withinHeight(96.5, 80.5, true));
        assertFalse(RoadTravel.withinHeight(96.51, 80.5, true));
    }
    @Test void splitAndFlushStonesRetainEveryRailMaskIncludingSignedPackedWords() {
        boolean signed = false;
        for (var cut : RoadCut.values()) for (int band = 0; band <= 2; band++) for (int feet : new int[]{-3, 0, 161}) {
            if (!cut.supports(band, feet)) continue;
            for (int mask = -1; mask <= (band == 2 ? 255 : -1); mask++) {
                if (mask >= 0 && ((mask >>> 4) & ~mask) != 0) continue;
                var cell = new RoadPlan.Cell(-17, -33, feet, false, band, mask, null, cut);
                int code = RoadLayout.pack(cell);
                signed |= code < 0;
                var slice = new RoadLayout.Slice(cell.chunk(), new int[]{code});
                assertEquals(cell, slice.at(cell.x(), cell.z()));
                assertEquals(List.of(cell), slice.cells());
            }
        }
        assertTrue(signed);
        assertThrows(IllegalArgumentException.class, () -> new RoadLayout.Slice(0, new int[]{(2047 << 21) | (2 << 19)}));
    }
    private static RoadLayout.Route route(){return new RoadLayout.Route("nanjiang","ximo",new int[]{-20,35,4,35});}
    private static RoadLayout layout(RoadPlan.Cell... cells){var by=new TreeMap<Long,List<Integer>>();for(var c:cells)by.computeIfAbsent(c.chunk(),k->new ArrayList<>()).add(RoadLayout.pack(c));return new RoadLayout(WORLD,RULES,by.entrySet().stream().map(e->new RoadLayout.Slice(e.getKey(),e.getValue().stream().mapToInt(Integer::intValue).toArray())).toList(),List.of(route()));}
    @Test void packedColumnsRetainNegativeCoordinatesHalfStepsAndAllRailStates(){
        for(int feet:new int[]{-128,0,159,160,641})for(int mask=-1;mask<=255;mask++){
            if(mask>=0&&((mask>>>4)&~mask)!=0)continue;
            var c=new RoadPlan.Cell(-17,35,feet,false,mask<0?3:2,mask);if(mask<0)c=new RoadPlan.Cell(-17,35,feet,false,0);
            var l=layout(c);assertEquals(c,l.at(-17,35));assertEquals(List.of(c),l.slice(c.chunk()).cells());assertNull(l.at(-16,35));
        }
    }
    @Test void codecRoundTripRetainsDigestAndDefensivelyOwnsItsArrays(){
        var c=new RoadPlan.Cell(-17,35,173,false,2,85);int[] encoded={RoadLayout.pack(c)};var slice=new RoadLayout.Slice(c.chunk(),encoded);encoded[0]=0;
        var original=new RoadLayout(WORLD,RULES,List.of(slice),List.of(route()));JsonElement json=RoadLayout.CODEC.encodeStart(JsonOps.INSTANCE,original).getOrThrow();var read=RoadLayout.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();assertEquals(original.hash(),read.hash());assertEquals(c,read.at(c.x(),c.z()));assertEquals(original.routes().getFirst().points(),read.routes().getFirst().points());
    }
    @Test void nbtCacheUsesIntArraysAndRetainsSignedChunkCoordinates(){
        var c=new RoadPlan.Cell(-17,-35,159,false,2,85);var original=layout(c);
        var encoded=RoadLayout.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,original).getOrThrow();
        var tag=(net.minecraft.nbt.CompoundTag)encoded;
        assertInstanceOf(net.minecraft.nbt.IntArrayTag.class,tag.getList("chunks",10).getCompound(0).get("columns"));
        var read=RoadLayout.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,encoded).getOrThrow();
        assertEquals(original.hash(),read.hash());assertEquals(c,read.at(c.x(),c.z()));
    }
    @Test void cacheRetainsRelocatedHubAndRejectsAFalsePlatformRecord(){
        var rules=RoadRules.load();var hub=new RoadJunctionPlanner.Hub(-19,35,159,4,3);
        var columns=RoadJunctionPlanner.pad(hub,rules.junctions.cornerCut());var by=new TreeMap<Long,List<Integer>>();
        for(var c:columns)by.computeIfAbsent(c.chunk(),k->new ArrayList<>()).add(RoadLayout.pack(c));
        var slices=by.entrySet().stream().map(e->new RoadLayout.Slice(e.getKey(),e.getValue().stream().mapToInt(Integer::intValue).toArray())).toList();
        var layout=new RoadLayout(WORLD,RULES,slices,List.of(route()),List.of(hub));
        JsonObject json=RoadLayout.CODEC.encodeStart(JsonOps.INSTANCE,layout).getOrThrow().getAsJsonObject();
        var read=RoadLayout.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();assertEquals(List.of(hub),read.hubs());assertEquals(layout.hash(),read.hash());
        json.getAsJsonArray("hubs").get(0).getAsJsonObject().addProperty("x",hub.x()+1);
        assertTrue(RoadLayout.CODEC.parse(JsonOps.INSTANCE,json).error().isPresent());
        assertThrows(IllegalArgumentException.class,()->new RoadLayout(WORLD,RULES,slices,List.of(route()),List.of(new RoadJunctionPlanner.Hub(hub.x(),hub.z(),hub.feet2()+1,hub.radius(),hub.branches()))));
    }
    @Test void codecRoundTripPreservesMultiTierTerracesAndConnectors(){
        var t0 = new RoadJunctionPlanner.Terrace(-6, -2, -3, 3, 0, 160);
        var c0 = new RoadJunctionPlanner.Connector(-1, -1, -3, 3, net.minecraft.core.Direction.EAST);
        var t1 = new RoadJunctionPlanner.Terrace(0, 4, -3, 3, 0, 162);
        var c1 = new RoadJunctionPlanner.Connector(5, 5, -3, 3, net.minecraft.core.Direction.EAST);
        var t2 = new RoadJunctionPlanner.Terrace(6, 10, -3, 3, 0, 164);
        var hub = new RoadJunctionPlanner.Hub(2, 0, 162, 3, 3, List.of(t0, t1, t2), List.of(c0, c1));
        var by = new TreeMap<Long, List<Integer>>();
        for (var c : hub.pad()) by.computeIfAbsent(c.chunk(), k -> new ArrayList<>()).add(RoadLayout.pack(c));
        for (var p : c0.points()) {
            var stair = new RoadPlan.Cell(p.x(), p.z(), 162, false, 0, -1, net.minecraft.core.Direction.EAST);
            by.computeIfAbsent(stair.chunk(), k -> new ArrayList<>()).add(RoadLayout.pack(stair));
        }
        for (var p : c1.points()) {
            var stair = new RoadPlan.Cell(p.x(), p.z(), 164, false, 0, -1, net.minecraft.core.Direction.EAST);
            by.computeIfAbsent(stair.chunk(), k -> new ArrayList<>()).add(RoadLayout.pack(stair));
        }
        var slices = by.entrySet().stream()
                .map(e -> new RoadLayout.Slice(e.getKey(), e.getValue().stream().mapToInt(Integer::intValue).toArray()))
                .toList();
        var layout = new RoadLayout(WORLD, RULES, slices, List.of(route()), List.of(hub));
        JsonObject json = RoadLayout.CODEC.encodeStart(JsonOps.INSTANCE, layout).getOrThrow().getAsJsonObject();
        var read = RoadLayout.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(List.of(hub), read.hubs());
        assertEquals(layout.hash(), read.hash());
        assertTrue(read.hubs().getFirst().terraced());
        assertEquals(3, read.hubs().getFirst().terraces().size());
        assertEquals(2, read.hubs().getFirst().connectors().size());
    }
    @Test void corruptedCacheCannotSilentlyMoveOrDeleteRoadColumns(){
        var original=layout(new RoadPlan.Cell(-17,35,160,false));JsonObject json=RoadLayout.CODEC.encodeStart(JsonOps.INSTANCE,original).getOrThrow().getAsJsonObject();json.getAsJsonArray("chunks").get(0).getAsJsonObject().getAsJsonArray("columns").set(0,new JsonPrimitive(RoadLayout.pack(new RoadPlan.Cell(-17,35,162,false))));assertTrue(RoadLayout.CODEC.parse(JsonOps.INSTANCE,json).error().isPresent());
        assertThrows(IllegalArgumentException.class,()->new RoadLayout.Slice(0,new int[]{0,0}));assertThrows(IllegalArgumentException.class,()->new RoadLayout.Slice(0,new int[]{-1}));assertThrows(IllegalArgumentException.class,()->RoadLayout.pack(new RoadPlan.Cell(0,0,160,true)));
    }
    @Test void nonRoadColumnsStayAbsentEvenInsideTheSameChunk(){var c=new RoadPlan.Cell(1,-1,160,false);var l=layout(c);assertNull(l.at(2,-1));assertNull(l.at(1,0));assertEquals(1,l.columns());}
    @Test void cacheWithWrongWorldOrIncompleteConnectivityIsRejected()throws Exception {
        WorldPlan world;try(var in=getClass().getResourceAsStream(WorldPlanRules.RESOURCE)){world=new WorldPlan(-6259944962606258298L,new WorldPlanRules(new String(in.readAllBytes(),StandardCharsets.UTF_8)));}
        var rules=RoadRules.load();assertThrows(IllegalStateException.class,()->layout(new RoadPlan.Cell(1,1,160,false)).requireIdentity(world,rules));
        assertThrows(IllegalStateException.class,()->RoadLayout.empty(world,rules).requireIdentity(world,rules));
        var generation=new RoadGeneration(Optional.empty());generation.bind(world);assertTrue(generation.snapshot().isEmpty());assertEquals("idle",generation.progress().phase());generation.close();assertThrows(java.util.concurrent.CancellationException.class,generation::await);
    }
}
