package com.example.yuanxian.manor;

import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ManorPresentationTest {
    @BeforeAll static void bootstrap() {
        if(net.neoforged.fml.loading.LoadingModList.get()==null)
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(),Map.of());
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
    }
    @Test void realWindowNameComesFromItsShapeAndIncludesEveryMaterial() {
        var window = LingyueWindow.framed();
        var info = window.info();
        assertEquals("lingyue",info.city());
        assertEquals("manor_part.yuanxian.window",((TranslatableContents)info.name().getContents()).getKey());
        assertEquals(java.util.List.of("manor_material.yuanxian.frame","manor_material.yuanxian.window","manor_material.yuanxian.wood"),info.materials());
        assertTrue(java.util.stream.IntStream.range(0, window.bank().profiles().size())
                .mapToObj(slot -> ManorPresentation.get().component(window.bank().id(), slot))
                .anyMatch(other -> !info.nameKey().equals(other.nameKey())));
    }
    @Test void everyRegisteredShapeHasAnIndependentTranslatedDescription() throws Exception {
        try(var input=getClass().getResourceAsStream("/assets/yuanxian/lang/zh_cn.json")) {
            assertNotNull(input);var lang=JsonParser.parseString(new String(input.readAllBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
            int total=0;
            for(var bank:ManorCatalog.get().banks)for(int shape=0;shape<bank.profiles().size();shape++) {
                var info=ManorPresentation.get().component(bank.id(),shape);assertTrue(lang.has(info.nameKey()));
                String name=lang.get(info.nameKey()).getAsString();assertFalse(name.contains("精雕"));assertFalse(name.matches(".*[0-9].*"));
                assertFalse(info.materials().isEmpty());info.materials().forEach(material -> assertTrue(lang.has(material)));total++;
            }
            var banks = ArchitectureCatalog.get().family("lord_manors").getAsJsonArray("banks");
            int count = banks.asList().stream().mapToInt(b -> b.getAsJsonObject().getAsJsonArray("profiles").size()).sum();
            assertEquals(count, total);
            assertTrue(count < banks.size() * 32);
        }
    }
    @Test void itemStateSelectionMatchesPlacementAndRejectsInvalidShapeValues() {
        var stack=new ItemStack(Items.STICK);assertEquals(0,ManorPresentation.shape(stack));
        for(int shape=0;shape<32;shape++) {
            stack.set(DataComponents.BLOCK_STATE,new BlockItemStateProperties(Map.of("shape",Integer.toString(shape),"facing","east")));
            assertEquals(shape,ManorPresentation.shape(stack));
        }
        for(String value:java.util.List.of("-1","32","99999999999999999","window","")) {
            stack.set(DataComponents.BLOCK_STATE,new BlockItemStateProperties(Map.of("shape",value)));
            assertEquals(0,ManorPresentation.shape(stack));
        }
    }
    @Test void shortBanksUseTheirRealPropertyForPlacementAndNames() {
        var blocks = (MappedRegistry<Block>) BuiltInRegistries.BLOCK;
        var items = (MappedRegistry<Item>) BuiltInRegistries.ITEM;
        var shortBanks = ManorCatalog.get().banks.stream().filter(b -> b.profiles().size() < 32).toList();
        assertFalse(shortBanks.isEmpty());
        synchronized (blocks) {
            blocks.unfreeze();
            items.unfreeze();
            try {
                for (var bank : shortBanks) {
                    var id = ResourceLocation.fromNamespaceAndPath("yuanxian", bank.id());
                    var block = ManorComponentBlock.create(bank, BlockBehaviour.Properties.of());
                    Registry.register(blocks, id, block);
                    var item = Registry.register(items, id, new ManorComponentItem(block, block.itemProperties(new Item.Properties())));
                    item.registerBlocks(Item.BY_BLOCK, item);
                }
            } finally {
                blocks.freeze();
                items.freeze();
            }
        }
        var presentation = ManorPresentation.get();
        for (var bank : shortBanks) {
            var id = ResourceLocation.fromNamespaceAndPath("yuanxian", bank.id());
            var block = (ManorComponentBlock) blocks.get(id);
            int count = bank.profiles().size();
            assertEquals(count * 4, block.getStateDefinition().getPossibleStates().size(), bank.id());
            assertEquals(count == 1, block.shapeProperty() == null);
            for (var state : block.getStateDefinition().getPossibleStates()) {
                int slot = ShapeGroup.shape(state);
                assertSame(bank.profile(slot), block.profile(state.rotate(Rotation.CLOCKWISE_90)));
                var stack = state.getCloneItemStack(null, null, BlockPos.ZERO, null);
                assertEquals(slot, ManorPresentation.shape(stack));
                assertEquals(presentation.describe(state).orElseThrow(), presentation.describe(stack).orElseThrow());
                stack.set(DataComponents.BLOCK_STATE, new BlockItemStateProperties(Map.of("shape", Integer.toString(count))));
                assertEquals(presentation.component(bank.id(), 0), presentation.describe(stack).orElseThrow());
            }
        }
    }
    @Test void unrelatedBlocksAndItemsKeepTheirOwnNamesAndTooltips() {
        assertTrue(ManorPresentation.get().describe(net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState()).isEmpty());
        assertTrue(ManorPresentation.get().describe(new ItemStack(Items.STICK)).isEmpty());
        assertThrows(IllegalArgumentException.class,() -> ManorPresentation.get().component("unknown",0));
        assertThrows(IllegalArgumentException.class,() -> ManorPresentation.get().component("manor_lingyue_carved_1",32));
    }
}
