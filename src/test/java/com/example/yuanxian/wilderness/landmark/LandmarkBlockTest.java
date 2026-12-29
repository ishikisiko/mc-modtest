package com.example.yuanxian.wilderness.landmark;

import com.example.yuanxian.manor.ShapeGroup;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class LandmarkBlockTest {
    public static void registerForTests() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var blocks = (MappedRegistry<Block>) BuiltInRegistries.BLOCK;
        var items = (MappedRegistry<Item>) BuiltInRegistries.ITEM;
        var groups = LandmarkContent.catalog().getAsJsonArray("banks");
        synchronized (blocks) {
            blocks.unfreeze();
            items.unfreeze();
            try {
                for (int i = 0; i < groups.size(); i++) {
                    var bank = LandmarkContent.BANKS.get(i);
                    var id = ResourceLocation.fromNamespaceAndPath("yuanxian", bank.id());
                    if (blocks.containsKey(id) && items.containsKey(id)) continue;
                    boolean wet = groups.get(i).getAsJsonObject().get("waterlogged").getAsBoolean();
                    var sounds = Collections.nCopies(bank.profiles().size(), SoundType.STONE);
                    var properties = BlockBehaviour.Properties.of().lightLevel(s -> bank.lights().get(ShapeGroup.shape(s)));
                    var block = Registry.register(blocks, id, LandmarkBlock.create(bank, sounds, List.of(), properties, wet));
                    // 这里在 Bootstrap 后手动注册，游戏首次遍历注册表时还没有这些含水状态。
                    for (var state : block.getStateDefinition().getPossibleStates()) state.initCache();
                    var item = Registry.register(items, id, new BlockItem(block, new Item.Properties()));
                    item.registerBlocks(Item.BY_BLOCK, item);
                }
            } finally {
                blocks.freeze();
                items.freeze();
            }
        }
    }

    @Test void everyCutRotatesWhileItsItemKeepsOnlyTheCut() throws Exception {
        registerForTests();
        var blocks = BuiltInRegistries.BLOCK;
        var items = BuiltInRegistries.ITEM;
        var groups = LandmarkContent.catalog().getAsJsonArray("banks");
        for (int i = 0; i < groups.size(); i++) {
            var bank = LandmarkContent.BANKS.get(i);
            var row = groups.get(i).getAsJsonObject();
            var id = ResourceLocation.fromNamespaceAndPath("yuanxian", bank.id());
            var block = (LandmarkBlock) blocks.get(id);
            int cuts = row.getAsJsonArray("cuts").size();
            boolean wet = row.get("waterlogged").getAsBoolean();
            assertEquals(cuts == 1, block.shapeProperty() == null);
            assertEquals(cuts * (wet ? 8 : 4), block.getStateDefinition().getPossibleStates().size(), bank.id());
            for (int j = 0; j < cuts; j++) {
                String raw = id + "[facing=north" + (cuts == 1 ? "" : ",shape=" + j)
                        + (wet ? ",waterlogged=true" : "") + "]";
                var state = BlockStateParser.parseForBlock(blocks.asLookup(), raw, false).blockState();
                for (var turn : Rotation.values()) {
                    var placed = state.rotate(turn);
                    var facing = turn.rotate(Direction.NORTH);
                    assertEquals(facing, placed.getValue(BlockStateProperties.HORIZONTAL_FACING));
                    if (wet) assertTrue(placed.getValue(BlockStateProperties.WATERLOGGED));
                    assertEquals(wet, placed.getFluidState().isSource());
                    assertSame(bank.profile(j).shape(0, facing), placed.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
                    var stack = placed.getCloneItemStack(null, null, BlockPos.ZERO, null);
                    assertSame(items.get(id), stack.getItem());
                    var target = block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing.getOpposite());
                    var properties = stack.get(DataComponents.BLOCK_STATE);
                    if (properties != null) target = properties.apply(target);
                    assertEquals(j, ShapeGroup.shape(target));
                    assertEquals(facing.getOpposite(), target.getValue(BlockStateProperties.HORIZONTAL_FACING));
                    assertTrue(target.getFluidState().isEmpty());
                }
            }
        }
    }
}
