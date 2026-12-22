package com.example.yuanxian.production;

import com.example.yuanxian.block.ModBlocks;
import com.example.yuanxian.forging.ForgingMinerals;
import com.example.yuanxian.item.ModItems;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The actual anchor determines both the pick requirement and the product shown to the operator. */
enum MineSource {
    IRON, XUANTIE, GENGJIN;

    static MineSource at(BlockState state) {
        if (state.getBlock() instanceof ProductionBlock part) {
            return switch (part.part()) {
                case IRON_MINE_EYE -> IRON;
                case XUANTIE_MINE_EYE -> XUANTIE;
                default -> null;
            };
        }
        return state.is(ForgingMinerals.GENGJIN_MOTHER.get()) ? GENGJIN : null;
    }

    Item product() {
        return switch (this) {
            case IRON -> Items.RAW_IRON;
            case XUANTIE -> ModItems.RAW_XUANTIE.get();
            case GENGJIN -> ForgingMinerals.GENGJIN_SAND.get();
        };
    }

    BlockState ore() {
        return switch (this) {
            case IRON -> Blocks.IRON_ORE.defaultBlockState();
            case XUANTIE -> ModBlocks.XUANTIE_ORE.get().defaultBlockState();
            case GENGJIN -> ForgingMinerals.GENGJIN_MOTHER.get().defaultBlockState();
        };
    }

    int interval(ProductionRules.Mining rules, boolean rush) {
        return (rush ? rules.rush() : rules.steady()) * (this == GENGJIN ? rules.gengjinMultiplier() : 1);
    }
}
