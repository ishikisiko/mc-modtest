package com.example.yuanxian.client.forging.jei;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** A read-only explanation of a real workstation operation. 淬体这类不出物品的工序，output 为空。 */
record WorkstationJeiRecipe(String id, Component operation, Map<String, Integer> costs,
                            ItemStack output, String station, String learningItem, List<Component> notes,
                            List<ItemStack> alternativeInputs, List<ItemStack> coProducts) {
    WorkstationJeiRecipe(String id, Component operation, Map<String, Integer> costs, ItemStack output,
                         String station, String learningItem, List<Component> notes, List<ItemStack> alternativeInputs) {
        this(id,operation,costs,output,station,learningItem,notes,alternativeInputs,List.of());
    }
    WorkstationJeiRecipe(String id, Component operation, Map<String, Integer> costs, ItemStack output,
                         String station, String learningItem, List<Component> notes) {
        this(id, operation, costs, output, station, learningItem, notes, List.of());
    }

    WorkstationJeiRecipe {
        costs = Collections.unmodifiableMap(new LinkedHashMap<>(costs));
        notes = List.copyOf(notes);
        alternativeInputs = List.copyOf(alternativeInputs);
        coProducts = List.copyOf(coProducts);
        if (costs.isEmpty()) throw new IllegalArgumentException("Empty workstation recipe " + id);
    }
}
