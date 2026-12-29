package com.example.yuanxian.aptitude;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/** 粒子、用书和打坐共用同一套灵地判定。只读已经加载的方块。 */
public enum SpiritGround {
    FIRE("fire", "岩浆源"),
    WATER("water", "水源"),
    WOOD("wood", "原木"),
    METAL("metal", "铁矿石或深层铁矿石"),
    EARTH("earth", "滴水石锥");

    private static final Map<Block, SpiritGround> CENTERS = Map.of(
            Blocks.MAGMA_BLOCK, FIRE, Blocks.BLUE_ICE, WATER, Blocks.MOSS_BLOCK, WOOD,
            Blocks.RAW_IRON_BLOCK, METAL, Blocks.DRIPSTONE_BLOCK, EARTH);

    public final ResourceLocation element;
    private final String material;

    SpiritGround(String element, String material) {
        this.element = ResourceLocation.fromNamespaceAndPath("yuanxian", element);
        this.material = material;
    }

    public static SpiritGround at(BlockState center) {
        return CENTERS.get(center.getBlock());
    }

    private boolean matches(BlockState state) {
        return switch (this) {
            case FIRE -> state.getFluidState().is(Fluids.LAVA);
            case WATER -> state.getFluidState().is(Fluids.WATER);
            case WOOD -> state.is(BlockTags.LOGS);
            case METAL -> state.is(Blocks.IRON_ORE) || state.is(Blocks.DEEPSLATE_IRON_ORE);
            case EARTH -> state.is(Blocks.POINTED_DRIPSTONE);
        };
    }

    public int missing(LevelReader level, BlockPos center) {
        var rules = AptitudeRules.get();
        int radius = rules.growth("land_scan_radius");
        int needed = rules.growth("land_required_blocks");
        for (var at : BlockPos.betweenClosed(center.offset(-radius, -rules.growth("land_scan_below"), -radius),
                center.offset(radius, rules.growth("land_scan_above"), radius))) {
            if (level.hasChunkAt(at) && matches(level.getBlockState(at)) && --needed == 0) break;
        }
        return needed;
    }

    String hint(int missing) {
        var rules = AptitudeRules.get();
        return "还缺 " + missing + " 格" + material + "。放在中心方块周围 " + rules.growth("land_scan_radius")
                + " 格内，向下最多 " + rules.growth("land_scan_below") + " 格，向上最多 "
                + rules.growth("land_scan_above") + " 格。";
    }
}
