package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.YuanxianMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CapitalLandmarkContent {
    public static final int TRANSFER_LIGHT = 1;
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(YuanxianMod.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, YuanxianMod.MOD_ID);

    public static final DeferredBlock<LandmarkSurfaceBlock> SURFACE = BLOCKS.register(
            "capital_landmark_surface", () -> new LandmarkSurfaceBlock(properties()));
    public static final DeferredBlock<Display> DISPLAY = BLOCKS.register(
            "capital_landmark_display", () -> new Display(properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LandmarkAnchor>> ENTITY = ENTITIES.register(
            "capital_landmark_display", () -> BlockEntityType.Builder.of(LandmarkAnchor::new, DISPLAY.get()).build(null));

    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of().strength(-1, 3600000).sound(SoundType.STONE)
                .pushReaction(PushReaction.BLOCK).noLootTable().noOcclusion().dynamicShape();
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ENTITIES.register(bus);
        DonghuangTransferMenu.register(bus);
        LandmarkMenu.register(bus);
        LandmarkItems.register(bus);
    }

    public static final class Display extends LandmarkSurfaceBlock implements EntityBlock {
        public static final IntegerProperty KIND = IntegerProperty.create("kind", 0, LandmarkKind.values().length - 1);

        private Display(Properties properties) {
            super(properties);
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(KIND);
        }

        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new LandmarkAnchor(pos, state);
        }

        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world, BlockState state,
                                                                               BlockEntityType<T> type) {
            return type == ENTITY.get() ? (level,pos,block,entity) -> ((LandmarkAnchor) entity).tick() : null;
        }

        @Override protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int event, int parameter) {
            if (event == TRANSFER_LIGHT && level.getBlockEntity(pos) instanceof LandmarkAnchor anchor) {
                anchor.startTransfer();
                return true;
            }
            return super.triggerEvent(state, level, pos, event, parameter);
        }
    }

    private CapitalLandmarkContent() {}
}
