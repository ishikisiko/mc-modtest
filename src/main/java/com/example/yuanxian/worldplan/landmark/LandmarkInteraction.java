package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.item.SpiritStoneTags;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import com.example.yuanxian.spiritstone.SpiritStoneStorage;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class LandmarkInteraction {
    private LandmarkInteraction() {}

    static void use(ServerPlayer player, BlockPos pos, LandmarkPattern.Cell cell) {
        if (player.isSpectator() || !player.isAlive() || !player.canInteractWithBlock(pos,0)) return;
        BlockPos root = cell.anchor(pos);
        var anchor = LandmarkAnchor.find(player.serverLevel(),root,cell.kind());
        if (anchor == null || !anchor.ready(true)) {
            tell(player,anchor != null && anchor.form() != LandmarkAnchor.Form.ROUGH
                    ? "地标周围的区块还未载入。" : "地标缺少构件，暂时无法使用。");
            return;
        }
        if (cell.kind() == LandmarkKind.DONGHUANG) {
            if (cell.rubbingStone()) DonghuangTransferMenu.open(player,pos,root);
            else tell(player,"右键剑台两侧的拓纹石，可转移功法熟练度。");
        } else if (cell.kind().collectsWater()) {
            collect(player,cell.kind());
        } else if (cell.kind() == LandmarkKind.ZHONGZHOU && !CultivationService.getProfile(player).awakened()) {
            tell(player,"请先觉醒灵根。");
        } else {
            LandmarkMenu.open(player,pos,anchor);
        }
    }

    private static void tell(ServerPlayer player, String message) {
        player.displayClientMessage(Component.literal(message),true);
    }

    private static void collect(ServerPlayer player, LandmarkKind kind) {
        boolean tide = kind == LandmarkKind.DONGHAI;
        var rules = LandmarkRules.INSTANCE;
        var progress = LandmarkProgress.get(player);
        var bottle = player.getMainHandItem().is(Items.GLASS_BOTTLE) ? player.getMainHandItem() : player.getOffhandItem();
        long wait = tide ? rules.untilHighTide(player.serverLevel().getDayTime())
                : progress.nextDew() - LandmarkProgress.now(player);
        if (wait > 0) {
            tell(player,(tide ? "距满潮还有 " : "距下次凝露还有 ") + (wait+19)/20 + " 秒。");
            return;
        }
        if (!bottle.is(Items.GLASS_BOTTLE)) {
            tell(player,tide ? "手持玻璃瓶，花费 " + rules.tideStones + " 枚下品灵石接取定潮灵水。"
                    : "手持玻璃瓶接取天露。");
            return;
        }
        var result = new ItemStack(tide ? LandmarkItems.TIDE.get() : LandmarkItems.DEW.get());
        int limit = tide ? rules.tideLimit : rules.dewLimit;
        if (player.getInventory().countItem(result.getItem()) >= limit) {
            tell(player,"已携带 " + limit + " 瓶" + result.getHoverName().getString() + "。");
            return;
        }
        var problem = deliver(player,result,tide ? rules.tideStones : 0,bottle);
        if (problem != LandmarkProblem.NONE) {
            tell(player,problem == LandmarkProblem.STONES ? "需要 " + rules.tideStones + " 枚下品灵石。" : problem.message);
            return;
        }
        if (!tide) progress.collected(player);
        player.displayClientMessage(Component.literal("已接取").append(result.getHoverName()),true);
    }

    static boolean reserve(List<ItemStack> copies, int price) {
        return price == 0 || SpiritStoneStorage.remove(copies, s -> s.is(SpiritStoneTags.LOW_GRADE_SPIRIT_STONE),price);
    }

    /** 在同一份背包副本里扣瓶、扣费和试放产物，背包没有空位时保留全部原物。 */
    public static LandmarkProblem deliver(ServerPlayer player, ItemStack result, int price, ItemStack bottle) {
        var access = bottle.isEmpty() ? SpiritStoneSources.open(player) :
                new SpiritStoneSources.Access(SpiritStoneSources.slots(player,false),player.getInventory()::setChanged);
        var copies = access.copies();
        if (!reserve(copies,price)) return LandmarkProblem.STONES;
        int replace = -1;
        if (!bottle.isEmpty()) {
            int slot = access.indexOf(bottle);
            if (slot < 0 || !copies.get(slot).is(Items.GLASS_BOTTLE)) return LandmarkProblem.BOTTLE;
            copies.get(slot).shrink(1);
            if (copies.get(slot).isEmpty()) replace = slot;
        }
        if (replace >= 0) copies.set(replace,result.copy());
        else if (SpiritStoneStorage.insertLoose(copies,result,1,player.getInventory().items.size()) != 0)
            return LandmarkProblem.SPACE;
        return access.commit(copies) ? LandmarkProblem.NONE : LandmarkProblem.INVENTORY;
    }
}
