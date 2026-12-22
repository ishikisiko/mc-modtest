package com.example.yuanxian.client.forging.jei;

import com.example.yuanxian.arrayterminal.ArrayBlueprint;
import com.example.yuanxian.arrayterminal.ArrayBlueprint.Cell;
import com.example.yuanxian.arrayterminal.FixedAssembly;
import com.example.yuanxian.enchanting.EnchantingContent;
import com.example.yuanxian.gathering.GatheringTier;
import com.example.yuanxian.golem.GolemContent;
import com.example.yuanxian.machine.ChamberContent;
import com.example.yuanxian.production.ProductionKind;
import com.example.yuanxian.qiankun.QiankunLayout;
import com.example.yuanxian.qiankun.QiankunShape;
import com.example.yuanxian.talisman.array.TalismanArrayContent;
import com.example.yuanxian.talisman.array.TalismanArrayLayout;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** A complete new build, including the core. A replacement is never charged as an additional block. */
record AssemblyJeiRecipe(String id, Component title, List<Cell> cells, List<Material> materials,
                         String note, long parcels) {
    record Material(Item item, int count, boolean optional) {}

    static List<AssemblyJeiRecipe> all() {
        var result = new ArrayList<AssemblyJeiRecipe>();
        for (var family : ArrayBlueprint.Family.values()) {
            var site = new ArrayBlueprint(family, BlockPos.ZERO, Direction.SOUTH);
            for (int tier = 1; tier <= ArrayBlueprint.MAX_TIER; tier++) {
                var cells = site.cells(tier);
                result.add(create(family.name().toLowerCase(Locale.ROOT) + "_" + tier,
                        site.tierName(tier), cells, Set.of(), null, "", 0));
            }
        }
        result.add(qiankun(QiankunShape.rectangle(3, 3, QiankunShape.CORE)));
        result.add(fixed(FixedAssembly.space(BlockPos.ZERO, null), "底座的阵纹基石、货物接口和灵石接口可互换"));
        for (var tier : GatheringTier.values()) result.add(fixed(FixedAssembly.gathering(tier, BlockPos.ZERO), ""));
        for (var kind : ProductionKind.values()) result.add(fixed(FixedAssembly.production(kind, BlockPos.ZERO, Direction.SOUTH),
                kind.mining() ? "采掘头下方须有矿眼或庚金矿母" : ""));
        result.add(fixed(FixedAssembly.enchanting(false, BlockPos.ZERO, Direction.SOUTH), "搭齐后空手右键阵台成型"));
        result.add(fixed(FixedAssembly.enchanting(true, BlockPos.ZERO, Direction.SOUTH), ""));
        result.add(table());
        return List.copyOf(result);
    }

    static AssemblyJeiRecipe qiankun(long parcels) {
        var layout = new QiankunLayout(BlockPos.ZERO, Direction.SOUTH);
        return create("qiankun", Component.literal("乾坤阵"), layout.cells(parcels), Set.of(), null, "", parcels);
    }

    private static AssemblyJeiRecipe fixed(FixedAssembly form, String note) {
        return create(form.id(), form.title(), form.cells(), form.foundation(), form.oreEye(), note, 0);
    }

    private static AssemblyJeiRecipe table() {
        var cells = new ArrayList<Cell>();
        cells.add(new Cell(BlockPos.ZERO, Blocks.ENCHANTING_TABLE.defaultBlockState(), false));
        Block socket = EnchantingContent.SOCKET.get();
        cells.add(new Cell(BlockPos.ZERO.below(), socket.defaultBlockState(), false));
        var shelves = List.of("minecraft:bookshelf", "yuanxian:crystal_shelf", "yuanxian:focus_shelf",
                "yuanxian:seal_rack", "minecraft:bookshelf");
        for (int i = 0; i < shelves.size(); i++) {
            var shelf = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(shelves.get(i)));
            cells.add(new Cell(new BlockPos(i - 2, 0, -2), shelf.defaultBlockState(), false));
        }
        return create("enchanting_table", Component.literal("附魔台·书架示例"), cells, Set.of(), null,
                "书架种类和数量可调整，与台面之间须留空一格", 0);
    }

    private static AssemblyJeiRecipe create(String id, Component title, List<Cell> cells, Set<BlockPos> floor,
                                            BlockPos ore, String note, long parcels) {
        var blocks = new ArrayList<Cell>();
        var counts = new LinkedHashMap<Item, Integer>();
        var options = new LinkedHashMap<Item, Integer>();
        for (var cell : cells) {
            if (cell.air()) continue;
            blocks.add(cell);
            if (cell.item() != Items.AIR) counts.merge(cell.item(), 1, Integer::sum);
            if (cell.chamberSeat() != null) options.merge(ChamberContent.BLOCK.get().asItem(), 1, Integer::sum);
            if (cell.optionalSocket() != null) options.merge(GolemContent.SOCKET.get().asItem(), 1, Integer::sum);
            if (cell.materialFace() != null) {
                options.merge(TalismanArrayContent.part(TalismanArrayLayout.Part.PORT).asItem(), 1, Integer::sum);
            }
        }
        var materials = new ArrayList<Material>();
        counts.forEach((item, count) -> materials.add(new Material(item, count, false)));
        options.forEach((item, count) -> materials.add(new Material(item, count, true)));
        if (!floor.isEmpty()) {
            for (var pos : floor) blocks.add(new Cell(pos, Blocks.STONE_BRICKS.defaultBlockState(), false));
            note += (note.isEmpty() ? "" : "。") + "另需 " + floor.size() + " 格坚实地基，石砖可换";
        }
        if (ore != null) blocks.add(new Cell(ore, ProductionKind.eyeExample(), false));
        return new AssemblyJeiRecipe(id, title, List.copyOf(blocks), List.copyOf(materials), note, parcels);
    }

    int count(Item item) {
        for (var material : materials) if (material.item() == item) return material.count();
        return 0;
    }

    static boolean highlight(Cell cell, Item item) {
        if (item == cell.item()) return true;
        if (cell.chamberSeat() != null && item == ChamberContent.BLOCK.get().asItem()) return true;
        if (cell.optionalSocket() != null && item == GolemContent.SOCKET.get().asItem()) return true;
        return cell.materialFace() != null && item == TalismanArrayContent.part(TalismanArrayLayout.Part.PORT).asItem();
    }
}
