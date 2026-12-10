package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.YuanxianMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CapitalLandmarkContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(YuanxianMod.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, YuanxianMod.MOD_ID);

    public static final DeferredBlock<LandmarkSurfaceBlock> SURFACE = BLOCKS.register(
            "capital_landmark_surface", () -> new LandmarkSurfaceBlock(properties().noOcclusion()));
    public static final DeferredBlock<Finish> FINISH = BLOCKS.register(
            "capital_landmark_finish", () -> new Finish(properties()));
    public static final DeferredBlock<Display> DISPLAY = BLOCKS.register(
            "capital_landmark_display", () -> new Display(properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LightAnchor>> ENTITY = ENTITIES.register(
            "capital_landmark_display", () -> BlockEntityType.Builder.of(LightAnchor::new, DISPLAY.get()).build(null));

    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of().strength(-1, 3600000).sound(SoundType.STONE).noLootTable();
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ENTITIES.register(bus);
    }

    public static final class Finish extends Block {
        public static final IntegerProperty FINISH = IntegerProperty.create("finish", 0, 63);

        private Finish(Properties properties) {
            super(properties);
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FINISH);
        }
    }

    public static final class Display extends Block implements EntityBlock {
        public static final IntegerProperty KIND = IntegerProperty.create("kind", 0, 1);

        private Display(Properties properties) {
            super(properties);
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(KIND);
        }

        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new LightAnchor(pos, state);
        }
    }

    public static final class LightAnchor extends BlockEntity {
        private LightAnchor(BlockPos pos, BlockState state) {
            super(ENTITY.get(), pos, state);
        }

        public int landmark() {
            return getBlockState().getValue(Display.KIND);
        }
    }

    private CapitalLandmarkContent() {}
}
