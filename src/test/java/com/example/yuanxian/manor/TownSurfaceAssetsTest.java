package com.example.yuanxian.manor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TownSurfaceAssetsTest {
    private static byte[] bytes(String path) throws Exception {
        try(var in=com.example.yuanxian.resources.BuiltinResources.open(path)) {
            assertNotNull(in,path);return in.readAllBytes();
        }
    }
    private static JsonObject json(String path) throws Exception {
        return JsonParser.parseString(new String(bytes(path),StandardCharsets.UTF_8)).getAsJsonObject();
    }
    @Test void everyTownMaterialClosesItemTextureLootAndDirectionalStateResources() throws Exception {
        int total=0,directional=0;
        var language=json("/assets/yuanxian/lang/zh_cn.json");
        for(var element:ArchitectureCatalog.get().family("lord_manors").getAsJsonArray("materials")) {
            var material=element.getAsJsonObject();if(!material.has("pattern"))continue;
            var id=material.get("id").getAsString();var root="/assets/yuanxian/";
            assertEquals(material.get("name").getAsString(),language.get("block.yuanxian."+id).getAsString());
            assertEquals("yuanxian:block/"+id,json(root+"models/item/"+id+".json").get("parent").getAsString());
            var model=json(root+"models/block/"+id+".json");
            assertEquals("minecraft:solid",model.get("render_type").getAsString());
            var texture=model.getAsJsonObject("textures").get("all").getAsString().substring("yuanxian:".length());
            var png=bytes(root+"textures/"+texture+".png");
            assertTrue(png.length>100,id);assertEquals(0x89,png[0]&255);assertEquals('P',png[1]);
            var variants=json(root+"blockstates/"+id+".json").getAsJsonObject("variants");
            if(material.get("directional").getAsBoolean()) {
                int angle=0;
                for(var facing:new String[]{"north","east","south","west"}) {
                    var state=variants.getAsJsonObject("facing="+facing);
                    assertNotNull(state,id+" "+facing);assertEquals(angle,state.get("y").getAsInt());angle+=90;
                }
                assertEquals(4,variants.size());directional++;
            }else assertEquals(1,variants.size());
            var loot=json("/data/yuanxian/loot_table/blocks/"+id+".json");
            assertEquals("yuanxian:"+id,loot.getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject().get("name").getAsString());
            total++;
        }
        assertTrue(total>0);assertTrue(directional>0);
    }

    @Test void everyRegionalCityHasDistinctStyleAndBoundedStreetGeometry() throws Exception {
        var names=new HashSet<String>();
        for(var region:new String[]{"beiyuan","nanjiang","lingyue","ximo","donghai","donghuang","moyu"}) {
            var city=json("/data/yuanxian/capitals/v4/capital_"+region+"/city.json");
            assertTrue(names.add(city.get("style_id").getAsString()), region);
            assertTrue(city.getAsJsonArray("palette_states").asList().stream()
                    .anyMatch(state -> state.getAsString().startsWith("yuanxian:manor_town_")), region);
            var size = city.getAsJsonArray("size");
            var roads = city.getAsJsonArray("roads");
            assertFalse(roads.isEmpty(), region);
            for (var entry : roads) {
                var road = entry.getAsJsonObject();
                assertTrue(road.get("width").getAsInt() > 0);
                var points = road.getAsJsonArray("points");
                assertTrue(points.size() >= 2, region);
                for (var point : points) for (int axis = 0; axis < 3; axis++) {
                    int value = point.getAsJsonArray().get(axis).getAsInt();
                    assertTrue(value >= 0 && value < size.get(axis).getAsInt(), region);
                }
            }
        }
        assertEquals(7,names.size());
    }
}
