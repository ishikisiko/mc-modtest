package com.example.yuanxian.sect;

import com.example.yuanxian.manor.ArchitectureCatalog;
import com.example.yuanxian.manor.ManorCatalog;
import com.example.yuanxian.manor.ManorComponentBlock;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class SectCourtContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("yuanxian");
    private static final DeferredRegister<EntityType<?>> ENTITIES =
        DeferredRegister.create(Registries.ENTITY_TYPE, "yuanxian");
    public static final DeferredBlock<LiftTerminalBlock> LIFT_TERMINAL = BLOCKS.register("sect_lift_terminal",
        () -> new LiftTerminalBlock(BlockBehaviour.Properties.of().strength(-1, 3600000).sound(SoundType.METAL)));
    public static final DeferredBlock<LiftGateBlock> LIFT_GATE = BLOCKS.register("sect_lift_gate",
        () -> new LiftGateBlock(BlockBehaviour.Properties.of().strength(-1, 3600000).noOcclusion().sound(SoundType.METAL)));
    public static final DeferredHolder<EntityType<?>, EntityType<SectLiftPlatform>> LIFT = ENTITIES.register("sect_lift",
        () -> EntityType.Builder.of(SectLiftPlatform::new, MobCategory.MISC)
            .sized(2, .25F).clientTrackingRange(10).updateInterval(1).noSummon().build("yuanxian:sect_lift"));

    public static void register(IEventBus bus) {
        var catalog = ArchitectureCatalog.get();
        for (var entry : catalog.family("sect").getAsJsonArray("banks")) {
            var bank = entry.getAsJsonObject();
            String id = bank.get("id").getAsString();
            var profiles = catalog.profiles(id);
            var shapes = new java.util.ArrayList<Carving>();
            for (var row : bank.getAsJsonArray("profiles")) {
                int light = row.getAsJsonObject().get("light").getAsInt();
                if (light < 0 || light > 15) throw new IllegalArgumentException("宗门构件亮度越界");
                shapes.add(new Carving(profiles.get(shapes.size()), light));
            }
            boolean fullCube = bank.get("full_cube").getAsBoolean();
            BLOCKS.register(id, () -> {
                var properties = BlockBehaviour.Properties.of().strength(2, 6)
                        .lightLevel(state -> shapes.get(state.getValue(CarvingBlock.SHAPE)).light());
                if (fullCube) properties.sound(SoundType.WOOD);
                else properties.noOcclusion();
                return new CarvingBlock(List.copyOf(shapes), properties);
            });
        }
        BLOCKS.register(bus);
        ENTITIES.register(bus);
    }

    private record Carving(ManorCatalog.Profile profile, int light) { }

    private static final class CarvingBlock extends Block {
        private static final IntegerProperty SHAPE = ManorComponentBlock.SHAPE;
        private final List<Carving> shapes;
        private final MapCodec<CarvingBlock> codec;

        CarvingBlock(List<Carving> shapes, Properties properties) {
            super(properties);
            this.shapes = shapes;
            this.codec = simpleCodec(p -> new CarvingBlock(shapes, p));
            registerDefaultState(stateDefinition.any().setValue(SHAPE, 0));
        }

        @Override protected MapCodec<? extends Block> codec() { return codec; }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(SHAPE);
        }

        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shapes.get(state.getValue(SHAPE)).profile().shape(0, Direction.NORTH);
        }

        @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shapes.get(state.getValue(SHAPE)).profile().shape(1, Direction.NORTH);
        }
    }

    private SectCourtContent() { }
}
