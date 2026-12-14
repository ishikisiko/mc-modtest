package com.example.yuanxian.player;

import com.example.yuanxian.forging.ForgeMark;
import com.example.yuanxian.forging.WorkshopEquipment;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.resources.BuiltinResources;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** The same repairable items as forged equipment, with a provenance flag for orders. */
public final class StarterGear {
    private static final String RESOURCE = "data/yuanxian/player/starter_gear.json";
    private static final String ISSUED = "yuanxian_starter_gear";
    private static final Codec<Kit> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.intRange(1, 4).fieldOf("quality").forGetter(Kit::quality),
            ResourceLocation.CODEC.listOf().validate(ids -> ids.isEmpty() || ids.size() > 16
                    || new HashSet<>(ids).size() != ids.size()
                    ? DataResult.error(() -> "Invalid starter equipment list") : DataResult.success(ids))
                    .fieldOf("items").forGetter(Kit::items)).apply(builder, Kit::new));

    private record Kit(int quality, List<ResourceLocation> items) {}
    private static final class Definition {
        private static final Kit KIT = load();
    }

    private StarterGear() {}

    private static Kit load() {
        try (var input = BuiltinResources.open(RESOURCE);
             var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            return CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
        } catch (IOException | RuntimeException error) {
            throw new IllegalStateException("无法加载开局装备：" + RESOURCE, error);
        }
    }

    public static List<ItemStack> create() {
        var kit = Definition.KIT;
        return kit.items().stream().map(id -> {
            var stack = new ItemStack(BuiltInRegistries.ITEM.get(id));
            if (WorkshopEquipment.craft(stack).isEmpty() || stack.getMaxStackSize() != 1) {
                throw new IllegalStateException("开局装备必须是可修补的锻器成品：" + id);
            }
            stack.set(ModDataComponents.FORGE_MARK.get(), ForgeMark.uninfused(kit.quality()));
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(ISSUED, true));
            return stack;
        }).toList();
    }

    public static boolean isIssued(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBoolean(ISSUED);
    }
}
