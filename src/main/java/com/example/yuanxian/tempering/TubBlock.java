package com.example.yuanxian.tempering;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 占两格见方的浴桶。四格共用一个模型，按 CORNER 分成四份；方块实体和掉落都在 0 号格。
 *
 * <p>模型以火口朝南为准：0 西北、1 东北、2 西南、3 东南，整体随 FACING 顺时针转。
 */
public final class TubBlock extends HorizontalDirectionalBlock implements EntityBlock {
    /** 桶里是什么：空、清水，或正在淬的那一处的药汤。 */
    public enum Bath implements StringRepresentable {
        EMPTY, WATER, SKIN, BONE, SINEW, ORGAN;
        public static Bath of(BodyTempering.Part part) { return values()[part.ordinal() + 2]; }
        public boolean brewing() { return ordinal() >= 2; }
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public static final MapCodec<TubBlock> CODEC = simpleCodec(TubBlock::new);
    public static final IntegerProperty CORNER = IntegerProperty.create("corner", 0, 3);
    public static final EnumProperty<Bath> BATH = EnumProperty.create("bath", Bath.class);
    /** 按格子落在桶心的哪个方位取形状：下标 0、1 为西、东，加 2 为南。 */
    private static final VoxelShape[] SHAPES = IntStream.range(0, 4).mapToObj(TubBlock::quarter).toArray(VoxelShape[]::new);

    public TubBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(CORNER, 0).setValue(BATH, Bath.EMPTY));
    }

    @Override protected MapCodec<TubBlock> codec() { return CODEC; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, CORNER, BATH);
    }

    private static Rotation turn(Direction facing) {
        return switch (facing) {
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    /** 从 0 号格走到 corner 号格。 */
    private static BlockPos offset(Direction facing, int corner) {
        return new BlockPos(corner & 1, 0, corner >> 1).rotate(turn(facing));
    }

    /** 四格共用的 0 号格。 */
    public static BlockPos root(BlockState state, BlockPos pos) {
        return pos.subtract(offset(state.getValue(FACING), state.getValue(CORNER)));
    }

    public static List<BlockPos> cells(BlockPos root, Direction facing) {
        return IntStream.range(0, 4).mapToObj(corner -> root.offset(offset(facing, corner))).toList();
    }

    public static Vec3 center(BlockPos root, Direction facing) {
        var far = offset(facing, 3);
        return new Vec3(root.getX() + .5 + far.getX() * .5, root.getY(), root.getZ() + .5 + far.getZ() * .5);
    }

    /** 用几条直板拼出四分之一圈桶壁，中间留空，人能翻进翻出。 */
    private static VoxelShape quarter(int quadrant) {
        double inner = 13.4, outer = 15.3;
        double[] rows = {0, 6, 9, 11.5, 13.4, outer};
        VoxelShape result = place(quadrant, 0, 0, 0, inner, 3, inner);
        for (int i = 0; i + 1 < rows.length; i++) {
            double near = rows[i + 1] >= inner ? 0 : Math.sqrt(inner * inner - rows[i + 1] * rows[i + 1]);
            double far = Math.sqrt(outer * outer - rows[i] * rows[i]);
            result = Shapes.or(result, place(quadrant, near, 0, rows[i], far, 18.5, rows[i + 1]));
        }
        return result.optimize();
    }

    private static VoxelShape place(int quadrant, double x0, double y0, double z0, double x1, double y1, double z1) {
        boolean east = (quadrant & 1) != 0, south = quadrant >> 1 != 0;
        return box(east ? x0 : 16 - x1, y0, south ? z0 : 16 - z1, east ? x1 : 16 - x0, y1, south ? z1 : 16 - z0);
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var inward = offset(state.getValue(FACING), 3 - state.getValue(CORNER)).subtract(offset(state.getValue(FACING), state.getValue(CORNER)));
        return SHAPES[(inward.getX() < 0 ? 1 : 0) + (inward.getZ() < 0 ? 2 : 0)];
    }

    @Override protected boolean isPathfindable(BlockState state, PathComputationType type) { return false; }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var level = context.getLevel();
        var facing = context.getHorizontalDirection().getOpposite();
        for (int corner : new int[] {2, 3}) {
            var state = defaultBlockState().setValue(FACING, facing).setValue(CORNER, corner);
            var root = root(state, context.getClickedPos());
            if (cells(root, facing).stream().allMatch(cell -> level.getBlockState(cell).canBeReplaced(context)
                    && level.getWorldBorder().isWithinBounds(cell))) return state;
        }
        return null;
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide()) return;
        var facing = state.getValue(FACING);
        var cells = cells(root(state, pos), facing);
        for (int corner = 0; corner < 4; corner++)
            if (corner != state.getValue(CORNER))
                level.setBlock(cells.get(corner), state.setValue(CORNER, corner), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
        cells.forEach(cell -> level.blockUpdated(cell, this));
    }

    @Override protected BlockState updateShape(BlockState state, Direction side, BlockState near, LevelAccessor level, BlockPos pos, BlockPos nearPos) {
        int corner = state.getValue(CORNER);
        var facing = state.getValue(FACING);
        for (int other : new int[] {corner ^ 1, corner ^ 2}) {
            if (!nearPos.subtract(pos).equals(offset(facing, other).subtract(offset(facing, corner)))) continue;
            if (!near.is(this) || near.getValue(CORNER) != other || near.getValue(FACING) != facing) return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, side, near, level, pos, nearPos);
    }

    /** 掉落写在 0 号格。创造模式拆别的格子时先清掉它，不掉东西。 */
    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        var root = root(state, pos);
        if (!level.isClientSide() && player.isCreative() && state.getValue(CORNER) != 0 && level.getBlockState(root).is(this))
            level.setBlock(root, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!state.is(next.getBlock()) && !level.isClientSide() && level.getBlockEntity(pos) instanceof TubBlockEntity tub) tub.spill();
        super.onRemove(state, level, pos, next, moved);
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(CORNER) == 0 ? new TubBlockEntity(pos, state) : null;
    }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() || type != TubContent.TUB_ENTITY.get() ? null
                : (world, pos, current, entity) -> ((TubBlockEntity) entity).tick();
    }

    /** 整桶一起换水色。 */
    static void fill(Level level, BlockPos root, Direction facing, Bath bath) {
        for (var cell : cells(root, facing)) {
            var state = level.getBlockState(cell);
            if (state.getBlock() instanceof TubBlock) level.setBlock(cell, state.setValue(BATH, bath), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
        }
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                                        InteractionHand hand, BlockHitResult hit) {
        boolean pour = stack.is(Items.WATER_BUCKET) && state.getValue(BATH) == Bath.EMPTY;
        boolean scoop = stack.is(Items.BUCKET) && state.getValue(BATH) == Bath.WATER;
        if (!pour && !scoop) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide()) {
            fill(level, root(state, pos), state.getValue(FACING), pour ? Bath.WATER : Bath.EMPTY);
            player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(pour ? Items.BUCKET : Items.WATER_BUCKET)));
            level.playSound(null, pos, pour ? SoundEvents.BUCKET_EMPTY : SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 1, 1);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server && level.getBlockEntity(root(state, pos)) instanceof TubBlockEntity tub) TubMenu.open(server, tub);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(BATH).brewing() || random.nextInt(3) != 0) return;
        var middle = center(root(state, pos), state.getValue(FACING));
        double angle = random.nextDouble() * Math.PI * 2, radius = .3 + random.nextDouble() * .45;
        double x = middle.x + Math.cos(angle) * radius, z = middle.z + Math.sin(angle) * radius;
        level.addParticle(ParticleTypes.WHITE_SMOKE, x, middle.y + 1, z, 0, .03, 0);
        if (random.nextInt(3) == 0) level.addParticle(ParticleTypes.BUBBLE_POP, x, middle.y + .97, z, 0, .01, 0);
        if (random.nextInt(24) == 0) level.playLocalSound(middle.x, middle.y + 1, middle.z, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT,
                SoundSource.BLOCKS, .25F, .8F + random.nextFloat() * .3F, false);
    }

    /** 建筑模板整体旋转时四格一起转，格号跟着朝向走，不用另算。 */
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    /** 镜像后左右两格对调。 */
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) return state;
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING))).setValue(CORNER, state.getValue(CORNER) ^ 1);
    }
}
