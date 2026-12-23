package com.example.yuanxian.industry;

import com.example.yuanxian.enchanting.WardrobeSeal;
import com.example.yuanxian.logistics.LogisticsInterfaceEntity;
import com.example.yuanxian.logistics.array.SpaceArrayCoreEntity;
import com.example.yuanxian.production.ProductionBlockEntity;
import com.example.yuanxian.talisman.array.TalismanArrayEntity;
import com.example.yuanxian.tide.BeastTideRuntime;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

final class IndustryItem extends Item {
    private final String id;
    IndustryItem(Properties props, String id) {
        super(id.equals("wardrobe_seal") ? props.stacksTo(1) : props);
        this.id = id;
    }

    @Override public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext ctx) {
        var pos = ctx.getClickedPos();
        var level = ctx.getLevel();
        var device = level.getBlockEntity(pos);
        if (id.equals("wardrobe_seal") && device instanceof com.example.yuanxian.enchanting.EnchantingDevice)
            return WardrobeSeal.bind(ctx);
        boolean target = switch (id) {
            case "pick_oil", "repair_brace" -> device instanceof ProductionBlockEntity;
            case "pipe_expander" -> device instanceof LogisticsInterfaceEntity;
            case "seal_alignment" -> device instanceof TalismanArrayEntity;
            case "array_stabilizer", "array_express" -> device instanceof SpaceArrayCoreEntity;
            default -> false;
        };
        if (!target) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(ctx.getPlayer() instanceof ServerPlayer player) || !player.mayBuild() || player.isSpectator()
                || !player.canInteractWithBlock(pos, 1) || !level.mayInteract(player,pos)) return InteractionResult.FAIL;
        boolean applied = switch (id) {
            case "pick_oil", "repair_brace" -> ProductionBlockEntity.service(device, id.equals("repair_brace"));
            case "pipe_expander" -> ((LogisticsInterfaceEntity)device).expand();
            case "seal_alignment" -> ((TalismanArrayEntity)device).calibrate(Math.min(4,player.getInventory().selected));
            case "array_stabilizer", "array_express" -> ((SpaceArrayCoreEntity)device).commission(id.equals("array_express"));
            default -> false;
        };
        if (applied && !player.isCreative()) stack.shrink(1);
        player.displayClientMessage(Component.literal(applied ? "已安装" : failure()),true);
        return InteractionResult.CONSUME;
    }

    private String failure() {
        return switch (id) {
            case "pick_oil" -> "请先放入矿镐并用完上次养护";
            case "repair_brace" -> "矿镐未放入或已是满耐久";
            case "pipe_expander" -> "需要抽取接口，已有增容须先用完";
            case "seal_alignment" -> "请检查印头位置、空闲状态与剩余校版次数";
            default -> "请检查阵台是否成型、上次服务是否用完";
        };
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player actor, InteractionHand hand) {
        var stack = actor.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(stack);
        if (id.equals("wardrobe_seal")) return WardrobeSeal.swap(actor, stack);
        if (id.startsWith("defense_")) {
            if (actor instanceof ServerPlayer player && !player.isSpectator()) BeastTideRuntime.supply(player);
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide());
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        var cfg = IndustryRules.config();
        String use = switch (id) {
            case "pick_oil" -> "右键采掘站，接下来 "+cfg.maintenance()+" 份矿物每两份省一点耐久";
            case "repair_brace" -> "右键采掘站，修复矿镐最大耐久的 "+cfg.repairPercent()+"%";
            case "pipe_expander" -> "右键抽取接口，增加并行请求，持续 "+cfg.extraTransfers()+" 次成功搬运";
            case "seal_alignment" -> "放在快捷栏第 1 至 5 格，右键拓符阵枢校准对应印头";
            case "array_express" -> "右键空间阵枢，接下来的 "+cfg.expressItems()+" 件货可双批发送";
            case "array_stabilizer" -> "右键空间阵枢，让 "+cfg.steadyBatches()+" 批货跳过堵塞的货物";
            case "warm_coolant" -> "送回凝晶塔冷却，原桶循环使用";
            case "wardrobe_seal" -> "副手持配装玉简，右键仙纹图书馆封装；脱战后使用";
            case "local_medicine", "sealed_medicine", "cold_parcel", "priority_waybill" -> "在州城工坊交货或办理加急";
            case "defense_arms", "defense_stone", "defense_medicine" -> "在州城内右键交付，补充一份守城储备";
            default -> "";
        };
        if (!use.isEmpty()) lines.add(Component.literal(use));
    }
}
