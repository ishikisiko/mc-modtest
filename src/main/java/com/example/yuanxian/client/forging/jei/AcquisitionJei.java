package com.example.yuanxian.client.forging.jei;

import com.example.yuanxian.entity.beast.ProvincialFauna;
import com.example.yuanxian.entity.beast.ProvincialHostiles;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.item.TechniqueManualItem;
import com.example.yuanxian.production.ProductionKind;
import com.example.yuanxian.sim.runtime.economy.ManualSources;
import com.example.yuanxian.spiritstone.SpiritStoneDenominations;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;

final class AcquisitionJei {
    private AcquisitionJei() {}

    static void register(IRecipeRegistration registration) {
        Map<Item, List<Component>> information = new LinkedHashMap<>();
        for (var rule : ProvincialFauna.rules()) addDrops(information, rule.id(), rule.biome(), rule.materials());
        for (var rule : ProvincialHostiles.rules()) addDrops(information, rule.id(), rule.biome(), rule.materials());
        var stones = SpiritStoneDenominations.get().tiers();
        for (var kind : ProductionKind.values()) {
            if (kind.mining()) continue;
            var device = ForgingJeiCategory.stack("yuanxian:" + kind.controllerId());
            var line = Component.literal("凝晶设备 ").append(device.getHoverName())
                    .append("，每小时积累相当于 " + kind.condensationRate() + " 枚下品灵石。需搭好对应聚灵阵并装配凝晶匣。");
            for (int i = 0; i < kind.gradeCount(); i++)
                add(information, stones.get(i).item().toString(), line);
        }
        for (String material : List.of("xuantie_ingot", "chitong_ingot", "edge_tempering_sand"))
            add(information, "yuanxian:" + material, Component.translatable("tooltip.yuanxian.forging_material.source." + material));
        add(information, "yuanxian:basic_breathing_manual",
                Component.literal("州城药铺、铁匠铺、客栈和天衡殿琳琅阁出售吐纳诀。入门时也可以通过传承碑直接学习。"));
        for (var manual : ModItems.MANUALS)
            registration.addItemStackInfo(manual.toStack(), Component.literal("搜功法名可以找到具体的秘籍，每一本的信息页写着它从哪来。"));
        var level = Minecraft.getInstance().level;
        if (level != null) {
            var registries = level.registryAccess();
            Set<ResourceLocation> craftable = new HashSet<>();
            for (var recipe : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
                if (!recipe.id().getNamespace().equals("yuanxian")) continue;
                var id = recipe.value().getResultItem(registries).get(ModDataComponents.TECHNIQUE.get());
                if (id != null) craftable.add(id);
            }
            for (var manual : TechniqueManualItem.creativeStacks(registries)) {
                var id = manual.get(ModDataComponents.TECHNIQUE.get());
                registration.addItemStackInfo(manual, ManualSources.of(registries, id, craftable.contains(id)).stream()
                        .map(Component::literal).toArray(Component[]::new));
            }
        }
        for (String herb : List.of("spirit_leaf", "dew_blossom", "sunroot", "blood_berry", "cloud_fungus", "calm_lotus"))
            add(information, "yuanxian:" + herb, Component.literal("可在药铺购买种苗。手持药材右键灵土栽种，成熟后破坏作物收获同种药材。"));
        add(information, "yuanxian:red_furnace_vine", Component.literal("在下界绯红菌林采集。可种到熔灰土上。"));
        add(information, "yuanxian:star_dew_grass", Component.literal("在末地外岛采集。可种到星砂土上。"));
        for (var recipe : com.example.yuanxian.forging.ForgingRules.get().recipes()) {
            if (recipe.id().startsWith("xuantie_") && (recipe.id().endsWith("helmet") || recipe.id().endsWith("chestplate")
                    || recipe.id().endsWith("leggings") || recipe.id().endsWith("boots") || recipe.id().endsWith("sword") || recipe.id().endsWith("spear")))
                add(information, recipe.pattern(), Component.literal("可在城镇铁匠铺购买器谱，再手持右键研读。"));
        }
        information.forEach((item, lines) -> registration.addIngredientInfo(item, lines.toArray(Component[]::new)));
    }

    private static void addDrops(Map<Item, List<Component>> information, String entity, ResourceLocation biome, List<String> materials) {
        var line = Component.literal("默认掉落 ").append(Component.translatable("entity.yuanxian." + entity)).append(" · ")
                .append(Component.translatable("biome." + biome.getNamespace() + "." + biome.getPath()));
        for (String material : materials) add(information, "yuanxian:" + material, line);
    }

    private static void add(Map<Item, List<Component>> information, String id, Component line) {
        var stack = ForgingJeiCategory.stack(id);
        if (!stack.isEmpty()) information.computeIfAbsent(stack.getItem(), item -> new ArrayList<>()).add(line);
    }
}
