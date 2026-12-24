package com.example.yuanxian.client.commerce;

import com.example.yuanxian.market.MarketMenu;
import com.example.yuanxian.sim.runtime.commerce.CommerceIntentPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** 街市铺面的货单。货价按写明的品级收取，不替玩家兑换灵石。 */
public final class MarketScreen extends TradeScreen<MarketMenu> {
    public MarketScreen(MarketMenu menu, Inventory inventory, Component title) { super(menu, inventory, title); }

    @Override int sequence() { return menu.sequence(); }
    @Override String view() { return ""; }
    @Override String sign() { return title.getString(); }

    @Override List<TradeGood> goods() {
        var goods = new ArrayList<TradeGood>();
        for (int i = 0; i < menu.offers().size(); i++) {
            var offer = menu.offers().get(i);
            var icon = offer.product();
            int batch = icon.getCount();
            var good = new TradeGood(Integer.toString(i), i, icon, icon.getHoverName().getString() + (batch > 1 ? " ×" + batch : ""));
            good.price = offer.prices().stream().map(price -> new TradeGood.Cost(price.coin(), price.coin().getHoverName().getString(),
                    price.total(1), coins(price.coin()), "身上" + price.coin().getHoverName().getString())).toList();
            good.category = TradeGood.kindOf(icon);
            good.counted = true;
            good.unit = batch > 1 ? "份" : "件";
            good.over = "一次最多";
            good.held = carried(stack -> ItemStack.isSameItemSameComponents(stack, icon));
            good.cap = offer.maxLots();
            good.handy = Math.min(good.affordable(), Math.max(1, room(icon) / batch));
            goods.add(good);
        }
        return goods;
    }

    @Override void submit(TradeGood good, int count) {
        PacketDistributor.sendToServer(new CommerceIntentPayload(menu.containerId, menu.token(), menu.sequence(), good.index, count));
    }

    @Override Note outcome(Deal deal) {
        return switch (menu.result()) {
            case BOUGHT -> new Note("已放入背包 ×" + deal.count() * deal.good().icon.getCount(), false);
            case FULL -> new Note("背包装不下这批货物", true);
            case SHORT -> new Note("所需品级的灵石不足", true);
            case CHANGED -> new Note("背包有变动，请重新购买", true);
            default -> null;
        };
    }
}
