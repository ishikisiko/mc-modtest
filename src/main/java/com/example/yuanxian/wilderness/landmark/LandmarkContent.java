package com.example.yuanxian.wilderness.landmark;

import com.example.yuanxian.manor.ManorCatalog;
import com.example.yuanxian.qianji.QianjiCatalog;
import com.example.yuanxian.qianji.QianjiComponentBlock;
import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 野外小结构的整格材质与细构件。模型、碰撞、声音和含水由同一份切片目录给出。 */
public final class LandmarkContent {
    private static final String CATALOG = "data/yuanxian/wilderness/landmark/components/catalog.json";
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("yuanxian");
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("yuanxian");
    /** 供客户端找出带玻璃的构件。 */
    public static final List<QianjiCatalog.Bank> BANKS;

    static {
        var data = catalog();
        float strength = data.get("strength").getAsFloat(), resistance = data.get("explosion_resistance").getAsFloat();
        for (var row : data.getAsJsonArray("materials")) {
            var material = row.getAsJsonObject();
            int light = material.get("light_level").getAsInt();
            var properties = BlockBehaviour.Properties.of().strength(strength, resistance)
                    .sound(sound(material.get("sound").getAsString())).lightLevel(state -> light);
            ITEMS.registerSimpleBlockItem(BLOCKS.registerSimpleBlock(material.get("id").getAsString(), properties));
        }
        var banks = new ArrayList<QianjiCatalog.Bank>();
        for (var row : data.getAsJsonArray("banks")) {
            var entry = row.getAsJsonObject();
            String id = entry.get("id").getAsString();
            var profiles = new ArrayList<ManorCatalog.Profile>();
            var lights = new ArrayList<Integer>();
            var sounds = new ArrayList<SoundType>();
            for (var profile : entry.getAsJsonArray("profiles")) {
                var shape = profile.getAsJsonObject();
                profiles.add(ManorCatalog.Profile.fromJson(shape));
                lights.add(shape.get("light_level").getAsInt());
                sounds.add(sound(shape.get("sound").getAsString()));
            }
            if (profiles.size() != 32 || lights.stream().anyMatch(n -> n < 0 || n > 15)) {
                throw new IllegalArgumentException("野外小结构构件组无效：" + id);
            }
            var bank = new QianjiCatalog.Bank(id, List.copyOf(profiles), List.copyOf(lights), Map.of());
            boolean waterside = entry.get("waterlogged").getAsBoolean();
            banks.add(bank);
            ITEMS.registerSimpleBlockItem(BLOCKS.register(id, () -> {
                // 细栏杆、薄墙也要挡住水流，并能承托告示牌和拉杆。碰撞仍取切片原形。
                var properties = BlockBehaviour.Properties.of().strength(strength, resistance).forceSolidOn()
                        .lightLevel(state -> bank.lights().get(state.getValue(QianjiComponentBlock.SHAPE)));
                Block block = waterside ? new LandmarkBlock.Waterside(bank, List.copyOf(sounds), properties)
                        : new LandmarkBlock(bank, List.copyOf(sounds), properties);
                return block;
            }));
        }
        BANKS = List.copyOf(banks);
    }

    static JsonObject catalog() {
        try (var in = new InputStreamReader(BuiltinResources.open(CATALOG), StandardCharsets.UTF_8)) {
            var data = JsonParser.parseReader(in).getAsJsonObject();
            if (data.get("schema").getAsInt() != 1) throw new IOException("野外小结构构件目录格式无效");
            return data;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private static SoundType sound(String name) {
        return switch (name) {
            case "wood" -> SoundType.WOOD;
            case "stone" -> SoundType.STONE;
            case "glass" -> SoundType.GLASS;
            case "grass" -> SoundType.GRASS;
            case "wool" -> SoundType.WOOL;
            case "metal" -> SoundType.METAL;
            default -> throw new IllegalArgumentException("野外小结构材质声音无效：" + name);
        };
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }

    private LandmarkContent() {}
}
