package com.example.yuanxian.client.manor;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.manor.ManorCatalog;
import java.util.HashSet;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

@EventBusSubscriber(modid=YuanxianMod.MOD_ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class ManorModelEvents {
    @SubscribeEvent public static void loaders(ModelEvent.RegisterGeometryLoaders event){
        event.register(ResourceLocation.fromNamespaceAndPath("yuanxian","procedural_books"),com.example.yuanxian.client.qianji.ProceduralBooksModel.Loader.INSTANCE);
    }
    @SubscribeEvent public static void models(ModelEvent.ModifyBakingResult event){
        var ids=new HashSet<ResourceLocation>();var catalog=ManorCatalog.get();
        for(var material:catalog.materials)if(!material.opaque())ids.add(ResourceLocation.fromNamespaceAndPath("yuanxian",material.id()));
        for(var bank:catalog.banks)if(bank.profiles().stream().anyMatch(p->!p.translucentMaterials().isEmpty()))ids.add(ResourceLocation.fromNamespaceAndPath("yuanxian",bank.id()));
        var qianji=com.example.yuanxian.qianji.QianjiCatalog.get();
        for(var material:qianji.materials)if(!material.opaque())ids.add(ResourceLocation.fromNamespaceAndPath("yuanxian",material.id()));
        for(var bank:qianji.banks)if(bank.profiles().stream().anyMatch(p->!p.translucentMaterials().isEmpty()))ids.add(ResourceLocation.fromNamespaceAndPath("yuanxian",bank.id()));
        for(var bank:com.example.yuanxian.wilderness.landmark.LandmarkContent.BANKS)if(bank.profiles().stream().anyMatch(p->!p.translucentMaterials().isEmpty()))ids.add(ResourceLocation.fromNamespaceAndPath("yuanxian",bank.id()));
        event.getModels().replaceAll((key,model)->ids.contains(key.id())&&!key.variant().equals("inventory")?new ManorGlassModel(model):model);
    }
    private ManorModelEvents(){ }
}
