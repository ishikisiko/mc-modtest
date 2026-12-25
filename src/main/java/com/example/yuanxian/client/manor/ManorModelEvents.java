package com.example.yuanxian.client.manor;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.manor.ArchitectureCatalog;
import com.example.yuanxian.manor.ManorCatalog;
import com.example.yuanxian.qianji.QianjiCatalog;
import java.util.HashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ManorModelEvents {
    @SubscribeEvent public static void loaders(ModelEvent.RegisterGeometryLoaders event) {
        event.register(ResourceLocation.fromNamespaceAndPath("yuanxian", "architecture"),
                new ComponentModel.Loader(Minecraft.getInstance().getResourceManager()));
    }

    @SubscribeEvent public static void models(ModelEvent.ModifyBakingResult event) {
        var materials = new HashSet<ResourceLocation>();
        for (var m : ManorCatalog.get().materials)
            if (!m.opaque()) materials.add(ResourceLocation.fromNamespaceAndPath("yuanxian", m.id()));
        for (var m : QianjiCatalog.get().materials)
            if (!m.opaque()) materials.add(ResourceLocation.fromNamespaceAndPath("yuanxian", m.id()));
        var catalog = ArchitectureCatalog.get();
        for (String id : catalog.ids())
            if (catalog.profiles(id).stream().anyMatch(p -> !p.translucentMaterials().isEmpty()))
                materials.add(ResourceLocation.fromNamespaceAndPath("yuanxian", id));
        var models = event.getModels();
        for (var name : catalog.ids()) {
            var id = ResourceLocation.fromNamespaceAndPath("yuanxian", name);
            if (!BuiltInRegistries.BLOCK.containsKey(id)) continue;
            var block = BuiltInRegistries.BLOCK.get(id);
            for (var state : block.getStateDefinition().getPossibleStates()) {
                var key = BlockModelShaper.stateToModelLocation(id, state);
                if (models.get(key) instanceof ComponentModel component) {
                    models.put(key, component.forState(state));
                }
                // 共用一个入口时原版把整组视为同一外观。实际替换造型、转向时仍需重建区块网格。
                event.getModelBakery().getModelGroups().removeInt(state);
            }
        }
        // 单独覆盖的方块模型也应裁掉相邻玻璃的重合面；物品栏没有相邻方块。
        models.replaceAll((key, model) -> materials.contains(key.id()) && !key.variant().equals("inventory")
                ? new ManorGlassModel(model) : model);
    }

    private ManorModelEvents() {}
}
