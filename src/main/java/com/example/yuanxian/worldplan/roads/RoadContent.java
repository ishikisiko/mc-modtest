package com.example.yuanxian.worldplan.roads;

import com.example.yuanxian.YuanxianMod;
import java.util.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

/** 官道构件复用已有青石纹理；注册、名称和模型参数来自同一正式配置。 */
public final class RoadContent {
    private static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks(YuanxianMod.MOD_ID);
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(YuanxianMod.MOD_ID);
    public static final Map<String,DeferredBlock<SlabBlock>> SLABS=new LinkedHashMap<>();
    public static final Map<String,DeferredBlock<StairBlock>> STAIRS=new LinkedHashMap<>();
    public static final DeferredBlock<RoadCutBlock> DIAGONAL;
    public static final DeferredBlock<RoadGuardrailBlock> GUARDRAIL;
    static final DeferredBlock<RoadSignpostBlock> SIGNPOST;
    static final DeferredBlock<RoadHubStoneBlock> HUB_STONE;
    static {
        var rules=RoadRules.load();
        for(var spec:rules.style.slabs()) {
            var block=BLOCKS.register(spec.id(),()->new SlabBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY)
                .strength(rules.style.strength(),rules.style.resistance()).sound(SoundType.STONE)));
            SLABS.put(spec.id(),block);ITEMS.registerSimpleBlockItem(block);
        }
        for (var spec : rules.stairs.values()) {
            var block = BLOCKS.register(spec.id(), () -> new StairBlock(Blocks.STONE.defaultBlockState(),
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY)
                        .strength(rules.style.strength(), rules.style.resistance()).sound(SoundType.STONE)));
            STAIRS.put(spec.id(), block);
            ITEMS.registerSimpleBlockItem(block);
        }
        DIAGONAL = BLOCKS.register(rules.diagonal.id(), () -> new RoadCutBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_GRAY).strength(rules.style.strength(), rules.style.resistance())
                .sound(SoundType.STONE).noOcclusion()));
        ITEMS.registerSimpleBlockItem(DIAGONAL);
        GUARDRAIL = BLOCKS.register(rules.guard.id, () -> new RoadGuardrailBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_GRAY).strength(rules.style.strength(), rules.style.resistance())
                .sound(SoundType.STONE).noOcclusion(), rules.guard));
        ITEMS.registerSimpleBlockItem(GUARDRAIL);
        // 只随官道生成，拆除掉落原材料。路标的去向属于当前路网，不作为可搬走的物品保存。
        SIGNPOST = BLOCKS.register(RoadFittings.SIGN, () -> new RoadSignpostBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.WOOD).strength(rules.style.strength(), rules.style.resistance())
                .sound(SoundType.WOOD).noOcclusion().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));
        HUB_STONE = BLOCKS.register(RoadFittings.STONE, () -> new RoadHubStoneBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_GRAY).strength(rules.style.strength(), rules.style.resistance())
                .sound(SoundType.STONE).noOcclusion()));
    }
    public static void register(IEventBus bus){BLOCKS.register(bus);ITEMS.register(bus);}
    private RoadContent() {}
}
