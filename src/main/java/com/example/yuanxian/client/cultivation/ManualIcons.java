package com.example.yuanxian.client.cultivation;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.item.TechniqueManualItem;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import org.jetbrains.annotations.Nullable;

/** The backpack model and the learned-technique list use the same artwork rules. */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
public final class ManualIcons {
    public static final int SIZE = 64;
    private static final ResourceLocation CONFIG = id("manual_art.json");
    private static final ResourceLocation PROPERTY = id("manual_style");
    private static volatile Art art = new Art(Map.of(), Map.of(), Map.of());

    private record Style(String name, TechniqueCategory category, float value) {}
    private record Art(Map<String, Style> techniques, Map<String, Style> schools, Map<String, Style> hearts) {}

    private ManualIcons() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            for (var entry : ModItems.MANUALS) {
                TechniqueManualItem manual = entry.get();
                ItemProperties.register(manual, PROPERTY, (stack, level, entity, seed) -> {
                    ResourceLocation techniqueId = stack.get(ModDataComponents.TECHNIQUE.get());
                    var connection = Minecraft.getInstance().getConnection();
                    var registries = level != null ? level.registryAccess()
                            : connection == null ? null : connection.registryAccess();
                    if (techniqueId == null || registries == null) return 0;
                    var technique = ModCultivationRegistries.technique(registries, techniqueId).orElse(null);
                    if (technique == null || technique.grade() != manual.grade()
                            || technique.category() != manual.category()) return 0;
                    Style style = style(techniqueId, technique);
                    return style == null ? 0 : style.value();
                });
            }
        });
    }

    @SubscribeEvent
    public static void registerReloadListener(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) ManualIcons::reload);
    }

    private static void reload(ResourceManager resources) {
        var techniques = new HashMap<String, Style>();
        var schools = new HashMap<String, Style>();
        var hearts = new HashMap<String, Style>();
        try (var reader = resources.openAsReader(CONFIG)) {
            for (var entry : JsonParser.parseReader(reader).getAsJsonArray()) {
                var row = entry.getAsJsonObject();
                var style = new Style(row.get("name").getAsString(),
                        TechniqueCategory.valueOf(row.get("category").getAsString().toUpperCase(Locale.ROOT)),
                        row.get("value").getAsFloat());
                if (row.has("technique")) techniques.put(row.get("technique").getAsString(), style);
                if (row.has("school")) schools.put(row.get("school").getAsString(), style);
                if (row.has("heart")) hearts.put(row.get("heart").getAsString(), style);
            }
        } catch (IOException | RuntimeException failure) {
            throw new IllegalStateException("Cannot load manual artwork " + CONFIG, failure);
        }
        art = new Art(Map.copyOf(techniques), Map.copyOf(schools), Map.copyOf(hearts));
    }

    private static @Nullable Style style(ResourceLocation techniqueId, TechniqueDefinition technique) {
        Art current = art;
        Style exact = current.techniques().get(techniqueId.toString());
        if (exact != null && exact.category() == technique.category()) return exact;
        return switch (technique.category()) {
            case ACTIVE -> technique.school().map(ResourceLocation::toString).map(current.schools()::get).orElse(null);
            case CORE -> HeartTechniques.method(technique)
                    .map(heart -> heart.slot().getSerializedName()).map(current.hearts()::get).orElse(null);
            case MOVEMENT, BODY -> null;
        };
    }

    public static @Nullable ResourceLocation texture(ResourceLocation techniqueId, TechniqueDefinition technique) {
        if (ModCultivationRegistries.BASIC_BREATHING_TECHNIQUE_ID.equals(techniqueId)) {
            return id("textures/item/basic_breathing_manual.png");
        }
        if (technique.grade() < 1 || technique.grade() > 4) return null;
        Style style = style(techniqueId, technique);
        String name = style == null ? technique.category().serializedName() : style.name();
        return id("textures/item/technique_manuals/" + TechniqueManualItem.gradeId(technique.grade()) + "/" + name + ".png");
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, path);
    }
}
