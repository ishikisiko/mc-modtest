package com.example.yuanxian.sim.runtime.net;
import com.example.yuanxian.worldplan.atlas.WorldAtlas;
import com.example.yuanxian.worldplan.atlas.AtlasDetail;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class WorldAtlasCodecTest {
    @Test void mapAndNonReadyStatesRoundTripWithNoLeftoverBytes() {
        var ready=new WorldAtlas(WorldAtlas.Status.READY,"a".repeat(64),256,4640,4000,
                List.of(new WorldAtlas.Region("zhongzhou","中州",15,-25)),Base64.getEncoder().encodeToString(new byte[65536]));
        var all=new ArrayList<WorldAtlas>();all.add(ready);
        // 首领星标比相邻的普通地点多一个实体 ID，验证两侧标记也能按原顺序读取。
        var places = List.of(
                new AtlasDetail.Place(AtlasDetail.PlaceKind.WONDER, "通天之阶", "zhongzhou", 11, 88, -9),
                new AtlasDetail.Place(AtlasDetail.PlaceKind.ARENA, "峰外双阙", "zhongzhou", 21, 294, 3, "yan_dengzhen"),
                new AtlasDetail.Place(AtlasDetail.PlaceKind.VILLAGE, "登阶镇", "zhongzhou", 25, 82, -16));
        all.add(ready.with(List.of(), new AtlasDetail(63, "", List.of(), places, List.of())));
        for(var status:WorldAtlas.Status.values())if(status!=WorldAtlas.Status.READY)all.add(WorldAtlas.state(status));
        for(var a:all){var payload=new WorldSimSnapshotPayload(WorldSimSnapshot.atlas(a));var b=new FriendlyByteBuf(Unpooled.buffer());try{
            WorldSimSnapshotPayload.STREAM_CODEC.encode(b,payload);assertTrue(b.readableBytes()<100000);
            assertEquals(payload,WorldSimSnapshotPayload.STREAM_CODEC.decode(b));assertEquals(0,b.readableBytes());
        }finally{b.release();}}
    }
}
