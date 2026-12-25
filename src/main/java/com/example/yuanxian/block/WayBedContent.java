package com.example.yuanxian.block;

import com.example.yuanxian.YuanxianMod;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BedItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 四种过夜用的铺位。模型由 tools/wilderness_landmarks/beds.py 生成。 */
public final class WayBedContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(YuanxianMod.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YuanxianMod.MOD_ID);
    private static final List<DeferredItem<BedItem>> BEDS = Stream.of(
            bed("straw_way_bed", MapColor.COLOR_YELLOW, SoundType.GRASS),
            bed("fur_way_bed", MapColor.COLOR_BROWN, SoundType.WOOL),
            bed("rug_way_bed", MapColor.COLOR_RED, SoundType.WOOL),
            bed("bamboo_way_bed", MapColor.COLOR_GREEN, SoundType.BAMBOO)).toList();

    private WayBedContent() { }

    private static DeferredItem<BedItem> bed(String id, MapColor color, SoundType sound) {
        var block = BLOCKS.registerBlock(id, WayBedBlock::new, BlockBehaviour.Properties.of()
                .mapColor(color).strength(0.2F).sound(sound).noOcclusion().ignitedByLava().pushReaction(PushReaction.DESTROY));
        return ITEMS.registerItem(id, properties -> new RestItem(block.get(), properties.stacksTo(1)));
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        NeoForge.EVENT_BUS.addListener(WayBedBlock::keepRespawn);
    }

    public static void creative(CreativeModeTab.Output output) {
        BEDS.forEach(bed -> output.accept(bed.get()));
    }

    private static final class RestItem extends BedItem {
        private RestItem(Block block, Properties properties) {
            super(block, properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            super.appendHoverText(stack, context, lines, flag);
            lines.add(Component.translatable("tooltip.yuanxian.way_bed").withStyle(ChatFormatting.GRAY));
        }
    }
}
