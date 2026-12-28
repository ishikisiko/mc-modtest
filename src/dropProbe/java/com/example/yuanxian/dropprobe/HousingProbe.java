package com.example.yuanxian.dropprobe;

import com.example.yuanxian.courtyard.CourtyardAssemblyBlock;
import com.example.yuanxian.housing.*;
import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.talisman.TravelPoint;
import com.google.gson.*;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import net.minecraft.commands.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SaplingBlock;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** 仅在隔离测试世界使用。联机观察读取真实存档，入岛、离岛、选房均由客户端操作。 */
final class HousingProbe {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

    static void register() { NeoForge.EVENT_BUS.addListener(HousingProbe::commands); }
    private static void commands(RegisterCommandsEvent event) {
        var root = Commands.literal("housing_probe").requires(source -> source.hasPermission(4));
        for (String action : List.of("info", "status", "readback", "orchard")) {
            root.then(Commands.literal(action).executes(c -> run(c.getSource(), action, 0)));
        }
        root.then(Commands.literal("template").then(Commands.argument("index", IntegerArgumentType.integer(0, 11))
                .executes(c -> run(c.getSource(), "template", IntegerArgumentType.getInteger(c, "index")))));
        event.getDispatcher().register(root);
    }

    private static void check(JsonArray rows, String name, boolean passed) {
        var row = new JsonObject();
        row.addProperty("name", name);
        row.addProperty("passed", passed);
        rows.add(row);
        if (!passed) throw new IllegalStateException(name);
    }

    private static int run(CommandSourceStack source, String action, int index) {
        var report = new JsonObject();
        var checks = new JsonArray();
        report.add("checks", checks);
        try {
            var server = source.getServer();
            var level = server.getLevel(DongtianTravel.LEVEL);
            check(checks, "shared_void", level != null && level.dimensionType().bedWorks() && level.dimensionType().natural());
            switch (action) {
                case "info" -> {
                    var sites = new JsonArray();
                    for (var site : CityResidency.sites(server.overworld())) {
                        var row = new JsonObject();
                        row.addProperty("city", site.city().cityId());
                        row.add("origin", coordinates(site.origin()));
                        row.add("steward", coordinates(site.steward()));
                        row.addProperty("width", site.plot().width());
                        row.addProperty("depth", site.plot().depth());
                        check(checks, site.city().cityId() + "_quarter", site.plot().width() * site.plot().depth() == 1152);
                        sites.add(row);
                    }
                    report.add("sites", sites);
                    check(checks, "seven_wards", sites.size() == 7);
                    check(checks, "six_choices", HousingTemplates.players().size() == 6);
                    report.add("choices", JSON.toJsonTree(HousingTemplates.players().stream().map(h -> HousingTemplates.all().indexOf(h)).toList()));
                }
                case "status", "readback" -> status(source, level, report, checks, action.equals("readback"));
                case "template" -> template(level, index, report, checks);
                case "orchard" -> orchard(level, report, checks);
                default -> throw new IllegalArgumentException(action);
            }
            report.addProperty("status", "passed");
        } catch (Exception e) {
            report.addProperty("status", "failed");
            report.addProperty("error", e.toString());
        }
        try {
            Files.writeString(Path.of("housing-probe-" + action + "-" + index + ".json"), JSON.toJson(report));
        } catch (java.io.IOException error) {
            throw new IllegalStateException(error);
        }
        source.sendSuccess(() -> Component.literal("HOUSING_PROBE " + report), false);
        return report.has("error") ? 0 : 1;
    }

    private static JsonArray coordinates(BlockPos pos) {
        var result = new JsonArray();
        result.add(pos.getX());
        result.add(pos.getY());
        result.add(pos.getZ());
        return result;
    }

    private static JsonObject position(TravelPoint p) {
        var result = new JsonObject();
        result.addProperty("dimension", p.dimension().toString());
        result.addProperty("x", p.x());
        result.addProperty("y", p.y());
        result.addProperty("z", p.z());
        result.addProperty("yaw", p.yaw());
        result.addProperty("pitch", p.pitch());
        return result;
    }

    private static void status(CommandSourceStack source, ServerLevel level, JsonObject report, JsonArray checks,
                               boolean verify) throws Exception {
        var player = source.getPlayerOrException();
        var raw = HousingSavedData.get(source.getServer()).save(new CompoundTag(), source.registryAccess());
        var rows = raw.getList("islands", Tag.TAG_COMPOUND);
        report.addProperty("player", player.getScoreboardName());
        report.addProperty("dimension", player.level().dimension().location().toString());
        report.add("position", position(TravelPoint.at(player)));
        report.addProperty("stack", player.getMainHandItem().getCount());
        report.addProperty("item", BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()).toString());
        report.addProperty("islands", rows.size());
        var currency = BuiltInRegistries.ITEM.get(ResourceLocation.parse(HousingConfig.CURRENCY.get()));
        report.addProperty("currency", player.getInventory().countItem(currency));
        report.addProperty("fee", HousingConfig.BUILD_COST.get());
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.getCompound(i);
            if (!row.getUUID("owner").equals(player.getUUID())) continue;
            int index = row.getInt("index");
            report.addProperty("index", index);
            report.addProperty("terrain", row.getInt("terrain_cursor"));
            if (row.contains("outside")) {
                var point = TravelPoint.CODEC.parse(NbtOps.INSTANCE, row.get("outside")).getOrThrow();
                report.add("outside", position(point));
            }
            var build = row.getCompound("build");
            report.addProperty("state", row.contains("build") ? build.getString("status") : "empty");
            report.addProperty("house", build.getString("house"));
            report.addProperty("turn", build.getInt("turn"));
            report.addProperty("cursor", build.getInt("cursor"));
            report.addProperty("x", build.getInt("offset_x"));
            report.addProperty("z", build.getInt("offset_z"));
            if (!verify) return;
            check(checks, "construction_completed", "built".equals(build.getString("status")));
            try (var in = BuiltinResources.open("data/yuanxian/housing/island.json")) {
                var plan = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                int spacing = plan.get("spacing").getAsInt(), columns = plan.get("per_row").getAsInt();
                var base = new BlockPos(index % columns * spacing, plan.get("height").getAsInt(), index / columns * spacing);
                var template = HousingTemplates.get(build.getString("house"));
                verify(level, template, base.offset(build.getInt("offset_x"), 0, build.getInt("offset_z")),
                        build.getInt("turn"), report, checks);
            }
            return;
        }
        if (verify) throw new IllegalStateException("玩家没有浮岛");
    }

    private static void verify(ServerLevel level, HousingTemplates.Template t, BlockPos root, int turn,
                               JsonObject report, JsonArray checks) {
        int mismatches = 0;
        for (var cell : t.blocks().entrySet()) {
            var p = root.offset(HousingTemplates.rotate(cell.getKey(), t.info().width(), t.info().depth(), turn));
            var expected = cell.getValue().rotate(HousingTemplates.rotation(turn));
            var actual = level.getBlockState(p);
            if (actual.equals(expected)) continue;
            if (mismatches++ == 0) report.addProperty("first_difference", p + ": " + actual + " expected " + expected);
        }
        report.addProperty("cells", t.blocks().size());
        report.addProperty("mismatches", mismatches);
        check(checks, "exact_registry_template_" + t.info().id(), mismatches == 0);
    }

    private static void template(ServerLevel level, int index, JsonObject report, JsonArray checks) {
        var t = HousingTemplates.get(HousingTemplates.all().get(index).id());
        var root = new BlockPos(-2048 + index * 80, 160, -1024);
        CourtyardAssemblyBlock.beginEdit();
        try {
            for (var unit : t.units()) for (var cell : unit)
                level.setBlock(root.offset(cell.pos()), cell.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        } finally {
            CourtyardAssemblyBlock.endEdit();
        }
        verify(level, t, root, 0, report, checks);
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("yuanxian", "wangquan_" + id));
    }

    private static void orchard(ServerLevel level, JsonObject report, JsonArray checks) {
        var seed = RandomSource.create(20261228L);
        for (int trial = 0; trial < 2; trial++) {
            var root = new BlockPos(-256 + 48 * trial, 96, -256);
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
                level.getChunk((root.getX() >> 4) + x, (root.getZ() >> 4) + z);
            for (var pos : BlockPos.betweenClosed(root.offset(-10, -2, -10), root.offset(10, 16, 10))) {
                if (!level.isEmptyBlock(pos)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18);
            }
            var plant = (SaplingBlock) block("sapling");
            var sapling = plant.defaultBlockState().setValue(SaplingBlock.STAGE, 1);
            level.setBlock(root.below(2), Blocks.STONE.defaultBlockState(), 18);
            level.setBlock(root.below(), Blocks.DIRT.defaultBlockState(), 18);
            check(checks, "reject_dirt_" + trial, !sapling.canSurvive(level, root));
            level.setBlock(root.below(), (trial == 0 ? Blocks.SAND : Blocks.RED_SAND).defaultBlockState(), 18);
            check(checks, "sand_" + trial, sapling.canSurvive(level, root));
            level.setBlock(root, sapling, 18);
            level.setBlock(root.above(), Blocks.GOLD_BLOCK.defaultBlockState(), 18);
            plant.advanceTree(level, root, sapling, seed);
            check(checks, "obstruction_" + trial, level.getBlockState(root).is(plant)
                    && level.getBlockState(root.above()).is(Blocks.GOLD_BLOCK));
            level.setBlock(root.above(), Blocks.AIR.defaultBlockState(), 18);
            plant.advanceTree(level, root, level.getBlockState(root), seed);
            var log = level.getBlockState(root);
            check(checks, "grown_" + trial, log.is(block("log")) && log.is(BlockTags.LOGS) && log.isRandomlyTicking());
            check(checks, "placed_wood_inert_" + trial, !block("log").defaultBlockState().isRandomlyTicking());
            int side = trial == 0 ? 1 : -1;
            for (int i = 0; i < 2; i++) {
                if (i == 1) level.setBlock(root.offset(8 * side, -1, 0), Blocks.WATER.defaultBlockState(), 18);
                for (int tick = 0; tick < 80; tick++) log.randomTick(level, root, seed);
                check(checks, "no_pool_" + trial + "_" + i, clusters(level, root).isEmpty());
            }
            for (int x = 8; x <= 9; x++) for (int z = 0; z <= 1; z++)
                level.setBlock(root.offset(x * side, -1, z), Blocks.WATER.defaultBlockState(), 18);
            for (int tick = 0; tick < 80; tick++) log.randomTick(level, root, seed);
            var fruit = clusters(level, root);
            check(checks, "bearing_" + trial, !fruit.isEmpty() && fruit.stream().allMatch(p -> (p.getX() - root.getX()) * side > 0));
            report.addProperty("clusters_" + trial, fruit.size());
            for (var p : fruit) {
                for (int n = 0; n < 60 && level.getBlockState(p).isRandomlyTicking(); n++)
                    level.getBlockState(p).randomTick(level, p, seed);
                check(checks, "ripe_" + p.toShortString(), level.getBlockState(p).is(block("cluster")) && !level.getBlockState(p).isRandomlyTicking());
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
            }
        }
    }

    private static List<BlockPos> clusters(ServerLevel level, BlockPos root) {
        return BlockPos.betweenClosedStream(root.offset(-9, 0, -9), root.offset(9, 16, 9))
                .filter(pos -> level.getBlockState(pos).is(block("cluster"))).map(BlockPos::immutable).toList();
    }
}
