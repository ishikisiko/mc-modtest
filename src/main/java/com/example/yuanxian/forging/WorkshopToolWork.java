package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class WorkshopToolWork {
    private static final Map<UUID, BreakCapture> CAPTURING = new HashMap<>();
    private static final Map<ServerLevel, BreakCapture> DECAYING = new HashMap<>();

    record BreakResult(boolean broken, List<ItemEntity> drops) {
        private static final BreakResult REFUSED = new BreakResult(false, List.of());
    }

    private static final class BreakCapture {
        final BlockPos pos;
        BlockDropsEvent event;

        BreakCapture(BlockPos pos) { this.pos = pos; }

        List<ItemEntity> liveDrops(ServerLevel level) {
            if (event == null || event.isCanceled()) return List.of();
            return event.getDrops().stream().filter(entity -> entity.isAlive()
                    && level.getEntity(entity.getUUID()) == entity && !entity.getItem().isEmpty()).toList();
        }
    }

    private WorkshopToolWork() {}

    static boolean accessible(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        return !level.isOutsideBuildHeight(pos) && level.hasChunkAt(pos)
                && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player, pos);
    }

    static BreakResult breakWithDrops(ServerPlayer player, BlockPos pos, BlockState expected) {
        ServerLevel level = player.serverLevel();
        if (!accessible(player, pos) || level.getBlockState(pos) != expected) return BreakResult.REFUSED;
        var capture = new BreakCapture(pos);
        if (CAPTURING.putIfAbsent(player.getUUID(), capture) != null) return BreakResult.REFUSED;
        try {
            if (!player.gameMode.destroyBlock(pos) || level.getBlockState(pos) == expected) return BreakResult.REFUSED;
            return new BreakResult(true, capture.liveDrops(level));
        } finally {
            CAPTURING.remove(player.getUUID());
        }
    }

    /** 直接走树叶自身的自然枯萎，保留原版掉落条件、含水方块和相邻挂果枝更新。 */
    static BreakResult decayLeaf(ServerLevel level, BlockPos pos, BlockState state) {
        var capture = new BreakCapture(pos);
        if (DECAYING.putIfAbsent(level, capture) != null) return BreakResult.REFUSED;
        try {
            state.randomTick(level, pos, level.random);
            if (level.getBlockState(pos).is(state.getBlock())) return BreakResult.REFUSED;
            return new BreakResult(true, capture.liveDrops(level));
        } finally {
            DECAYING.remove(level);
        }
    }

    static boolean capturing(ServerPlayer player, BlockPos pos) {
        var capture = CAPTURING.get(player.getUUID());
        return capture != null && capture.pos.equals(pos);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void collectDrops(BlockDropsEvent event) {
        if (event.getBreaker() instanceof ServerPlayer player) {
            var capture = CAPTURING.get(player.getUUID());
            if (capture != null && event.getLevel() == player.serverLevel() && event.getPos().equals(capture.pos))
                capture.event = event;
        } else if (event.getBreaker() == null) {
            var capture = DECAYING.get(event.getLevel());
            if (capture != null && capture.pos.equals(event.getPos())) capture.event = event;
        }
    }

    static boolean placeOne(ServerPlayer player, BlockPos pos, ItemStack stack) {
        var level = player.serverLevel();
        if (!(stack.getItem() instanceof BlockItem block) || !accessible(player, pos)
                || !level.getBlockState(pos).isAir()) return false;
        BlockPos below = pos.below();
        var hit = new BlockHitResult(Vec3.atCenterOf(below).add(0, .5, 0), Direction.UP, below, false);
        var single = stack.copyWithCount(1);
        var context = new UseOnContext(level, player, InteractionHand.MAIN_HAND, single, hit);
        return new BlockPlaceContext(context).getClickedPos().equals(pos) && single.useOn(context).consumesAction()
                && level.getBlockState(pos).is(block.getBlock());
    }

    static void consumeDrop(ItemEntity entity, int amount) {
        int left = entity.getItem().getCount() - amount;
        if (left <= 0) entity.discard();
        else entity.setItem(entity.getItem().copyWithCount(left));
    }
}
