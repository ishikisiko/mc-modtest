package com.example.yuanxian.worldplan.runtime;

import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;

/** 离线树形和预览共用画稿。服务端在方块注册完成后才解析调色板。 */
final class TreeForms {
    static final String PATH = "data/yuanxian/worldgen/trees.json.gz";
    record Cell(BlockPos offset, BlockState state, boolean leaf) {}
    record Form(List<List<Cell>> sizes) {}

    private final Map<String, List<Form>> forms = new HashMap<>();
    private final Map<String, String> features = new HashMap<>();
    final double mapleShare;
    final int cliffDrop;
    final double firstBambooLeaf;
    final double bambooLeafChance;

    private static final class Holder {
        static final TreeForms INSTANCE = load();
    }

    static TreeForms get() { return Holder.INSTANCE; }

    private static TreeForms load() {
        try (var stream = new GZIPInputStream(BuiltinResources.open(PATH));
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return new TreeForms(JsonParser.parseReader(reader).getAsJsonObject());
        } catch (IOException e) {
            throw new UncheckedIOException("无法读取源仙树形", e);
        }
    }

    TreeForms(JsonObject data) {
        mapleShare = data.get("donghuang_maple_share").getAsDouble();
        cliffDrop = data.get("cliff_drop").getAsInt();
        var bamboo = data.getAsJsonObject("bamboo");
        firstBambooLeaf = bamboo.get("first_leaf").getAsDouble();
        bambooLeafChance = bamboo.get("leaf_chance").getAsDouble();
        var palette = new ArrayList<BlockState>();
        for (var value : data.getAsJsonArray("palette")) {
            try {
                palette.add(BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(),
                        value.getAsString(), false).blockState());
            } catch (CommandSyntaxException e) {
                throw new IllegalArgumentException("树形包含未知方块：" + value, e);
            }
        }
        for (var entry : data.getAsJsonObject("forms").entrySet()) {
            var choices = new ArrayList<Form>();
            for (var variant : entry.getValue().getAsJsonArray()) {
                var sizes = new ArrayList<List<Cell>>();
                for (var size : variant.getAsJsonArray()) sizes.add(read(size.getAsJsonArray(), palette));
                choices.add(new Form(List.copyOf(sizes)));
            }
            forms.put(entry.getKey(), List.copyOf(choices));
        }
        data.getAsJsonObject("features").entrySet().forEach(e -> features.put(e.getKey(), e.getValue().getAsString()));
    }

    private static List<Cell> read(JsonArray rows, List<BlockState> palette) {
        var cells = new ArrayList<Cell>(rows.size());
        for (var row : rows) {
            var q = row.getAsJsonArray();
            var offset = new BlockPos(q.get(0).getAsInt(), q.get(1).getAsInt(), q.get(2).getAsInt());
            var state = palette.get(q.get(3).getAsInt());
            cells.add(new Cell(offset, state, state.getBlock() instanceof LeavesBlock));
        }
        return List.copyOf(cells);
    }

    List<Form> choices(String kind) { return forms.get(kind); }

    /** 按本世界的注册项匹配，不依靠树干材质猜树种。丛林灌木、巨型云杉和其他模组的树保留各自的生成器。 */
    Map<TreeConfiguration, String> bind(RegistryAccess access) {
        var registry = access.registryOrThrow(Registries.CONFIGURED_FEATURE);
        var lookup = new IdentityHashMap<TreeConfiguration, String>();
        features.forEach((id, kind) -> {
            var feature = registry.get(ResourceLocation.withDefaultNamespace(id));
            if (feature != null && feature.feature() == Feature.TREE && feature.config() instanceof TreeConfiguration tree)
                lookup.put(tree, kind);
        });
        return lookup;
    }
}
