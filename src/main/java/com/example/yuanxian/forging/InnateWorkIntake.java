package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.enchanting.SealTreasury;
import com.example.yuanxian.equipment.traits.InnateGearRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Work material stays in exactly one place. Forward only quantities confirmed by the receiving inventory. */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class InnateWorkIntake {
    private record Buffer(ServerPlayer player, ItemStack tool, ServerLevel level, BlockPos pos, String kind,
                          List<ItemStack> stock, long[] lastCollection) { }
    private static final Map<UUID, Buffer> PENDING = new HashMap<>();
    private static final int WORK_IDLE = 100;

    private InnateWorkIntake() { }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void drops(BlockDropsEvent event) {
        if (event.isCanceled() || !(event.getBreaker() instanceof ServerPlayer player)
                || player.isCreative() || player.isSpectator() || event.getDrops().isEmpty()) return;
        var tool = event.getTool();
        var kind = InnateGearRules.id(tool).getPath();
        boolean mineral = kind.equals("huashen_taixu_pickaxe") && event.getState().is(Tags.Blocks.ORES);
        boolean wood = kind.equals("yuanying_jiuse_axe") && event.getState().is(BlockTags.LOGS);
        if (!mineral && !wood) return;
        var dest = SealTreasury.destination(player, event.getPos(), tool);
        if (dest == null) return;
        var liveTool = player.getMainHandItem();
        if (!ItemStack.isSameItem(tool, liveTool)) return;
        var old = PENDING.get(player.getUUID());
        if (old != null && (old.tool != liveTool || old.level != event.getLevel())) {
            PENDING.remove(player.getUUID());
            release(old);
        }
        var next = PENDING.computeIfAbsent(player.getUUID(), ignored -> new Buffer(player, liveTool, event.getLevel(),
                event.getPos().immutable(), kind, new ArrayList<>(), new long[1]));
        next.lastCollection[0] = event.getLevel().getGameTime();
        int max = (int) InnateGearRules.special(kind, 0).value();
        int stock = next.stock.stream().mapToInt(ItemStack::getCount).sum();
        for (var iter = event.getDrops().iterator(); iter.hasNext();) {
            var drop = iter.next();
            var overflow = SealTreasury.insert(dest, drop.getItem().copy());
            int capture = Math.min(max - stock, overflow.getCount());
            if (capture > 0) {
                next.stock.add(overflow.copyWithCount(capture));
                overflow.shrink(capture);
                stock += capture;
            }
            if (overflow.isEmpty()) iter.remove();
            else drop.setItem(overflow);
        }
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var buffer = PENDING.get(player.getUUID());
        if (buffer == null) return;
        if (buffer.tool != player.getMainHandItem() || buffer.level != player.level() || !player.isAlive()
                || buffer.level.getGameTime() - buffer.lastCollection[0] >= WORK_IDLE) {
            PENDING.remove(player.getUUID());
            release(buffer);
            return;
        }
        var destination = SealTreasury.destination(player, buffer.pos, buffer.tool);
        if (destination != null) {
            buffer.stock.replaceAll(stack -> SealTreasury.insert(destination, stack));
            buffer.stock.removeIf(ItemStack::isEmpty);
        }
    }

    private static void release(Buffer buffer) {
        for (var item : buffer.stock) {
            if (buffer.player.isAlive()) buffer.player.getInventory().add(item);
            if (!item.isEmpty()) Block.popResource(buffer.level, buffer.pos, item);
        }
        buffer.stock.clear();
    }

    private static void close(ServerPlayer player) {
        var buffer = PENDING.remove(player.getUUID());
        if (buffer != null) release(buffer);
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) close(player);
    }
    @SubscribeEvent public static void changeLevel(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) close(player);
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event) {
        List.copyOf(PENDING.values()).forEach(InnateWorkIntake::release);
        PENDING.clear();
    }
}
