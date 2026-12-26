package com.example.yuanxian.sect;

import com.example.yuanxian.manor.ArchitectureCatalog;
import com.example.yuanxian.manor.ManorCatalog;
import com.example.yuanxian.manor.ShapeGroup;
import com.google.gson.JsonObject;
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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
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
            BLOCKS.register(id, () -> carving(catalog, bank));
        }
        BLOCKS.register(bus);
        ENTITIES.register(bus);
    }

    static Block carving(ArchitectureCatalog catalog, JsonObject bank) {
        String id = bank.get("id").getAsString();
        var profiles = catalog.profiles(id);
        var shapes = new java.util.ArrayList<Carving>();
        for (var row : bank.getAsJsonArray("profiles")) {
            int light = row.getAsJsonObject().get("light").getAsInt();
            if (light < 0 || light > 15) throw new IllegalArgumentException("宗门构件亮度越界");
            shapes.add(new Carving(profiles.get(shapes.size()), light));
        }
        var properties = BlockBehaviour.Properties.of().strength(2, 6)
                .lightLevel(state -> shapes.get(ShapeGroup.shape(state)).light());
        if (bank.get("full_cube").getAsBoolean()) properties.sound(SoundType.WOOD);
        else properties.noOcclusion();
        return CarvingBlock.create(List.copyOf(shapes), catalog.facings(id), properties);
    }

    private record Carving(ManorCatalog.Profile profile, int light) { }

    private abstract static class CarvingBlock extends Block implements ShapeGroup {
        private final List<Carving> shapes;
        private final MapCodec<CarvingBlock> codec;
        private final DirectionProperty facing;
        private final Direction first;

        static CarvingBlock create(List<Carving> shapes, List<Direction> sides, Properties properties) {
            IntegerProperty variant = ShapeGroup.property(shapes.size());
            DirectionProperty rotation = sides.size() == 1 ? null : DirectionProperty.create("facing", sides);
            // Block 在 super 中建立状态表，因此两个属性由工厂提供。
            return new CarvingBlock(shapes, sides, rotation, properties) {
                @Override public IntegerProperty shapeProperty() { return variant; }
                @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
                    if (variant != null) builder.add(variant);
                    if (rotation != null) builder.add(rotation);
                }
            };
        }

        private CarvingBlock(List<Carving> shapes, List<Direction> sides, DirectionProperty facing, Properties properties) {
            super(properties);
            this.shapes = shapes;
            this.codec = simpleCodec(p -> create(shapes, sides, p));
            this.facing = facing;
            this.first = sides.getFirst();
            var state = stateDefinition.any();
            var variant = shapeProperty();
            if (variant != null) state = state.setValue(variant, 0);
            if (facing != null) state = state.setValue(facing, first);
            registerDefaultState(state);
        }

        @Override protected MapCodec<? extends Block> codec() { return codec; }

        private VoxelShape shape(BlockState state, int kind) {
            Direction side = facing == null ? first : state.getValue(facing);
            return shapes.get(ShapeGroup.shape(state)).profile().shape(kind, side);
        }

        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shape(state, 0);
        }

        @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shape(state, 1);
        }
    }

    private SectCourtContent() { }
}
