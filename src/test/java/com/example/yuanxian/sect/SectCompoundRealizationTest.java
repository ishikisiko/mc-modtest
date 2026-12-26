package com.example.yuanxian.sect;

import static org.junit.jupiter.api.Assertions.*;
import com.example.yuanxian.manor.ArchitectureCatalog;
import com.example.yuanxian.manor.ShapeGroup;
import com.google.gson.*;
import java.io.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 同一真实分块在未对齐世界坐标、不同clip次序下得到相同最终方块。 */
class SectCompoundRealizationTest {
    static SectBlueprint data;
    static final Map<String,List<SectBlueprintPlacement.Cell>> cached=new HashMap<>();
    static JsonObject fallbacks;
    @BeforeAll static void bootstrap() throws Exception {
        if (LoadingModList.get()==null) LoadingModList.of(List.of(),List.of(),List.of(),List.of(),Map.of());
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        data=SectBlueprint.current();
        fallbacks=SectBlueprint.json(SectBlueprint.readClasspath("data/yuanxian/mod_block_fallbacks.json",8*1024*1024));
    }
    static CompoundTag root(SectBlueprint.Tile tile) throws Exception {
        byte[] raw=SectBlueprint.readClasspath("data/"+tile.template().getNamespace()+"/structure/"+tile.template().getPath()+".nbt",4*1024*1024);
        SectBlueprint.requireHash(raw,tile.sha256());
        return NbtIo.readCompressed(new ByteArrayInputStream(raw),NbtAccounter.create(32L*1024*1024));
    }
    static BlockState state(CompoundTag tag) {
        ResourceLocation id=ResourceLocation.parse(tag.getString("Name"));
        if (!BuiltInRegistries.BLOCK.containsKey(id)) {
            // 单元环境未启动FML：仅用于放置/裁切一致性；真实模组碰撞由原生世界验证。
            String replacement=fallbacks.has(id.toString())?fallbacks.get(id.toString()).getAsString():"minecraft:stone";
            String name=replacement.split("\\[",2)[0];
            return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(name)).defaultBlockState();
        }
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(),tag);
    }
    static List<SectBlueprintPlacement.Cell> cells(SectBlueprint.Tile tile) {
        return cached.computeIfAbsent(tile.sha256(),key->{
            try {
                CompoundTag root=root(tile);ListTag tags=root.getList("palette",Tag.TAG_COMPOUND),blocks=root.getList("blocks",Tag.TAG_COMPOUND);
                List<BlockState> palette=new ArrayList<>();for(int i=0;i<tags.size();i++)palette.add(state(tags.getCompound(i)));
                List<SectBlueprintPlacement.Cell> result=new ArrayList<>();
                for(int i=0;i<blocks.size();i++) {
                    CompoundTag cell=blocks.getCompound(i);ListTag p=cell.getList("pos",Tag.TAG_INT);
                    result.add(new SectBlueprintPlacement.Cell(new BlockPos(p.getInt(0),p.getInt(1),p.getInt(2)),palette.get(cell.getInt("state")),null));
                }
                return List.copyOf(result);
            } catch(Exception ex) { throw new IllegalStateException(ex); }
        });
    }
    static final SectBlueprintPlacement.Assets ASSETS=new SectBlueprintPlacement.Assets() {
        public int minimumY(){return -64;} public int maximumY(){return 320;}
        public BlockState material(String name){
            if(name.startsWith("yuanxian:"))return Blocks.STONE.defaultBlockState();
            try {return net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(),name,false).blockState();}
            catch(com.mojang.brigadier.exceptions.CommandSyntaxException e){throw new IllegalArgumentException(name,e);}
        }
        public List<SectBlueprintPlacement.Cell> cells(SectBlueprint d,SectBlueprint.Tile tile){return SectCompoundRealizationTest.cells(tile);}
    };
    static class Memory implements SectBlueprintPlacement.Sink {
        final Map<BlockPos,BlockState> blocks=new HashMap<>();final BoundingBox allowed;
        Memory(BoundingBox allowed){this.allowed=allowed;}
        public BlockState get(BlockPos p){return blocks.getOrDefault(p,p.getY()<50?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState());}
        public void set(BlockPos p,BlockState s,CompoundTag entity){assertTrue(allowed.isInside(p),"写出clip："+p);blocks.put(p.immutable(),s);}
    }
    @Test void allApprovedFormsResolveAndHaveStableChunkLocalRuns() {
        assertEquals(18,SectBlueprint.all().size());
        for(var form:SectBlueprint.all()){
            assertTrue(form.terrain.hasForm(),form.id.toString());
            assertEquals(1,form.terrain.weight(form.entry.getX(),form.entry.getZ()));
            Set<String> materials=new HashSet<>();
            for(int z=0;z<form.depth;z++)for(int x=0;x<form.width;x++)for(boolean land:List.of(true,false))
                form.terrain.forms().visit(x,z,land,(bottom,end,state)->{
                    assertTrue(bottom>=0&&end<=form.maxY+1&&end>bottom);
                    materials.add(state);
                });
            assertTrue(materials.size()>8);
            for(var state:materials)if(state.startsWith("minecraft:"))ASSETS.material(state);
        }
    }
    @Test void actualCarvingsParseIncludingDefaultAndSparseOrientations() throws Exception {
        var catalog = ArchitectureCatalog.get();
        var registry = (MappedRegistry<Block>) BuiltInRegistries.BLOCK;
        var expected = new HashSet<String>();
        synchronized (registry) {
            registry.unfreeze();
            try {
                for (var entry : catalog.family("sect").getAsJsonArray("banks")) {
                    var bank = entry.getAsJsonObject();
                    String id = bank.get("id").getAsString();
                    expected.add(id);
                    var key = ResourceLocation.fromNamespaceAndPath("yuanxian", id);
                    if (!registry.containsKey(key)) Registry.register(registry, key, SectCourtContent.carving(catalog, bank));
                }
            } finally {
                registry.freeze();
            }
        }
        var materials = new HashSet<String>();
        for (var form : SectBlueprint.all()) {
            for (int z = 0; z < form.depth; z++) for (int x = 0; x < form.width; x++)
                form.terrain.forms().visit(x, z, false, (bottom, end, state) -> {
                    if (state.startsWith("yuanxian:sect_detail_")) materials.add(state);
                });
        }
        for (String text : materials) {
            var state = net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(
                    registry.asLookup(), text, false).blockState();
            String id = registry.getKey(state.getBlock()).getPath();
            expected.remove(id);
            var directions = catalog.facings(id);
            var profiles = catalog.profiles(id);
            assertEquals(profiles.size() * directions.size(), state.getBlock().getStateDefinition().getPossibleStates().size(), id);
            var side = directions.stream().filter(d -> text.contains("facing=" + d.getSerializedName()))
                    .findFirst().orElse(directions.getFirst());
            int slot = text.contains("shape=") ? Integer.parseInt(text.substring(text.indexOf("shape=") + 6, text.length()-1)) : 0;
            assertEquals(slot, ShapeGroup.shape(state), text);
            assertSame(profiles.get(slot).shape(0, side), state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), text);
        }
        assertTrue(expected.isEmpty(), "没有用于施工的注册组：" + expected);
    }
    @Test void unalignedChunkClipsMatchTheSameWholeRegionAndAreOrderIndependent(){
        BlockPos base=new BlockPos(-173,60,41);
        BoundingBox region=new BoundingBox(base.getX()+129,-64,base.getZ()+108,base.getX()+160,319,base.getZ()+139);
        Memory whole=new Memory(region);SectBlueprintPlacement.place(data,base,region,(x,z)->50,whole,ASSETS);
        Memory clipped=new Memory(region);
        List<BoundingBox> clips=new ArrayList<>();
        for(int z=Math.floorDiv(region.minZ(),16);z<=Math.floorDiv(region.maxZ(),16);z++)
            for(int x=Math.floorDiv(region.minX(),16);x<=Math.floorDiv(region.maxX(),16);x++)
                clips.add(new BoundingBox(Math.max(region.minX(),x*16),-64,Math.max(region.minZ(),z*16),Math.min(region.maxX(),x*16+15),319,Math.min(region.maxZ(),z*16+15)));
        Collections.reverse(clips);
        for(var box:clips) SectBlueprintPlacement.place(data,base,box,(x,z)->50,clipped,ASSETS);
        assertFalse(whole.blocks.isEmpty());assertEquals(whole.blocks,clipped.blocks);
        Map<BlockPos,BlockState> before=Map.copyOf(clipped.blocks);
        for(var box:clips) SectBlueprintPlacement.place(data,base,box,(x,z)->50,clipped,ASSETS);
        assertEquals(before,clipped.blocks,"重放当前clip不得抬高或改变蓝图");
    }
    @Test void bedsKeepBothHalvesAndFacing() {
        int count=0;
        for(var form:SectBlueprint.all()){
            Map<BlockPos,BlockState> beds=new HashMap<>();
            for(int z=0;z<form.depth;z++)for(int x=0;x<form.width;x++){
                int xx=x,zz=z;
                form.terrain.forms().visit(x,z,false,(bottom,end,state)->{
                    if(state.contains("_bed["))for(int y=bottom;y<end;y++)
                        beds.put(new BlockPos(xx,y,zz),ASSETS.material(state));
                });
            }
            count+=beds.size();
            for(var item:beds.entrySet()){
                var state=item.getValue();
                var direction=state.getValue(net.minecraft.world.level.block.BedBlock.FACING);
                var part=state.getValue(net.minecraft.world.level.block.BedBlock.PART);
                boolean foot=part==net.minecraft.world.level.block.state.properties.BedPart.FOOT;
                var other=beds.get(item.getKey().relative(foot?direction:direction.getOpposite()));
                assertNotNull(other);
                assertEquals(direction,other.getValue(net.minecraft.world.level.block.BedBlock.FACING));
                assertNotEquals(part,other.getValue(net.minecraft.world.level.block.BedBlock.PART));
            }
        }
        assertTrue(count>0);
    }
    @Test void resourceHashDriftIsRejected(){assertThrows(IllegalArgumentException.class,()->SectBlueprint.requireHash(new byte[]{1},"0".repeat(64)));}
}
