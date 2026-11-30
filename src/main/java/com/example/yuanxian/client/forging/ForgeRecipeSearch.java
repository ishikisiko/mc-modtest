package com.example.yuanxian.client.forging;

import com.example.yuanxian.equipment.immortal.ImmortalEquipmentCatalogue;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

final class ForgeRecipeSearch {
    private static final Map<ResourceLocation, String> SET_NAMES = setNames();

    private ForgeRecipeSearch() { }

    static String query(String text) {
        return text.strip().toLowerCase(Locale.ROOT);
    }

    static boolean matches(ResourceLocation item, String query) {
        return item.toString().contains(query)
                || query(BuiltInRegistries.ITEM.get(item).getDescription().getString()).contains(query)
                || SET_NAMES.getOrDefault(item, "").contains(query);
    }

    private static Map<ResourceLocation, String> setNames() {
        var names = new HashMap<ResourceLocation, String>();
        for (var set : ImmortalEquipmentCatalogue.sets()) {
            for (var armor : set.armor()) {
                names.put(armor.id(), query(set.name()));
                names.put(armor.id().withPrefix("pattern_"), query(set.name()));
            }
        }
        return Map.copyOf(names);
    }
}
