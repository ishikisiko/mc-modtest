package com.example.yuanxian.wilderness.landmark;

import com.example.yuanxian.furniture.FurnitureContent;
import com.example.yuanxian.manor.ArchitecturalComponent;
import com.example.yuanxian.manor.ShapeGroup;
import com.example.yuanxian.manor.ArchitectureCatalog;
import com.example.yuanxian.manor.ManorPresentation;
import com.example.yuanxian.qianji.QianjiCatalog;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 通用建材与野外整格材质。模型、碰撞、声音和含水由同一份目录给出。 */
public final class LandmarkContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("yuanxian");
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("yuanxian");
    private static final List<Supplier<LandmarkBlock>> STOCK = new ArrayList<>();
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
            var profiles = ArchitectureCatalog.get().profiles(id);
            var lights = new ArrayList<Integer>();
            var sounds = new ArrayList<SoundType>();
            for (var profile : entry.getAsJsonArray("profiles")) {
                var shape = profile.getAsJsonObject();
                lights.add(shape.get("light_level").getAsInt());
                sounds.add(sound(shape.get("sound").getAsString()));
            }
            if (lights.stream().anyMatch(n -> n < 0 || n > 15)) {
                throw new IllegalArgumentException("野外小结构构件组无效：" + id);
            }
            var bank = new QianjiCatalog.Bank(id, List.copyOf(profiles), List.copyOf(lights), Map.of());
            boolean waterside = entry.get("waterlogged").getAsBoolean();
            banks.add(bank);
            var names = new ArrayList<String>();
            for (var name : entry.getAsJsonArray("cuts")) names.add(name.getAsString());
            var block = BLOCKS.register(id, () -> {
                // 细栏杆、薄墙也要挡住水流，并能承托告示牌和拉杆。碰撞仍取建材原形。
                var properties = BlockBehaviour.Properties.of().strength(strength, resistance).forceSolidOn()
                        .lightLevel(state -> bank.lights().get(ShapeGroup.shape(state)));
                return LandmarkBlock.create(bank, List.copyOf(sounds), List.copyOf(names), properties, waterside);
            });
            STOCK.add(block);
            ITEMS.registerItem(id, properties -> new BlockItem(block.get(), properties) {
                @Override public Component getName(ItemStack stack) {
                    return Component.literal(names.get(ManorPresentation.shape(stack)));
                }
            });
        }
        BANKS = List.copyOf(banks);
    }

    public static void displayBuildingMaterials(Consumer<ItemStack> output) {
        var openable = FurnitureContent.names();
        for (var supplier : STOCK) {
            var block = supplier.get();
            var state = block.defaultBlockState();
            var key = block.shapeProperty();
            if (key == null) output.accept(ArchitecturalComponent.stack(state));
            else for (int index : key.getPossibleValues()) {
                var shaped = state.setValue(key, index);
                // 同名的矮柜已有可以打开的方块，创造栏只留那一个。
                if (!openable.contains(block.shapeName(shaped).getString())) output.accept(ArchitecturalComponent.stack(shaped));
            }
        }
    }

    static JsonObject catalog() {
        return ArchitectureCatalog.get().family("wayside");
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
