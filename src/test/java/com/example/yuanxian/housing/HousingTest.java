package com.example.yuanxian.housing;

import com.example.yuanxian.courtyard.*;
import com.example.yuanxian.talisman.TravelPoint;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class HousingTest {
    @BeforeAll static void bootstrap(){
        com.example.yuanxian.wilderness.landmark.LandmarkBlockTest.registerForTests();
        var registry=(MappedRegistry<Block>)BuiltInRegistries.BLOCK;
        synchronized(registry){registry.unfreeze();try{
            for(var f:CourtyardCatalog.all()){
                var id=ResourceLocation.fromNamespaceAndPath("yuanxian",f.id());
                if(!registry.containsKey(id))Registry.register(registry,id,CourtyardBlocks.create(f.id(),BlockBehaviour.Properties.of().noOcclusion()));
            }
            for(int i=0;i<HousingDetails.groups().size();i++){
                var id=ResourceLocation.fromNamespaceAndPath("yuanxian",HousingDetails.groups().get(i).id());
                if(!registry.containsKey(id))Registry.register(registry,id,HousingBlocks.create(i,BlockBehaviour.Properties.of().noOcclusion().dynamicShape()));
            }
        }finally{registry.freeze();}}
        var items = (MappedRegistry<Item>) BuiltInRegistries.ITEM;
        synchronized (items) {
            items.unfreeze();
            try {
                for (var group : HousingDetails.groups()) {
                    var id = ResourceLocation.fromNamespaceAndPath("yuanxian", group.id());
                    if (!items.containsKey(id)) {
                        var item = Registry.register(items, id, new BlockItem(registry.get(id), new Item.Properties()));
                        item.registerBlocks(Item.BY_BLOCK, item);
                    }
                }
            } finally {
                items.freeze();
            }
        }
    }
    @Test void pickingEachHousingDetailPreservesItsModelAndAllowsNewPlacementFacing() {
        for (var group : HousingDetails.groups()) {
            var id = ResourceLocation.fromNamespaceAndPath("yuanxian", group.id());
            var block = (HousingDetailBlock) BuiltInRegistries.BLOCK.get(id);
            for (var state : block.getStateDefinition().getPossibleStates()) {
                var stack = state.getCloneItemStack(null, null, BlockPos.ZERO, null);
                assertSame(BuiltInRegistries.ITEM.get(id), stack.getItem());
                assertEquals(1, stack.getCount());
                assertEquals(state.getValue(block.variants()) + 1, stack.get(DataComponents.CUSTOM_MODEL_DATA).value());
                var facing = state.getValue(HousingDetailBlock.FACING).getOpposite();
                var placement = block.defaultBlockState().setValue(HousingDetailBlock.FACING, facing);
                assertEquals(state.setValue(HousingDetailBlock.FACING, facing), stack.get(DataComponents.BLOCK_STATE).apply(placement));
            }
        }
    }
    @Test void approvedTwelveTemplatesParseEveryActualRegistryState(){
        assertEquals(12,HousingTemplates.all().size());assertEquals(6,HousingTemplates.players().size());
        for(var info:HousingTemplates.all()){
            var template=HousingTemplates.get(info.id());assertTrue(template.blocks().size()>5000,info.id());
            if (info.role().equals("player")) {
                assertTrue(template.blocks().values().stream().noneMatch(s -> s.getBlock() instanceof HousingDetailBlock));
                assertTrue(template.blocks().values().stream().anyMatch(s -> BuiltInRegistries.BLOCK.getKey(s.getBlock())
                        .getPath().startsWith("building_")));
            }
            Set<BlockPos> positions=new HashSet<>();
            for(var unit:template.units())for(var cell:unit)assertTrue(positions.add(cell.pos()),info.id()+cell.pos());
            assertTrue(positions.containsAll(template.blocks().keySet()));
            assertTrue(template.blocks().values().stream().anyMatch(state->state.getBlock() instanceof net.minecraft.world.level.block.BedBlock),info.id());
        }
    }
    @Test void allSixHousesFitAtFourRotationsWithoutOverwritingTheLanding() {
        var plan = IslandPlan.get();
        assertEquals(new BlockPos(0, 96, 0), plan.origin(0));
        assertEquals(new BlockPos(1024, 96, 0), plan.origin(1));
        assertEquals(new BlockPos(0, 96, 1024), plan.origin(plan.perRow()));
        assertTrue(plan.landing().contains(plan.arrival().getX(), plan.arrival().getZ()));
        assertTrue(plan.landing().contains(plan.steward().getX(), plan.steward().getZ()));
        assertTrue(plan.landing().contains(plan.waystone().getX(), plan.waystone().getZ()));
        assertNotEquals(plan.arrival(), plan.steward());
        assertNotEquals(plan.arrival(), plan.waystone());
        assertNotEquals(plan.steward(), plan.waystone());
        assertNotEquals(HousingRuntime.stewardId(UUID.randomUUID()), HousingRuntime.stewardId(UUID.randomUUID()));
        for (var h : HousingTemplates.players()) for (int turn = 0; turn < 4; turn++) {
            int w = turn % 2 == 0 ? h.width() : h.depth();
            int d = turn % 2 == 0 ? h.depth() : h.width();
            assertTrue(plan.fits(h, turn, (plan.width() - w) / 2, plan.houseZ()), h.id());
            assertTrue(plan.fits(h, turn, plan.width() - w, plan.depth() - d), h.id());
            assertFalse(plan.fits(h, turn, 0, plan.landing().maxZ() - 1));
            assertFalse(plan.fits(h, turn, -1, plan.houseZ()));
            assertFalse(plan.fits(h, turn, Integer.MAX_VALUE, plan.houseZ()));
            assertFalse(plan.fits(h, turn, 0, Integer.MAX_VALUE));
        }
        assertFalse(plan.fits(HousingTemplates.players().getFirst(), 4, 0, 14));
    }

    @Test void theIslandHasNoHollowRockOrUnexpectedObstructionsOnTheBuildingPlane() {
        var plan = IslandPlan.get();
        var columns = new HashMap<Long, Integer>();
        int floor = 0;
        for (var run : plan.runs()) {
            long column = BlockPos.asLong(run.x(), 0, run.z());
            var last = columns.put(column, run.to());
            if (last != null && run.from() < 0) assertEquals(last, run.from());
            if (run.x() >= 0 && run.x() < plan.width() && run.z() >= plan.landing().maxZ() && run.z() < plan.depth()) {
                assertTrue(run.to() <= 0);
                if (run.to() == 0) {
                    assertTrue(run.state().is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK));
                    floor++;
                }
            }
        }
        assertEquals(plan.width() * (plan.depth() - plan.landing().maxZ()), floor);
    }

    @Test void coordinateRotationPreservesEachWholeTemplateAndFourTurns(){
        for(var info:HousingTemplates.all()){
            var positions=HousingTemplates.get(info.id()).blocks().keySet();
            for(int turn=0;turn<4;turn++){
                var rotated=new HashSet<BlockPos>();for(var p:positions)rotated.add(HousingTemplates.rotate(p,info.width(),info.depth(),turn));
                assertEquals(positions.size(),rotated.size(),info.id());
                int w=turn%2==0?info.width():info.depth(),d=turn%2==0?info.depth():info.width();
                for(var p:rotated)assertTrue(p.getX()>=0&&p.getX()<w&&p.getZ()>=0&&p.getZ()<d);
            }
        }
    }
    @Test void onlyChunksCoveringTheOwnersFlatAreaAreKeptRunning() {
        var plan = IslandPlan.get();
        for (int index : List.of(0, 1, plan.perRow() + 1)) {
            var origin = plan.origin(index);
            var expected = new HashSet<ChunkPos>();
            for (int x = 0; x < plan.width(); x++)
                for (int z = 0; z < plan.depth(); z++) expected.add(new ChunkPos(origin.offset(x, 0, z)));
            var actual = plan.flatChunks(index);
            assertEquals(20, actual.size());
            assertEquals(expected, new HashSet<>(actual));
        }
        assertTrue(Collections.disjoint(plan.flatChunks(0), plan.flatChunks(1)));
    }

    @Test void stonePadSeparatesBuildingTravelAndIslandOperationOnTheWire() {
        var nonce = UUID.randomUUID();
        for (var action : HousingIntent.Action.values()) {
            var request = action == HousingIntent.Action.BUILD
                    ? new HousingIntent(nonce, action, "shanlang", 3, 6, 11)
                    : new HousingIntent(nonce, action);
            int length = roundTrip(request, HousingIntent.STREAM_CODEC);
            if (action != HousingIntent.Action.BUILD) assertEquals(17, length);
        }
        for (var state : HousingOffer.Operation.values()) {
            var offer = new HousingOffer(nonce, true, true, 64, 72, 14, 27, 1, 37, 9,
                    "built", 7, "下品灵石", "", "shanlang", 3, 6, 11, state);
            roundTrip(offer, HousingOffer.STREAM_CODEC);
        }
    }

    private static <T> int roundTrip(T value, StreamCodec<RegistryFriendlyByteBuf, T> codec) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            codec.encode(buffer, value);
            int length = buffer.readableBytes();
            assertEquals(value, codec.decode(buffer));
            assertEquals(0, buffer.readableBytes());
            return length;
        } finally {
            buffer.release();
        }
    }

    @Test void offlineIslandsKeepTheirQueueOrderAndRespectTheLimitAcrossRestart() {
        var data = new HousingSavedData();
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        data.reserve(first);
        assertThrows(IllegalArgumentException.class, () -> data.setRunning(first, true));
        data.reserve(first).terrainCursor = IslandPlan.get().runs().size();
        data.reserve(second).terrainCursor = IslandPlan.get().runs().size();
        data.setRunning(second, true);
        data.setRunning(first, true);
        data.setRunning(second, true);
        var loaded = HousingSavedData.load(data.save(new CompoundTag(), null), null);
        assertEquals(Set.of(), loaded.selected(0));
        assertEquals(Set.of(second), loaded.selected(1));
        assertEquals(List.of(second, first), List.copyOf(loaded.selected(-1)));
        loaded.setRunning(second, false);
        assertEquals(Set.of(first), loaded.selected(1));
        loaded.setRunning(second, true);
        assertEquals(List.of(first, second), List.copyOf(loaded.selected(2)));
    }

    @Test void islandsKeepSeparateReturnPointsAndPaidConstructionAcrossRestart() {
        var data = new HousingSavedData();
        var owner = UUID.randomUUID();
        var friend = UUID.randomUUID();
        var island = data.reserve(owner);
        assertFalse(data.requested(owner));
        assertSame(island, data.reserve(owner));
        island.terrainCursor = IslandPlan.get().runs().size();
        island.waystonePlaced = true;
        data.setRunning(owner, true);
        island.outside = new TravelPoint(ResourceLocation.parse("minecraft:overworld"), -12.25, 74.5, 31.7, 55, 23);
        island.build = new HousingSavedData.Build("shanlang", 3, 6, 11);
        island.build.cursor = 704;
        long edited = new BlockPos(12, 95, 45).asLong();
        island.edits.add(edited);
        data.reserve(friend).terrainCursor = 235;
        assertThrows(IllegalStateException.class, () -> data.skipOccupied(owner));
        var raw = data.save(new CompoundTag(), null);
        var loaded = HousingSavedData.load(raw, null);
        var result = loaded.reserve(owner);
        assertTrue(loaded.requested(owner));
        assertTrue(result.waystonePlaced);
        assertFalse(loaded.requested(friend));
        assertFalse(loaded.reserve(friend).waystonePlaced);
        assertEquals(island.origin(), result.origin());
        assertEquals(island.outside, result.outside);
        assertEquals("shanlang", result.build.house);
        assertEquals(704, result.build.cursor);
        assertEquals(3, result.build.turn);
        assertEquals(6, result.build.offsetX);
        assertEquals(11, result.build.offsetZ);
        assertEquals("building", result.build.status);
        assertTrue(result.edits.contains(edited));
        assertNull(loaded.reserve(friend).outside);
        assertEquals(235, loaded.reserve(friend).terrainCursor);
        assertNotEquals(result.origin(), loaded.reserve(friend).origin());
        assertEquals(2, loaded.reserve(UUID.randomUUID()).index);
        raw.getList("islands", 10).getCompound(1).putInt("index", result.index);
        assertThrows(IllegalArgumentException.class, () -> HousingSavedData.load(raw, null));
    }

    @Test void innerDoorOpenShapeKeepsTwoAndThreeBlockPassagesClear(){
        var family=CourtyardCatalog.get("courtyard_double_door");
        for(int vi=1;vi<3;vi++){
            var v=family.variant(vi);double w=vi==1?2:3;var portal=new net.minecraft.world.phys.AABB(1,.063,0,w+1,3,3);
            boolean closed=false;
            for(int p=0;p<v.partCount();p++){
                var offset=v.offset(p,Direction.NORTH);
                for(var box:v.part(p,true).shape(Direction.NORTH).toAabbs())assertFalse(portal.intersects(box.move(offset)),"内门全开侵入门洞");
                for(var box:v.part(p,false).shape(Direction.NORTH).toAabbs())closed|=portal.intersects(box.move(offset));
            }
            assertTrue(closed);
        }
    }
}
