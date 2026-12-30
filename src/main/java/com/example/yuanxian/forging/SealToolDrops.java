package com.example.yuanxian.forging;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.aptitude.AptitudeFruitDrops;
import com.example.yuanxian.block.SpiritCropBlock;
import com.example.yuanxian.enchanting.SealRune;
import com.example.yuanxian.enchanting.SealTreasury;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.orchard.NingyuanFruitBlock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class SealToolDrops {
    private record Pending(BlockDropsEvent event, ServerPlayer player, ItemStack tool) {}
    private static final Map<MinecraftServer, List<Pending>> PENDING = new HashMap<>();

    private SealToolDrops() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void dropped(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof ServerPlayer player) || event.getDrops().isEmpty()
                || player.isCreative() || player.isSpectator()) return;
        var tool = event.getTool();
        if (SealRune.RONGKUANG.level(tool) > 0 && event.getState().is(Tags.Blocks.ORES)) smelt(event, tool);
        var state = event.getState();
        double chance = SealRune.FENGCAI.fraction(tool);
        if (chance > 0 && state.is(BlockTags.LOGS) && !WorkshopHarvestLedger.get(event.getLevel()).playerPlacedLog(event.getPos())) {
            bonus(event, state.getBlock().asItem(), chance);
        } else if (state.getBlock() instanceof NingyuanFruitBlock && state.getValue(NingyuanFruitBlock.AGE) == 2) {
            Item fruit = NingyuanFruitBlock.fruitItem(state);
            bonus(event, fruit, chance);
            var original = event.getDrops().stream().filter(drop -> drop.getItem().is(fruit)).findFirst().orElse(null);
            if (original != null) {
                var companion = AptitudeFruitDrops.harvest(event.getLevel(), event.getPos());
                if (!companion.isEmpty()) event.getDrops().add(split(original, companion));
            }
        }
        if (state.getBlock() instanceof SpiritCropBlock crop && crop.isMaxAge(state))
            bonus(event, crop.asItem(), SealRune.FENGYAO.fraction(tool));

        if (SealRune.GUIKU.level(tool) > 0 && !WorkshopToolWork.capturing(player, event.getPos())) {
            var server = event.getLevel().getServer();
            PENDING.computeIfAbsent(server, ignored -> new ArrayList<>()).add(new Pending(event, player, tool.copy()));
        }
    }

    private static void bonus(BlockDropsEvent event, Item item, double chance) {
        if (chance <= 0) return;
        var original = event.getDrops().stream().filter(drop -> drop.getItem().is(item)).findFirst().orElse(null);
        if (original == null || event.getLevel().random.nextDouble() >= chance) return;
        var stack = original.getItem();
        if (stack.getCount() < stack.getMaxStackSize()) stack.grow(1);
        else event.getDrops().add(split(original, stack.copyWithCount(1)));
    }

    private static void smelt(BlockDropsEvent event, ItemStack tool) {
        int remaining = SealRune.RONGKUANG.integer(tool);
        if (remaining < 0) remaining = Integer.MAX_VALUE;
        var outputs = new ArrayList<ItemEntity>();
        var level = event.getLevel();
        for (var drop : event.getDrops()) {
            if (remaining == 0) break;
            var raw = drop.getItem();
            if (!raw.is(Tags.Items.RAW_MATERIALS) && !raw.is(ModItems.RAW_XUANTIE.get())) continue;
            var input = new SingleRecipeInput(raw.copyWithCount(1));
            var recipe = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level);
            if (recipe.isEmpty()) continue;
            var result = recipe.get().value().assemble(input, level.registryAccess());
            if (result.isEmpty()) continue;
            int converted = Math.min(remaining, raw.getCount());
            int count = result.getCount() * converted;
            remaining -= converted;
            raw.shrink(converted);
            while (count > 0) {
                int splitCount = Math.min(count, result.getMaxStackSize());
                outputs.add(split(drop, result.copyWithCount(splitCount)));
                count -= splitCount;
            }
        }
        event.getDrops().removeIf(drop -> drop.getItem().isEmpty());
        event.getDrops().addAll(outputs);
    }

    private static ItemEntity split(ItemEntity original, ItemStack stack) {
        var drop = new ItemEntity(original.level(), original.getX(), original.getY(), original.getZ(), stack);
        drop.setDeltaMovement(original.getDeltaMovement());
        drop.setDefaultPickUpDelay();
        return drop;
    }

    public static void harvestFruit(ServerPlayer player, BlockPos pos, ItemStack fruit) {
        var tool = player.getMainHandItem();
        double chance = SealRune.FENGCAI.fraction(tool);
        if (chance > 0 && player.serverLevel().random.nextDouble() < chance) fruit.grow(1);
        popHarvest(player, tool, pos, fruit);
    }

    public static void popHarvest(ServerPlayer player, ItemStack tool, BlockPos pos, ItemStack stack) {
        Block.popResource(player.serverLevel(), pos, SealTreasury.insert(SealTreasury.destination(player, pos, tool), stack));
    }

    static void routeHarvest(ServerPlayer player, ItemStack tool, BlockPos pos, List<ItemEntity> drops) {
        var destination = SealTreasury.destination(player, pos, tool);
        if (destination == null) return;
        var level = player.serverLevel();
        for (var drop : drops) {
            if (!drop.isAlive() || drop.getItem().isEmpty() || level.getEntity(drop.getUUID()) != drop) continue;
            var left = SealTreasury.insert(destination, drop.getItem());
            if (left.isEmpty()) drop.discard();
            else drop.setItem(left);
        }
    }

    @SubscribeEvent
    public static void afterTick(ServerTickEvent.Post tick) {
        var pending = PENDING.remove(tick.getServer());
        if (pending == null) return;
        for (var entry : pending) {
            var event = entry.event();
            if (!event.isCanceled() && entry.player().serverLevel() == event.getLevel())
                routeHarvest(entry.player(), entry.tool(), event.getPos(), event.getDrops());
        }
    }

    @SubscribeEvent
    public static void stopping(ServerStoppingEvent event) { PENDING.remove(event.getServer()); }
}
