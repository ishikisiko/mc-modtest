package com.example.yuanxian.qiankun;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class QiankunPartBlock extends Block {
    public static final IntegerProperty FORM = IntegerProperty.create("form", 0, 5);
    private static final VoxelShape COLUMN = box(2, 0, 2, 14, 16, 14);
    private static final VoxelShape BEAM_X = box(0, 5, 4, 16, 13, 12);
    private static final VoxelShape BEAM_Z = box(4, 5, 0, 12, 13, 16);
    private static final VoxelShape JOINT = box(0, 5, 0, 16, 13, 16);
    private static final VoxelShape SOCKET = box(0, 0, 0, 16, 12, 16);
    private final Role role;

    enum Role { FLOOR, COLUMN, BEAM, SOCKET }

    QiankunPartBlock(Role role, Properties properties) {
        super(properties);
        this.role = role;
        registerDefaultState(defaultBlockState().setValue(FORM, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FORM);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int form = state.getValue(FORM);
        if (form == 0) return super.getShape(state, level, pos, context);
        return switch (role) {
            case FLOOR -> super.getShape(state, level, pos, context);
            case COLUMN -> COLUMN;
            case BEAM -> form == 1 ? BEAM_X : form == 2 ? BEAM_Z : JOINT;
            case SOCKET -> SOCKET;
        };
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (level instanceof ServerLevel server && !next.is(this) && state.getValue(FORM) != 0
                && !server.captureBlockSnapshots && !server.restoringBlockSnapshots)
            QiankunSites.get(server).damage(server, pos);
        super.onRemove(state, level, pos, next, moved);
    }
}
