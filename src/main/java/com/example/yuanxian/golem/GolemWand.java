package com.example.yuanxian.golem;

import com.example.yuanxian.qiankun.QiankunCoreEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;

import java.util.List;

final class GolemWand extends Item {
    GolemWand() { super(new Properties().stacksTo(1)); }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Component.literal("潜行时右键自己的傀儡可切换外观。").withStyle(ChatFormatting.GRAY));
    }

    @Override public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity entity, InteractionHand hand) {
        if (!(entity instanceof WorkshopGolem golem)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer server) {
            if (server.isShiftKeyDown()) return golem.cycleAppearance(server);
            if (!golem.owned(player)) return InteractionResult.FAIL;
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                tag.putUUID("Worker", golem.getUUID());
                tag.putString("Dimension", player.level().dimension().location().toString());
            });
            golem.acknowledge(server);
            server.displayClientMessage(Component.literal("已选中机关傀儡。右键工位接口或储存进行绑定。"), true);
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide());
    }

    @Override public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext ctx) {
        var block = ctx.getLevel().getBlockState(ctx.getClickedPos()).getBlock();
        if (block instanceof com.example.yuanxian.industry.MachineBlock || block instanceof GolemSocket || block instanceof net.minecraft.world.level.block.ChestBlock
                || block instanceof net.minecraft.world.level.block.BarrelBlock
                || block instanceof com.example.yuanxian.qiankun.QiankunCoreBlock) return useOn(ctx);
        return InteractionResult.PASS;
    }

    @Override public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getLevel().isClientSide()) return InteractionResult.SUCCESS;
        if (!(ctx.getPlayer() instanceof ServerPlayer player) || !(ctx.getLevel() instanceof ServerLevel level)
                || !level.mayInteract(player, ctx.getClickedPos())) return InteractionResult.FAIL;
        var pos = ctx.getClickedPos();
        var tag = ctx.getItemInHand().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        var entity = tag.hasUUID("Worker") && tag.getString("Dimension").equals(level.dimension().location().toString())
                ? level.getEntity(tag.getUUID("Worker")) : null;
        var station = GolemSocket.controller(level, pos);
        if (player.isShiftKeyDown() && station != null) {
            boolean recovered = GolemOrders.furnace(station).recover(player.getUUID(), player.hasPermissions(2), player.getInventory());
            if (recovered) station.setChanged();
            return message(player, recovered, "已收回待处理的炉次物品。", "没有可收回的炉次，或背包空间不足。");
        }
        if (!(entity instanceof WorkshopGolem golem) || !golem.owned(player))
            return message(player, false, "", "请先右键选中一只已加载的自有傀儡。");
        if (level.getBlockState(pos).getBlock() instanceof com.example.yuanxian.industry.MachineBlock) {
            boolean done = com.example.yuanxian.industry.MachineEntity.bind(player, pos, golem);
            return message(player, done, "已接管工坊，右键设备派单。", "请让空闲的自有傀儡靠近工坊。");
        }
        if (player.isShiftKeyDown() && level.getBlockEntity(pos) instanceof QiankunCoreEntity core) {
            if (golem.grade() != 4 || !golem.linked(core) || !core.available())
                return message(player, false, "", "远程派单需要绑定此阵的四阶傀儡。");
            golem.open(player, core);
            return InteractionResult.CONSUME;
        }
        if (level.getBlockState(pos).getBlock() instanceof GolemSocket)
            return message(player, golem.bindPort(player, pos), "已绑定生产工位。", "请检查炉阵、接口朝向、距离和当前炉次。");
        return message(player, golem.bindStorage(player, pos), "已绑定储存。", "请检查箱子距离、乾坤阵状态或当前炉次。");
    }

    private static InteractionResult message(ServerPlayer player, boolean success, String yes, String no) {
        player.displayClientMessage(Component.literal(success ? yes : no), true);
        return success ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }

    static Item dormant() {
        return new Item(new Item.Properties().stacksTo(1)) {
            @Override public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext ctx) {
        var block = ctx.getLevel().getBlockState(ctx.getClickedPos()).getBlock();
        if (block instanceof GolemSocket || block instanceof net.minecraft.world.level.block.ChestBlock
                || block instanceof net.minecraft.world.level.block.BarrelBlock
                || block instanceof com.example.yuanxian.qiankun.QiankunCoreBlock) return useOn(ctx);
        return InteractionResult.PASS;
    }

    @Override public InteractionResult useOn(UseOnContext ctx) {
                if (ctx.getLevel().isClientSide()) return InteractionResult.SUCCESS;
                if (!(ctx.getPlayer() instanceof ServerPlayer player) || !(ctx.getLevel() instanceof ServerLevel level)
                        || player.isSpectator()) return InteractionResult.FAIL;
                var pos = ctx.getClickedPos().relative(ctx.getClickedFace());
                if (!level.isPositionEntityTicking(pos) || !level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(pos))
                        || !level.mayInteract(player, pos) || !player.mayUseItemAt(pos, ctx.getClickedFace(), ctx.getItemInHand()))
                    return InteractionResult.FAIL;
                var golem = GolemContent.GOLEM.get().create(level);
                if (golem == null) return InteractionResult.FAIL;
                golem.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, player.getYRot(), 0);
                if (!level.noCollision(golem) || level.containsAnyLiquid(golem.getBoundingBox())) return InteractionResult.FAIL;
                golem.claim(player);
                if (!level.addFreshEntity(golem)) return InteractionResult.FAIL;
                ctx.getItemInHand().consume(1, player);
                golem.playSound(net.minecraft.sounds.SoundEvents.IRON_GOLEM_REPAIR, .6F, 1.4F);
                return InteractionResult.CONSUME;
            }
        };
    }
}
