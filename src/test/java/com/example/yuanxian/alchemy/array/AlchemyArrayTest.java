package com.example.yuanxian.alchemy.array;

import com.example.yuanxian.alchemy.array.AlchemyArrayRules.Tier;
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class AlchemyArrayTest {
    @BeforeAll static void bootstrap(){
        if(net.neoforged.fml.loading.LoadingModList.get()==null)
            net.neoforged.fml.loading.LoadingModList.of(List.of(),List.of(),List.of(),List.of(),Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();
    }
    static final class Grid implements AlchemyArrayPattern.View {
        final Map<BlockPos,AlchemyArrayPattern.Part> parts=new HashMap<>();final Set<BlockPos> unloaded=new HashSet<>();
        public boolean loaded(BlockPos p){return !unloaded.contains(p);}
        public AlchemyArrayPattern.Part part(BlockPos p){assertTrue(loaded(p),"Must not query unloaded position");return parts.getOrDefault(p,new AlchemyArrayPattern.Part(AlchemyArrayRules.Role.AIR,Direction.NORTH));}
        void add(BlockPos origin,Direction facing){add(origin, facing, Tier.BRONZE);}
        void add(BlockPos origin, Direction facing, Tier tier) {
            for (var cell : AlchemyArrayRules.get().cells(tier)) {
                parts.put(AlchemyArrayPattern.worldPos(origin, facing, cell),
                        new AlchemyArrayPattern.Part(cell.role(), AlchemyArrayPattern.outward(facing, cell)));
            }
        }
    }
    @Test void fourRotationsPreserveAll27CellsAndOutwardPorts(){
        for(Direction facing:Direction.Plane.HORIZONTAL){Grid g=new Grid();BlockPos root=new BlockPos(-16,80,15);g.add(root,facing);
            assertEquals(27,g.parts.size());assertTrue(AlchemyArrayPattern.check(g,root,facing).formed());
            var output=AlchemyArrayRules.get().cells().stream().filter(c->c.role()==AlchemyArrayRules.Role.OUTPUT).findFirst().orElseThrow();
            assertEquals(-1,output.y(),"Output must allow a vanilla hopper below the array");
            assertEquals(facing.getClockWise(),g.part(AlchemyArrayPattern.worldPos(root,facing,output)).facing());
        }
    }
    @Test void missingCasingBlockedAirWrongPortAndUnloadedBoundaryRejectWithoutReadingUnloadedBlocks(){
        BlockPos root=new BlockPos(15,70,15);Direction facing=Direction.NORTH;
        for(var cell:AlchemyArrayRules.get().cells()){
            Grid g=new Grid();g.add(root,facing);BlockPos p=AlchemyArrayPattern.worldPos(root,facing,cell);
            g.unloaded.add(p);assertFalse(AlchemyArrayPattern.check(g,root,facing).formed());
            g.unloaded.clear();g.parts.put(p,new AlchemyArrayPattern.Part(cell.role()==AlchemyArrayRules.Role.AIR?AlchemyArrayRules.Role.CASING:AlchemyArrayRules.Role.AIR,facing));
            var check=AlchemyArrayPattern.raw(g,root,facing);assertFalse(check.formed());assertEquals(1,check.mismatchCount());assertEquals(cell,AlchemyArrayRules.get().cells().get(check.mismatchIndex()));
        }
        Grid wrong=new Grid();wrong.add(root,facing);var in=AlchemyArrayRules.get().cells().stream().filter(c->c.role()==AlchemyArrayRules.Role.INPUT).findFirst().orElseThrow();
        wrong.parts.put(AlchemyArrayPattern.worldPos(root,facing,in),new AlchemyArrayPattern.Part(in.role(),facing));assertFalse(AlchemyArrayPattern.check(wrong,root,facing).formed());
    }
    @Test void adjacentIndependentRotationsDoNotTriggerFalseSharedOwnership(){
        for(Direction facing:Direction.Plane.HORIZONTAL)for(Direction other:Direction.Plane.HORIZONTAL){
            Grid grid=new Grid();BlockPos first=new BlockPos(0,64,0),second=new BlockPos(5,64,0);grid.add(first,facing);grid.add(second,other);
            assertTrue(AlchemyArrayPattern.check(grid,first,facing).formed());assertTrue(AlchemyArrayPattern.check(grid,second,other).formed());
        }
    }
    @Test void presentationLookupRequiresASyncedOwnerAndStaysWithinTheBakingRegion() {
        BlockPos root=new BlockPos(15,70,15);
        for(Direction facing:Direction.Plane.HORIZONTAL) for(var cell:AlchemyArrayRules.get().allCells()) {
            if(cell.role()==AlchemyArrayRules.Role.AIR)continue;
            BlockPos part=AlchemyArrayPattern.worldPos(root,facing,cell);
            assertTrue(AlchemyArrayPattern.hasPresentationOwner(part,cell.role(),
                    (candidate,direction,required)->candidate.equals(root)&&direction==facing
                            && required == AlchemyArrayRules.get().tier(cell)));
            assertFalse(AlchemyArrayPattern.hasPresentationOwner(part,cell.role(),(candidate,direction,required)-> {
                assertTrue(Math.abs(candidate.getX()-part.getX())<=4);
                assertTrue(Math.abs(candidate.getY()-part.getY())<=1);
                assertTrue(Math.abs(candidate.getZ()-part.getZ())<=4);
                return false; // Missing/removed/unsynchronized controllers leave loose blocks visible.
            }));
        }
        assertFalse(AlchemyArrayPattern.hasPresentationOwner(root,AlchemyArrayRules.Role.AIR,(p,d,t)->true));
    }
    @Test void everyRotationKeepsAccessOpenAndFallsBackWhenAnExpansionLosesItsPort() {
        var rules = AlchemyArrayRules.get();
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            Grid grid = new Grid();
            var root = new BlockPos(15, 70, -16);
            grid.add(root, facing, Tier.CONDENSING);
            for (var cell : rules.allCells()) {
                if (!cell.role().port()) continue;
                var pos = AlchemyArrayPattern.worldPos(root, facing, cell);
                Direction side = AlchemyArrayPattern.outward(facing, cell);
                if (!cell.role().output()) grid.parts.put(pos.relative(side), null); // A hopper on the active side.
                else grid.parts.put(pos.below(), null); // Extract through the floor.
                assertEquals(Tier.CONDENSING, AlchemyArrayPattern.inspect(grid, root, facing).tier());
            }
            for (Tier tier : List.of(Tier.CONDENSING, Tier.RETURN_FLAME)) {
                var port = rules.additions(tier).stream().filter(c -> c.role().port()).findFirst().orElseThrow();
                var pos = AlchemyArrayPattern.worldPos(root, facing, port);
                grid.parts.put(pos, new AlchemyArrayPattern.Part(port.role(), AlchemyArrayPattern.outward(facing, port).getOpposite()));
                var check = AlchemyArrayPattern.inspect(grid, root, facing);
                assertEquals(Tier.values()[tier.ordinal() - 1], check.tier());
                assertEquals(1, check.check(tier).mismatchCount());
                assertEquals(port, rules.allCells().get(check.check(tier).mismatchIndex()));
            }
        }
    }
    @Test void baseHasPriorityOverASharedExpansionAndTwoSharedExpansionsBothFallBack() {
        Grid conflict = new Grid();
        var root = new BlockPos(0, 70, 0);
        var other = root.offset(1, 0, -3);
        var north = Direction.NORTH;
        conflict.add(root, north, Tier.RETURN_FLAME);
        conflict.add(other, north, Tier.BRONZE);
        assertEquals(Tier.BRONZE, AlchemyArrayPattern.inspect(conflict, root, north).tier());
        assertEquals(Tier.BRONZE, AlchemyArrayPattern.inspect(conflict, other, north).tier());

        Grid twoExpansions = new Grid();
        var distant = root.offset(1, 0, -4);
        twoExpansions.add(root, north, Tier.RETURN_FLAME);
        twoExpansions.add(distant, north, Tier.RETURN_FLAME);
        assertEquals(Tier.BRONZE, AlchemyArrayPattern.inspect(twoExpansions, root, north).tier());
        assertEquals(Tier.BRONZE, AlchemyArrayPattern.inspect(twoExpansions, distant, north).tier());
    }
    @Test void continuousRecipeTiersAndExpansionCastingUseTheAuthoredRules() throws IOException {
        var rules = AlchemyArrayRules.get();
        assertEquals(Tier.BRONZE, rules.tier("pozhang"));
        assertEquals(Tier.RETURN_FLAME, rules.tier("ningjin"));
        assertEquals(Tier.CONDENSING, rules.tier("huashen"));
        var resource = AlchemyArrayTest.class.getResourceAsStream("/data/yuanxian/forging/ingots.json");
        JsonArray casting;
        try (var reader = new InputStreamReader(Objects.requireNonNull(resource), StandardCharsets.UTF_8)) {
            // Registry-backed parsing is exercised in the server. This test compares the authored quantities.
            casting = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("expansion_recipes");
        }
        var ingots = new HashMap<String, JsonObject>();
        casting.forEach(element -> {
            var entry = element.getAsJsonObject();
            ingots.put(entry.get("output").getAsString(), entry);
        });
        for (Tier tier : List.of(Tier.RETURN_FLAME, Tier.CONDENSING)) {
            var extra = rules.additions(tier);
            for (var role : extra.stream().map(AlchemyArrayRules.Cell::role).distinct().toList()) {
                if (role == AlchemyArrayRules.Role.CASING) continue;
                String id = "yuanxian:alchemy_array_" + role.name().toLowerCase(Locale.ROOT);
                var recipe = ingots.get(id);
                assertNotNull(recipe, id);
                assertEquals(extra.stream().filter(c -> c.role() == role).count(), recipe.get("count").getAsInt());
                assertEquals(tier == Tier.RETURN_FLAME ? "base" : "condensed",
                        recipe.get("array_tier").getAsString());
            }
        }
    }
    @Test void outputPlanningPreservesComponentsConservesCountsAndNeverPartiallyMutates(){
        ItemStack base=new ItemStack(Items.APPLE,63),special=new ItemStack(Items.APPLE,62);special.set(DataComponents.CUSTOM_NAME,Component.literal("上品"));
        ItemStack result=special.copyWithCount(4);List<ItemStack> outputs=List.of(base,special,ItemStack.EMPTY,ItemStack.EMPTY);
        var planned=AlchemyArrayTransactions.outputPlan(outputs,result,64);assertNotNull(planned);
        assertEquals(63,base.getCount());assertEquals(62,special.getCount());assertEquals(4,result.getCount());
        assertEquals(129,planned.stream().mapToInt(ItemStack::getCount).sum());assertEquals(63,planned.get(0).getCount());assertEquals(64,planned.get(1).getCount());assertTrue(ItemStack.isSameItemSameComponents(result,planned.get(2)));
        assertNull(AlchemyArrayTransactions.outputPlan(List.of(base,new ItemStack(Items.STONE,64),new ItemStack(Items.DIRT,64),new ItemStack(Items.COBBLESTONE,64)),result,64));assertEquals(63,base.getCount());
    }
    @Test void reservedInputsPermitAdditionsButRejectCountReductionAndIdentityReplacement(){
        ItemStack herb=new ItemStack(Items.APPLE,1),fuel=new ItemStack(Items.EMERALD,3);var required=List.of(herb,fuel);
        assertTrue(AlchemyArrayTransactions.reservedPresent(List.of(herb.copyWithCount(64),fuel.copyWithCount(64)),required));
        assertFalse(AlchemyArrayTransactions.reservedPresent(List.of(herb,fuel.copyWithCount(2)),required));
        ItemStack renamed=herb.copy();renamed.set(DataComponents.CUSTOM_NAME,Component.literal("替换"));assertFalse(AlchemyArrayTransactions.reservedPresent(List.of(renamed,fuel),required));
    }
    @Test void malformedSchemaDuplicateCoordinatesFractionalIntervalsAndUnknownFieldsReject()throws Exception{
        String text;try(var stream=AlchemyArrayTest.class.getResourceAsStream("/data/yuanxian/alchemy/array.json")){text=new String(Objects.requireNonNull(stream).readAllBytes(),StandardCharsets.UTF_8);}
        assertEquals(27,AlchemyArrayRules.parse(new StringReader(text)).cells().size());
        JsonObject original=JsonParser.parseString(text).getAsJsonObject();
        for(String field:List.of("version","smoke_interval_ticks","light_level","assembly_ticks")){
            JsonObject bad=original.deepCopy();bad.addProperty(field,1.5);assertThrows(IllegalArgumentException.class,()->AlchemyArrayRules.parse(new StringReader(bad.toString())));
        }
        for(String field:List.of("ring_speed_degrees","core_speed_degrees","core_bob")){
            JsonObject bad=original.deepCopy();bad.addProperty(field,-0.01);assertThrows(IllegalArgumentException.class,()->AlchemyArrayRules.parse(new StringReader(bad.toString())));
            JsonObject wrongType=original.deepCopy();wrongType.addProperty(field,"fast");assertThrows(IllegalArgumentException.class,()->AlchemyArrayRules.parse(new StringReader(wrongType.toString())));
        }
        JsonObject tooFast=original.deepCopy();tooFast.addProperty("core_speed_degrees",20.01);assertThrows(IllegalArgumentException.class,()->AlchemyArrayRules.parse(new StringReader(tooFast.toString())));
        JsonObject tooHigh=original.deepCopy();tooHigh.addProperty("core_bob",0.26);assertThrows(IllegalArgumentException.class,()->AlchemyArrayRules.parse(new StringReader(tooHigh.toString())));
        JsonObject duplicate=original.deepCopy();duplicate.getAsJsonArray("cells").set(1,duplicate.getAsJsonArray("cells").get(0));assertThrows(IllegalArgumentException.class,()->AlchemyArrayRules.parse(new StringReader(duplicate.toString())));
        JsonObject unknown=original.deepCopy();unknown.addProperty("extra",1);assertThrows(IllegalArgumentException.class,()->AlchemyArrayRules.parse(new StringReader(unknown.toString())));
        assertThrows(IllegalArgumentException.class,()->AlchemyArrayRules.parse(new StringReader(text.replace("\"version\": 2","\"version\": 2, \"version\": 2"))));
    }
    @Test void mixedQualityPlanIsAtomicAndAnAllFailedBatchNeedsNoOutputSpace(){
        var ordinary=new ItemStack(Items.APPLE,3);var special=ordinary.copyWithCount(2);special.set(DataComponents.CUSTOM_NAME,Component.literal("极品"));
        var empty=List.of(ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY);
        var plan=AlchemyArrayTransactions.outputPlan(empty,List.of(ordinary,special),64);
        assertNotNull(plan);assertEquals(5,plan.stream().mapToInt(ItemStack::getCount).sum());
        assertFalse(ItemStack.isSameItemSameComponents(plan.get(0),plan.get(1)));
        var full=List.of(new ItemStack(Items.STONE,64),new ItemStack(Items.DIRT,64),new ItemStack(Items.COBBLESTONE,64),new ItemStack(Items.APPLE,63));
        assertNull(AlchemyArrayTransactions.outputPlan(full,List.of(ordinary,special),64));
        assertEquals(63,full.get(3).getCount());assertEquals(3,ordinary.getCount());assertEquals(2,special.getCount());
        var failed=AlchemyArrayTransactions.outputPlan(full,List.of(),64);
        assertNotNull(failed);for(int i=0;i<4;i++)assertTrue(ItemStack.matches(full.get(i),failed.get(i)));
    }

}
