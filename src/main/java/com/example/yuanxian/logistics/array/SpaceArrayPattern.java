package com.example.yuanxian.logistics.array;

import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.spiritstone.SpiritStoneInterfaceContent;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

final class SpaceArrayPattern {
    record Cell(BlockPos offset, Set<SpaceArrayContent.Part> accepts) {}
    static final int LOWER_DECK_Y = -2;
    private static final int TOP_Y = 1;
    private static final List<Cell> CELLS = load();
    static final List<Cell> INTERFACE_CELLS = CELLS.stream()
            .filter(cell -> cell.accepts().contains(SpaceArrayContent.Part.PORT)).toList();

    private SpaceArrayPattern() {}

    static List<Cell> cells() { return CELLS; }

    static BlockPos mismatch(Level level, BlockPos origin) {
        for (var cell : CELLS) {
            var pos = origin.offset(cell.offset());
            if (!level.hasChunkAt(pos)) return pos;
            var actual = part(level.getBlockState(pos));
            if (actual == null || !cell.accepts().contains(actual)) return pos;
        }
        return null;
    }

    static SpaceArrayContent.Part part(BlockState state) {
        if (state.getBlock() instanceof SpaceArrayBlock block) return block.part();
        return state.is(SpiritStoneInterfaceContent.BLOCK.get()) ? SpaceArrayContent.Part.FUEL : null;
    }

    static SpaceArrayCoreEntity owner(Level level, BlockPos port) {
        SpaceArrayCoreEntity found = null;
        for (var cell : INTERFACE_CELLS) {
            var origin = port.subtract(cell.offset());
            if (!level.hasChunkAt(origin) || !(level.getBlockEntity(origin) instanceof SpaceArrayCoreEntity core)
                    || mismatch(level, origin) != null) continue;
            if (found != null) return null;
            found = core;
        }
        return found;
    }

    private static List<Cell> load() {
        try (var in = BuiltinResources.open("data/yuanxian/space_array/pattern.json");
             var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            var root = JsonParser.parseReader(reader).getAsJsonObject();
            var legend = root.getAsJsonObject("legend");
            var cells = new ArrayList<Cell>();
            var levels = new HashSet<Integer>();
            for (var layer : root.getAsJsonArray("layers")) {
                var data = layer.getAsJsonObject();
                int y = data.get("y").getAsInt();
                var rows = data.getAsJsonArray("rows");
                if (y < LOWER_DECK_Y || y > TOP_Y || !levels.add(y) || rows.size() != 3)
                    throw new IllegalArgumentException("Bad array layer");
                for (int z = 0; z < rows.size(); z++) {
                    var row = rows.get(z).getAsString();
                    if (row.length() != 3) throw new IllegalArgumentException("Bad array row");
                    for (int x = 0; x < row.length(); x++) {
                        char symbol = row.charAt(x);
                        if (symbol == '.') continue;
                        var roles = EnumSet.noneOf(SpaceArrayContent.Part.class);
                        for (var role : legend.getAsJsonArray(Character.toString(symbol))) {
                            roles.add(SpaceArrayContent.Part.valueOf(role.getAsString().toUpperCase(Locale.ROOT)));
                        }
                        if (roles.isEmpty()) throw new IllegalArgumentException("Empty array role");
                        cells.add(new Cell(new BlockPos(x - 1, y, z - 1), Set.copyOf(roles)));
                    }
                }
            }
            if (levels.size() != TOP_Y - LOWER_DECK_Y + 1
                    || cells.stream().noneMatch(cell -> cell.offset().equals(BlockPos.ZERO)
                    && cell.accepts().equals(Set.of(SpaceArrayContent.Part.CORE)))) {
                throw new IllegalArgumentException("Missing array layers or origin");
            }
            return List.copyOf(cells);
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Cannot read the space array pattern", e);
        }
    }
}
