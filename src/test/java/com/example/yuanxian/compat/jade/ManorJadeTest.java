package com.example.yuanxian.compat.jade;

import com.example.yuanxian.client.manor.ManorJadeProvider;
import com.example.yuanxian.manor.*;
import java.lang.reflect.Proxy;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import snownee.jade.api.*;
import static org.junit.jupiter.api.Assertions.*;

class ManorJadeTest {
    @BeforeAll static void bootstrap() {
        if(LoadingModList.get()==null)LoadingModList.of(List.of(),List.of(),List.of(),List.of(),Map.of());
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
    }
    @Test void defaultHintShowsTheSemanticNameAndOnlyAnAvailableLocation() {
        var window = LingyueWindow.framed();
        var alone=ManorJadeProvider.hint(window.info(),Optional.empty(),false,false,window.shape());
        assertEquals("manor_part.yuanxian.window",((TranslatableContents)alone.title().getContents()).getKey());
        assertTrue(alone.lines().isEmpty());
        var owned=ManorJadeProvider.hint(window.info(),Optional.of(new ManorLocation.Name("灵岳·镇岳城主府",false)),false,false,window.shape());
        assertEquals(List.of("灵岳·镇岳城主府"),owned.lines().stream().map(c->c.getString()).toList());
    }
    @Test void materialsAndStyleRequireDetailsAndShapeNumbersRequireDebug() {
        var window = LingyueWindow.framed();
        var detailed=ManorJadeProvider.hint(window.info(),Optional.empty(),true,false,window.shape());
        assertEquals(List.of("tooltip.yuanxian.manor_materials","tooltip.yuanxian.manor_style"),
                detailed.lines().stream().map(c->((TranslatableContents)c.getContents()).getKey()).toList());
        var debug=ManorJadeProvider.hint(window.info(),Optional.empty(),false,true,window.shape());
        assertEquals("tooltip.yuanxian.manor_debug",((TranslatableContents)debug.lines().getFirst().getContents()).getKey());
    }
    @Test void cachedServerLocationCannotLeakAcrossPositionsDimensionsOrBlockStates() {
        var pos=new BlockPos(12,63,-25);var dimension=ResourceLocation.withDefaultNamespace("overworld");
        var state=Blocks.OAK_PLANKS.defaultBlockState();var root=new CompoundTag();
        var name=new ManorLocation.Name("灵岳·镇岳城主府",false);
        root.put(ManorJadeDataProvider.DATA,ManorJadeDataProvider.encode(dimension,pos,state,name));
        assertEquals(Optional.of(name),ManorJadeDataProvider.read(root,dimension,pos,state));
        assertTrue(ManorJadeDataProvider.read(root,dimension,pos.east(),state).isEmpty());
        assertTrue(ManorJadeDataProvider.read(root,ResourceLocation.withDefaultNamespace("the_nether"),pos,state).isEmpty());
        assertTrue(ManorJadeDataProvider.read(root,dimension,pos,Blocks.STONE.defaultBlockState()).isEmpty());
        assertTrue(ManorJadeDataProvider.read(new CompoundTag(),dimension,pos,state).isEmpty());
    }
    @Test void actualJadePluginRegistersTheOptionalProvidersAndLocationSetting() {
        var plugin=new ManorJadePlugin();assertNotNull(plugin.getClass().getAnnotation(WailaPlugin.class));
        List<String> calls=new ArrayList<>();
        var common=(IWailaCommonRegistration)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{IWailaCommonRegistration.class},(p,m,a)->{
            assertEquals("registerBlockDataProvider",m.getName());assertInstanceOf(ManorJadeDataProvider.class,a[0]);assertEquals(Block.class,a[1]);calls.add("server");return null;
        });
        var client=(IWailaClientRegistration)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{IWailaClientRegistration.class},(p,m,a)->{
            if(m.getName().equals("registerBlockComponent")) {assertInstanceOf(ManorJadeProvider.class,a[0]);assertEquals(Block.class,a[1]);calls.add("client");}
            else {assertEquals("addConfig",m.getName());assertEquals(ManorJadePlugin.LOCATION,a[0]);assertEquals(true,a[1]);calls.add("config");}return null;
        });
        plugin.register(common);plugin.registerClient(client);assertEquals(List.of("server","client","config"),calls);
        assertTrue(new ManorJadeProvider().getDefaultPriority()>TooltipPosition.HEAD-100,"名称替换必须在 Jade 默认标题之后执行");
    }
    @Test void unrelatedFunctionalBlocksDoNotRequestManorData() {
        var accessor=(BlockAccessor)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{BlockAccessor.class},(p,m,a)->{
            if(m.getName().equals("getBlockState"))return Blocks.FURNACE.defaultBlockState();
            throw new AssertionError("不应读取无关方块的世界或实体："+m.getName());
        });
        assertFalse(new ManorJadeDataProvider().shouldRequestData(accessor));
    }
}
