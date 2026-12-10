package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.YuanxianMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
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
    public static final int TRANSFER_LIGHT = 1;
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
        DonghuangTransferMenu.register(bus);
    }

    public static final class Finish extends Block {
        public static final IntegerProperty FINISH = IntegerProperty.create("finish", 0, 63);

        private Finish(Properties properties) {
            super(properties);
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FINISH);
        }

        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                             Player player, BlockHitResult hit) {
            BlockPos anchor = DonghuangStones.findAnchor(level, pos, state);
            if (anchor == null) return InteractionResult.PASS;
            if (player instanceof ServerPlayer server && !DonghuangTransferMenu.open(server, pos, anchor))
                return InteractionResult.FAIL;
            return InteractionResult.sidedSuccess(level.isClientSide());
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

        @Override protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int event, int parameter) {
            if (event == TRANSFER_LIGHT && state.getValue(KIND) == 0
                    && level.getBlockEntity(pos) instanceof LightAnchor anchor) {
                anchor.transferTick = level.getGameTime();
                return true;
            }
            return super.triggerEvent(state, level, pos, event, parameter);
        }
    }

    public static final class LightAnchor extends BlockEntity {
        private long transferTick = -1;

        public long transferTick() { return transferTick; }

        private LightAnchor(BlockPos pos, BlockState state) {
            super(ENTITY.get(), pos, state);
        }

        public int landmark() {
            return getBlockState().getValue(Display.KIND);
        }
    }

    private CapitalLandmarkContent() {}
}
