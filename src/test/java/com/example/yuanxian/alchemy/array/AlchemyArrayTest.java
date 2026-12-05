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
        public Iterable<BlockPos> controllers(BlockPos min, BlockPos max) {
            return parts.entrySet().stream().filter(e -> e.getValue() != null
                    && e.getValue().role() == AlchemyArrayRules.Role.CONTROLLER).map(Map.Entry::getKey).toList();
        }
        void add(BlockPos origin,Direction facing){add(origin, facing, Tier.BRONZE);}
        void add(BlockPos origin, Direction facing, Tier tier) {
            for (var cell : AlchemyArrayRules.get().cells(tier)) {
                parts.put(AlchemyArrayPattern.worldPos(origin, facing, cell),
                        new AlchemyArrayPattern.Part(cell.role(), AlchemyArrayPattern.outward(facing, cell)));
            }
        }
    }
    @Test void everyExposedPlatformCellExceptTheControllerAcceptsAUniversalChamber() {
        var origin = new BlockPos(5, 75, -12);
        int[] sizes = {15, 31, 43};
        for (var dir : Direction.Plane.HORIZONTAL) for (var tier : AlchemyArrayRules.FORMATIONS) {
            var grid = new Grid();
            grid.add(origin, dir, tier);
            var seats = AlchemyArrayPattern.chamberSeats(origin, dir, tier);
            assertEquals(sizes[tier.ordinal() - 1], seats.size());
            for (var seat : seats) {
                assertEquals(origin.getY(), seat.pos().getY());
                assertNotEquals(origin, seat.pos());
                assertFalse(grid.parts.containsKey(seat.pos().relative(seat.face())));
                grid.parts.put(seat.pos(), new AlchemyArrayPattern.Part(AlchemyArrayRules.Role.CASING, seat.face(), false, true));
            }
            assertEquals(tier, AlchemyArrayPattern.inspect(grid, origin, dir).tier());
            var seat = seats.getFirst();
            grid.parts.put(seat.pos(), new AlchemyArrayPattern.Part(AlchemyArrayRules.Role.CASING,
                    seat.face().getOpposite(), false, true));
            assertFalse(AlchemyArrayPattern.inspect(grid, origin, dir).check(tier).formed());
        }
    }

    @Test void allThreeBlueprintsFormInEveryRotationWithAccessiblePorts() {
        var rules = AlchemyArrayRules.get();
        var root = new BlockPos(15, 70, -16);
        for (Direction facing : Direction.Plane.HORIZONTAL) for (Tier tier : AlchemyArrayRules.FORMATIONS) {
            Grid grid = new Grid();
            grid.add(root, facing, tier);
            assertEquals(tier.ordinal() * 2 + 1, rules.radius(tier));
            assertEquals(rules.cells(tier).size(), grid.parts.size());
            for (var cell : rules.cells(tier)) {
                if (!cell.modular()) continue;
                var pos = AlchemyArrayPattern.worldPos(root, facing, cell);
                var side = AlchemyArrayPattern.outward(facing, cell);
                assertFalse(grid.parts.containsKey(pos.relative(side)), "The socket face must be accessible");
                if (cell.role().output()) assertFalse(grid.parts.containsKey(pos.below()));
            }
            var assembly = AlchemyArrayPattern.inspect(grid, root, facing);
            assertEquals(tier, assembly.tier());
            assertEquals((1 << switch (tier) {
                case BRONZE -> 4;
                case RETURN_FLAME -> 8;
                case CONDENSING -> 14;
                default -> 0;
            }) - 1, assembly.fittedBays());
        }
    }

    @Test void unloadedWrongFacingObstructedAndMissingPartsAreRejected() {
        var rules = AlchemyArrayRules.get();
        var origin = new BlockPos(15, 70, 15);
        var facing = Direction.NORTH;
        for (Tier tier : AlchemyArrayRules.FORMATIONS) {
            var cells = rules.cells(tier);
            for (var role : List.of(AlchemyArrayRules.Role.CASING, AlchemyArrayRules.Role.AIR)) {
                Grid grid = new Grid();
                grid.add(origin, facing, tier);
                var cell = cells.stream().filter(c -> c.role() == role).findFirst().orElseThrow();
                var pos = AlchemyArrayPattern.worldPos(origin, facing, cell);
                grid.unloaded.add(pos);
                assertFalse(AlchemyArrayPattern.inspect(grid, origin, facing).check(tier).formed());
                grid.unloaded.clear();
                var wrong = role == AlchemyArrayRules.Role.AIR ? AlchemyArrayRules.Role.CASING : AlchemyArrayRules.Role.AIR;
                grid.parts.put(pos, new AlchemyArrayPattern.Part(wrong, facing));
                var check = AlchemyArrayPattern.inspect(grid, origin, facing).check(tier);
                assertFalse(check.formed());
                assertEquals(1, check.mismatchCount());
                assertEquals(cell, cells.get(check.mismatchIndex()));
            }
            for (var anchor : cells) {
                if (anchor.modular() || (anchor.role() != AlchemyArrayRules.Role.RETURN_PIPE
                        && anchor.role() != AlchemyArrayRules.Role.CONDENSER)) continue;
                Grid capped = new Grid();
                capped.add(origin, facing, tier);
                capped.parts.put(AlchemyArrayPattern.worldPos(origin, facing, anchor),
                        new AlchemyArrayPattern.Part(AlchemyArrayRules.Role.CASING, facing));
                assertFalse(AlchemyArrayPattern.inspect(capped, origin, facing).check(tier).formed());
            }
            Grid grid = new Grid();
            grid.add(origin, facing, tier);
            var bay = cells.stream().filter(AlchemyArrayRules.Cell::modular).findFirst().orElseThrow();
            var pos = AlchemyArrayPattern.worldPos(origin, facing, bay);
            grid.parts.put(pos, new AlchemyArrayPattern.Part(bay.role(),
                    AlchemyArrayPattern.outward(facing, bay).getOpposite()));
            assertFalse(AlchemyArrayPattern.inspect(grid, origin, facing).check(tier).formed());
            grid.parts.put(pos, new AlchemyArrayPattern.Part(AlchemyArrayRules.Role.CASING, facing));
            var covered = AlchemyArrayPattern.inspect(grid, origin, facing);
            assertEquals(tier, covered.tier());
            assertEquals(0, covered.fittedBays() & 1 << bay.bay());
        }
    }

    @Test void completeFurnacesCannotShareTheirBases() {
        Grid grid = new Grid();
        var origin = new BlockPos(0, 70, 0);
        var north = Direction.NORTH;
        for (var root : List.of(origin, origin.east(6))) {
            grid.add(root, north);
            for (var bay : AlchemyArrayRules.get().cells().stream().filter(AlchemyArrayRules.Cell::modular).toList())
                grid.parts.put(AlchemyArrayPattern.worldPos(root, north, bay),
                        new AlchemyArrayPattern.Part(AlchemyArrayRules.Role.CASING, north));
        }
        assertEquals(Tier.NONE, AlchemyArrayPattern.inspect(grid, origin, north).tier());
        assertEquals(Tier.NONE, AlchemyArrayPattern.inspect(grid, origin.east(6), north).tier());

        Grid independent = new Grid();
        independent.add(origin, north);
        independent.add(origin.east(7), north);
        assertEquals(Tier.BRONZE, AlchemyArrayPattern.inspect(independent, origin, north).tier());
        assertEquals(Tier.BRONZE, AlchemyArrayPattern.inspect(independent, origin.east(7), north).tier());
    }

    @Test void componentAndCoverLookupUseTheMatchingSyncedTier() {
        var root = new BlockPos(15, 70, 15);
        for (Direction front : Direction.Plane.HORIZONTAL) for (Tier tier : AlchemyArrayRules.FORMATIONS) {
            var cell = AlchemyArrayRules.get().cells(tier).stream().filter(AlchemyArrayRules.Cell::modular)
                    .findFirst().orElseThrow();
            var part = AlchemyArrayPattern.worldPos(root, front, cell);
            assertTrue(AlchemyArrayPattern.hasPresentationOwner(part, cell.role(),
                    (candidate, direction, required) -> candidate.equals(root) && direction == front && required == tier));
            assertTrue(AlchemyArrayPattern.hasPresentationOwner(part, AlchemyArrayRules.Role.CASING,
                    (candidate, direction, required) -> candidate.equals(root) && direction == front && required == tier));
            assertFalse(AlchemyArrayPattern.hasPresentationOwner(part, cell.role(), (p, d, t) -> false));
        }
        assertFalse(AlchemyArrayPattern.hasPresentationOwner(root, AlchemyArrayRules.Role.AIR, (p, d, t) -> true));
    }

    @Test void recipeTiersStillFollowTheAuthoredRules() {
        var rules = AlchemyArrayRules.get();
        assertEquals(Tier.BRONZE, rules.tier("pozhang"));
        assertEquals(Tier.RETURN_FLAME, rules.tier("ningjin"));
        assertEquals(Tier.CONDENSING, rules.tier("huashen"));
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
        assertFalse(AlchemyArrayRules.parse(new StringReader(text)).cells().isEmpty());
        var original = JsonParser.parseString(text).getAsJsonObject();
        for (String field : List.of("version", "light_level", "assembly_ticks")) {
            var bad = original.deepCopy();
            bad.addProperty(field, 1.5);
            assertThrows(IllegalArgumentException.class, () -> AlchemyArrayRules.parse(new StringReader(bad.toString())));
        }
        var duplicate = original.deepCopy();
        var cells = duplicate.getAsJsonObject("layouts").getAsJsonObject("bronze").getAsJsonArray("cells");
        cells.set(1, cells.get(0));
        assertThrows(IllegalArgumentException.class, () -> AlchemyArrayRules.parse(new StringReader(duplicate.toString())));
        var unknown = original.deepCopy();
        unknown.addProperty("extra", 1);
        assertThrows(IllegalArgumentException.class, () -> AlchemyArrayRules.parse(new StringReader(unknown.toString())));
        assertThrows(IllegalArgumentException.class, () -> AlchemyArrayRules.parse(
                new StringReader(text.replace("\"version\": 3", "\"version\": 3, \"version\": 3"))));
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
