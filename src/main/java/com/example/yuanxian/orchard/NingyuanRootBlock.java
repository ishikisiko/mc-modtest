package com.example.yuanxian.orchard;

import com.example.yuanxian.block.SpiritSoilBlock;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;

/** One non-placeable trunk block stores the whole tree's finite propagation state. */
public final class NingyuanRootBlock extends Block {
    enum Phase implements StringRepresentable {
        GUARDED, WILD, GROWN, GRAFTING;
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }
    static final IntegerProperty TIER = IntegerProperty.create("tier", 1, 3);
    static final IntegerProperty FORM = IntegerProperty.create("form", 0, NingyuanTreePlan.FORMS - 1);
    static final EnumProperty<Phase> PHASE = EnumProperty.create("phase", Phase.class);

    NingyuanRootBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(PHASE, Phase.GROWN));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TIER, FORM, PHASE);
    }

    static BlockState create(NingyuanTreePlan plan, boolean wild) {
        Phase phase = Phase.GROWN;
        if (wild) phase = plan.guarded(wild) ? Phase.GUARDED : Phase.WILD;
        return OrchardContent.ROOT.get().defaultBlockState().setValue(TIER, plan.tier())
                .setValue(FORM, plan.form()).setValue(PHASE, phase);
    }

    static NingyuanTreePlan plan(BlockState state) {
        return NingyuanTreePlan.get(state.getValue(TIER), state.getValue(FORM));
    }

    /** The same naturally formed trunk can contain both plain logs and bark-sided branch blocks. */
    public static boolean treeWood(BlockState state) {
        return state.is(OrchardContent.ROOT.get())
                || state.getBlock() instanceof NingyuanLogBlock && state.getValue(NingyuanLogBlock.GROWN);
    }

    public static Block sapling(BlockState root) {
        return switch (root.getValue(TIER)) {
            case 2 -> OrchardContent.SAPLING_2.get();
            case 3 -> OrchardContent.SAPLING_3.get();
            default -> OrchardContent.SAPLING.get();
        };
    }

    @Override public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return new ItemStack(OrchardContent.LOG.get());
    }

    @Override protected boolean isRandomlyTicking(BlockState state) {
        return state.getValue(PHASE) == Phase.GRAFTING;
    }

    @Override protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(PHASE) != Phase.GRAFTING || state.getValue(TIER) >= 3) return;
        var tier = OrchardRules.get().tier(state.getValue(TIER) + 1);
        boolean fertile = level.getBlockState(pos.below()).getBlock() instanceof SpiritSoilBlock;
        if (random.nextInt(tier.growthRoll(fertile)) == 0) OrchardPlacement.graft(level, pos, state, true);
    }

    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(PHASE) == Phase.GUARDED) OrchardGuard.watch(level, pos, state);
    }

    @Override public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                                  boolean harvest, FluidState fluid) {
        OrchardPlacement canopy = null;
        if (state.getValue(PHASE) == Phase.GUARDED && level instanceof ServerLevel server && !player.isCreative()) {
            if (!OrchardGuard.allowed(server, pos, state, player)) return false;
            if (harvest) {
                canopy = OrchardPlacement.prepareUnlock(server, pos, state);
                if (canopy == null) {
                    player.displayClientMessage(Component.literal("请等树冠周围的区块加载完毕。"), true);
                    return false;
                }
            }
        }
        boolean broken = super.onDestroyedByPlayer(state, level, pos, player, harvest, fluid);
        if (broken && canopy != null) canopy.commit();
        return broken;
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (level instanceof ServerLevel server && state.getValue(PHASE) == Phase.GUARDED
                && (!replacement.is(this) || replacement.getValue(PHASE) != Phase.GUARDED)) {
            OrchardGuard.release(server, pos);
        }
        super.onRemove(state, level, pos, replacement, moving);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                        Player player, InteractionHand hand, BlockHitResult hit) {
        return useTrunk(stack, level, pos, player, hand);
    }

    // The centre of a large trunk is hidden. Resolve only lower logs belonging to its saved footprint.
    private static BlockPos rootAt(Level level, BlockPos hit) {
        if (level.getBlockState(hit).is(OrchardContent.ROOT.get())) return hit;
        for (BlockPos pos : BlockPos.betweenClosed(hit.offset(-2, -3, -2), hit.offset(2, 0, 2))) {
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (!state.is(OrchardContent.ROOT.get())) continue;
            var delta = hit.subtract(pos);
            var cell = new NingyuanTreePlan.Cell(delta.getX(), delta.getY(), delta.getZ());
            var part = plan(state).cells().get(cell);
            if (part != null && part.kind().wood()) return pos.immutable();
        }
        return null;
    }

    static ItemInteractionResult useTrunk(ItemStack stack, Level level, BlockPos hit, Player player, InteractionHand hand) {
        boolean scion = stack.getItem() instanceof OrchardItems.EmbryoItem;
        boolean inspect = stack.isEmpty() && hand == InteractionHand.MAIN_HAND && player.getOffhandItem().isEmpty();
        if (!inspect && !scion && !stack.is(Items.SHEARS) && !stack.is(Items.BONE_MEAL))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        BlockPos root = rootAt(level, hit);
        if (root == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var state = level.getBlockState(root);
        if (stack.is(Items.BONE_MEAL) && state.getValue(PHASE) != Phase.GRAFTING)
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level instanceof ServerLevel server && player instanceof ServerPlayer owner) {
            if (player.isSpectator() || !player.mayBuild() || !server.mayInteract(owner, root))
                return ItemInteractionResult.FAIL;
            String result = interact(server, root, state, owner, stack, hand);
            if (result != null) owner.displayClientMessage(Component.literal(result), true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    private static String interact(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player,
                                   ItemStack stack, InteractionHand hand) {
        int tier = state.getValue(TIER);
        var phase = state.getValue(PHASE);
        String name = switch (tier) {
            case 1 -> "一境凝元树";
            case 2 -> "二境凝元树";
            default -> "三境凝元树";
        };
        if (phase == Phase.GUARDED && !OrchardGuard.allowed(level, pos, state, player)) return null;
        if (phase == Phase.WILD || phase == Phase.GUARDED) {
            if (!stack.is(Items.SHEARS)) return name + "：用剪刀右键树干下部可取一枚胚芽。";
            if (phase == Phase.GUARDED) {
                if (!OrchardPlacement.unlock(level, pos, state, Phase.GROWN)) return "请等树冠周围的区块加载完毕。";
            } else if (!level.setBlock(pos, state.setValue(PHASE, Phase.GROWN), Block.UPDATE_CLIENTS)) return null;
            stack.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
            giveEmbryo(player, tier);
            return "已取下胚芽，这棵树仍会结果。";
        }
        if (phase == Phase.GRAFTING && tier < 3) {
            if (stack.is(Items.SHEARS)) {
                if (!level.setBlock(pos, state.setValue(PHASE, Phase.GROWN), Block.UPDATE_CLIENTS)) return null;
                giveEmbryo(player, tier + 1);
                return "已拆下嫁接的胚芽。";
            }
            boolean meal = stack.is(Items.BONE_MEAL);
            boolean grow = meal && level.random.nextFloat() < OrchardRules.get().tier(tier + 1).bonemealChance();
            String issue = OrchardPlacement.graft(level, pos, state, grow);
            if (issue != null) return issue;
            if (meal) stack.consume(1, player);
            return grow ? "嫁接成功，新枝已经长成。" : name + "正在嫁接。骨粉可催长，剪刀可取回胚芽。";
        }
        if (tier == 3) return name + "已长成。";
        if (!(stack.getItem() instanceof OrchardItems.EmbryoItem bud) || bud.tier != tier + 1)
            return name + "可嫁接" + (tier == 1 ? "二" : "三") + "境凝元胚芽。";
        String issue = OrchardPlacement.graft(level, pos, state, false);
        if (issue != null) return issue;
        if (level.setBlock(pos, state.setValue(PHASE, Phase.GRAFTING), Block.UPDATE_CLIENTS)) {
            stack.consume(1, player);
            return "胚芽已接上，等待新枝长成。";
        }
        return null;
    }

    private static void giveEmbryo(ServerPlayer player, int tier) {
        var item = new ItemStack(OrchardContent.embryo(tier));
        if (!player.addItem(item)) player.drop(item, false);
    }
}
